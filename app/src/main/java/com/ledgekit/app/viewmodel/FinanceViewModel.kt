package com.ledgekit.app.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import com.ledgekit.app.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId

class FinanceViewModel(
    application: Application,
    private val container: LedgeKitAppContainer = LedgeKitAppContainer.getInstance(application)
) : AndroidViewModel(application) {
    private val db = container.database
    private val dao = container.dao
    private val repository = container.repository
    private val orderVaultCoordinator = container.orderVaultCoordinator

    private val appPrefs = application.getSharedPreferences("ledgekit_prefs", Context.MODE_PRIVATE)
    private val initialEmail = "offline@local"
    private val initialName = ""
    private val initialLastSync = 0L
    private val initialBiometricLock = appPrefs.getBoolean("biometric_lock_enabled", false)
    private val initialOnboardingCompleted = appPrefs.getBoolean("onboarding_completed", false)

    private val initialDarkTheme = appPrefs.getBoolean("dark_theme", true)
    private val initialAccentHex = appPrefs.getLong("accent_hex", 0xFF6366F1L)

    private val selectedWalletId = MutableStateFlow<Long?>(null)
    private val darkTheme = MutableStateFlow(initialDarkTheme)
    private val accentHex = MutableStateFlow(initialAccentHex)
    private val biometricLockFlow = MutableStateFlow(initialBiometricLock)
    private val onboardingCompletedFlow = MutableStateFlow(initialOnboardingCompleted)
    private val userEmailFlow = MutableStateFlow(initialEmail)
    private val userNameFlow = MutableStateFlow(initialName)
    private val lastSyncFlow = MutableStateFlow(initialLastSync)
    private val authHydratedFlow = MutableStateFlow(false)
    private var cachedAccessToken: String? = null
    private val recurringMutex = Mutex()
    @Volatile private var isApplyingRemoteSync = false

    init {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val app = getApplication<Application>()
                val savedEmail = GoogleDriveAuthManager.getSavedEmail(app) ?: "offline@local"
                val savedName = GoogleDriveAuthManager.getSavedName(app)
                    ?.takeUnless { it.equals("Local User", ignoreCase = true) }
                    ?: ""
                val savedLastSync = GoogleDriveAuthManager.getLastSyncTime(app)
                userEmailFlow.value = savedEmail
                userNameFlow.value = savedName
                lastSyncFlow.value = savedLastSync
            } finally {
                authHydratedFlow.value = true
            }
            processDueRecurringTransactions()
        }
    }

    fun refreshRecurringTransactions() {
        viewModelScope.launch(Dispatchers.IO) {
            processDueRecurringTransactions()
        }
    }

    private suspend fun processDueRecurringTransactions() = recurringMutex.withLock {
        val now = System.currentTimeMillis()
        val allTxs = dao.getTransactionsOnce()
        val recurringTemplates = allTxs.filter { it.isRecurring && it.recurringDays > 0 }
        if (recurringTemplates.isEmpty()) return@withLock

        val newInstances = mutableListOf<TransactionEntity>()
        val retiredTemplates = mutableListOf<TransactionEntity>()

        for (tpl in recurringTemplates) {
            val anchorDay = tpl.recurringAnchorDay?.takeIf { it in 1..31 }
                ?: Instant.ofEpochMilli(tpl.dateMillis).atZone(ZoneId.systemDefault()).dayOfMonth
            var step = 1
            var nextDue = nextRecurringDateMillis(tpl.dateMillis, tpl.recurringDays, step, anchorDay)
            val generatedForTpl = mutableListOf<TransactionEntity>()
            while (nextDue <= now && step <= 365) {
                generatedForTpl.add(
                    tpl.copy(
                        id = 0L,
                        dateMillis = nextDue,
                        isRecurring = false,
                        sourceOrderId = null,
                        recurringAnchorDay = null
                    )
                )
                step++
                nextDue = nextRecurringDateMillis(tpl.dateMillis, tpl.recurringDays, step, anchorDay)
            }
            if (generatedForTpl.isNotEmpty()) {
                val lastIdx = generatedForTpl.lastIndex
                generatedForTpl[lastIdx] = generatedForTpl[lastIdx].copy(
                    isRecurring = true,
                    recurringAnchorDay = anchorDay
                )
                newInstances.addAll(generatedForTpl)
                retiredTemplates.add(tpl.copy(isRecurring = false, recurringAnchorDay = null))
            }
        }
        if (newInstances.isNotEmpty() || retiredTemplates.isNotEmpty()) {
            db.withTransaction {
                if (newInstances.isNotEmpty()) dao.insertTransactions(newInstances)
                if (retiredTemplates.isNotEmpty()) dao.updateTransactions(retiredTemplates)
            }
        }
    }


    private data class CoreLedgerSnapshot(
        val wallets: List<WalletEntity>,
        val categories: List<CategoryEntity>,
        val transactions: List<TransactionEntity>,
        val budgets: List<BudgetEntity>,
        val goals: List<GoalEntity>
    )

    private data class AuthSnapshot(
        val userEmail: String?,
        val userName: String?,
        val lastDriveSyncMillis: Long,
        val authHydrated: Boolean
    )

    private data class PrefsSnapshot(
        val selectedWalletId: Long?,
        val darkTheme: Boolean,
        val accentHex: Long,
        val biometricLockEnabled: Boolean,
        val onboardingCompleted: Boolean
    )

    private val coreFlow = combine(
        dao.observeWallets(),
        dao.observeCategories(),
        dao.observeTransactions(),
        dao.observeBudgets(),
        dao.observeGoals()
    ) { w, c, t, b, g -> CoreLedgerSnapshot(w, c, t, b, g) }

    init {
        viewModelScope.launch(Dispatchers.IO) {
            coreFlow.drop(1).collectLatest {
                delay(1500L)
                if (!isApplyingRemoteSync) {
                    val app = getApplication<Application>()
                    runCatching {
                        val snap = BackupAndCsvManager.exportFullBackupJson(dao, app, db)
                        BackupSyncMerger.recordLocalFieldChanges(app, snap)
                    }
                }
            }
        }
    }

    private val authFlow = combine(userEmailFlow, userNameFlow, lastSyncFlow, authHydratedFlow) { e, n, s, h ->
        AuthSnapshot(e, n, s, h)
    }
    private val prefsFlow = combine(selectedWalletId, darkTheme, accentHex, biometricLockFlow, onboardingCompletedFlow) { w, d, a, bio, onb ->
        PrefsSnapshot(w, d, a, bio, onb)
    }

    val uiState: StateFlow<FinanceUiState> = combine(
        coreFlow,
        dao.observeAssociatedTitles(),
        prefsFlow,
        authFlow
    ) { core, assoc, prefs, auth ->
        FinanceUiState(
            wallets = core.wallets,
            categories = core.categories,
            transactions = core.transactions,
            budgets = core.budgets,
            goals = core.goals,
            associatedTitles = assoc,
            selectedWalletId = prefs.selectedWalletId,
            darkTheme = prefs.darkTheme,
            accentHex = prefs.accentHex,
            userEmail = auth.userEmail,
            userName = auth.userName,
            lastDriveSyncMillis = auth.lastDriveSyncMillis,
            biometricLockEnabled = prefs.biometricLockEnabled,
            onboardingCompleted = prefs.onboardingCompleted,
            authHydrated = auth.authHydrated,
            ledgerHydrated = true
        )
    }.distinctUntilChanged().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        FinanceUiState(
            darkTheme = initialDarkTheme,
            accentHex = initialAccentHex,
            userEmail = initialEmail,
            userName = initialName,
            lastDriveSyncMillis = initialLastSync,
            biometricLockEnabled = initialBiometricLock,
            onboardingCompleted = initialOnboardingCompleted,
            authHydrated = false,
            ledgerHydrated = false
        )
    )

    fun setBiometricLockEnabled(enabled: Boolean) {
        appPrefs.edit().putBoolean("biometric_lock_enabled", enabled).apply()
        biometricLockFlow.value = enabled
    }

    fun updateDisplayName(rawName: String) {
        val clean = rawName.trim().take(40)
        if (clean.isEmpty()) return
        val email = userEmailFlow.value.ifBlank { "offline@local" }
        GoogleDriveAuthManager.saveSignedInUser(getApplication(), email, clean)
        userNameFlow.value = clean
    }

    fun completeOnboarding(displayName: String?) {
        val clean = displayName?.trim()?.take(40).orEmpty()
        if (clean.isNotEmpty()) {
            val email = userEmailFlow.value.ifBlank { "offline@local" }
            GoogleDriveAuthManager.saveSignedInUser(getApplication(), email, clean)
            userNameFlow.value = clean
        } else if (userNameFlow.value.isBlank()) {
            userNameFlow.value = "Friend"
        }
        appPrefs.edit().putBoolean("onboarding_completed", true).apply()
        onboardingCompletedFlow.value = true
    }

    fun replayOnboarding() {
        onboardingCompletedFlow.value = false
    }

    private inline fun <T> runCatchingNonCancellation(block: () -> T): Result<T> =
        runCatching(block).onFailure { if (it is CancellationException) throw it }

    fun completeGoogleSignIn(accessToken: String, onDone: (Result<String>) -> Unit) = viewModelScope.launch {
        val result = runCatchingNonCancellation {
            val (email, name) = GoogleDriveAuthManager.fetchUserProfile(accessToken)
            cachedAccessToken = accessToken
            withContext(Dispatchers.IO) {
                GoogleDriveAuthManager.saveSignedInUser(getApplication(), email, name)
            }
            userEmailFlow.value = email
            userNameFlow.value = name
            email
        }
        onDone(result)
    }

    fun signOutGoogle() {
        val tokenToRevoke = cachedAccessToken
        cachedAccessToken = null
        if (!tokenToRevoke.isNullOrBlank()) {
            viewModelScope.launch(Dispatchers.IO) {
                GoogleDriveAuthManager.revokeToken(tokenToRevoke)
            }
        }
        GoogleDriveAuthManager.clearSession(getApplication())
        GoogleDriveAuthManager.saveSignedInUser(getApplication(), "offline@local", "")
        userEmailFlow.value = "offline@local"
        userNameFlow.value = ""
        lastSyncFlow.value = 0L
    }

    fun backupToSignedInDrive(accessToken: String, onDone: (Result<Unit>) -> Unit) = viewModelScope.launch {
        val result = runCatchingNonCancellation {
            val now = withContext(Dispatchers.IO) {
                isApplyingRemoteSync = true
                try {
                    BackupSyncMerger.pushMergedBackupToDrive(getApplication(), db, dao, accessToken)
                } finally {
                    isApplyingRemoteSync = false
                }
            }
            lastSyncFlow.value = now
        }
        onDone(result)
    }

    private fun resetOrderVaultPrefsAfterRestore() {
        val app = getApplication<Application>()
        OrderVaultStore.clearSyncWalletId(app)
        OrderVaultStore.clearSyncCategoryId(app)
        OrderVaultStore.clearSyncedIds(app)
        selectedWalletId.value = null
    }

    fun restoreFromSignedInDrive(accessToken: String, onDone: (Result<Int>) -> Unit) = viewModelScope.launch {
        val result = runCatchingNonCancellation {
            val rawPayload = GoogleDriveAuthManager.downloadBackupFromDrive(accessToken)
            withContext(Dispatchers.IO) {
                val app = getApplication<Application>()
                isApplyingRemoteSync = true
                try {
                    val remoteJson = GoogleDriveAuthManager.unwrapDownloadedPayload(app, rawPayload)
                    val localJson = BackupSyncMerger.attachSyncMetadata(
                        app,
                        BackupAndCsvManager.exportFullBackupJson(dao, app, db)
                    )
                    val baseJson = BackupSyncMerger.loadBaseSnapshot(app)
                    val hasLocal = dao.getTransactionsOnce().isNotEmpty() ||
                        dao.getBudgetsOnce().isNotEmpty() ||
                        dao.getGoalsOnce().isNotEmpty() ||
                        dao.getVaultOrdersOnce().isNotEmpty() ||
                        DebtManagerStore.loadPeople(app).isNotEmpty() ||
                        RecurringBillsStore.loadBillsSuspend(app).isNotEmpty() ||
                        SplitBillsStore.loadGroupsSuspend(app).isNotEmpty() ||
                        hasSecondaryLocalData(localJson)
                    val finalJson = if (hasLocal) {
                        BackupSyncMerger.mergeBackupJson(baseJson, remoteJson, localJson, preferLocalOnTie = false)
                    } else {
                        remoteJson
                    }
                    val count = BackupAndCsvManager.restoreFullBackupJson(db, dao, finalJson, app)
                    BackupSyncMerger.saveBaseSnapshot(app, finalJson)
                    resetOrderVaultPrefsAfterRestore()
                    count
                } finally {
                    isApplyingRemoteSync = false
                }
            }
        }
        onDone(result)
    }

    fun selectWallet(id: Long?) { selectedWalletId.value = id }

    /**
     * Scale-ready Paging 3 stream backed directly by Room's indexed PagingSource queries.
     * Switches automatically between all-wallets and selected-wallet paging.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val pagedTransactions: Flow<PagingData<TransactionEntity>> = selectedWalletId
        .flatMapLatest { wid ->
            Pager(
                config = PagingConfig(pageSize = 40, prefetchDistance = 15, enablePlaceholders = false),
                pagingSourceFactory = {
                    if (wid != null) dao.pagingTransactionsForWallet(wid) else dao.pagingTransactionsAll()
                }
            ).flow
        }
        .cachedIn(viewModelScope)

    /**
     * Direct SQL aggregate query for income & expense in a time window (avoids scanning all rows in memory).
     */
    suspend fun loadSqlPeriodTotals(
        fromMillis: Long,
        toMillis: Long,
        walletId: Long? = null
    ): Pair<Long, Long> = withContext(Dispatchers.IO) {
        repository.loadSqlPeriodTotals(fromMillis, toMillis, walletId)
    }
    fun toggleDarkTheme() {
        val next = !darkTheme.value
        appPrefs.edit().putBoolean("dark_theme", next).apply()
        darkTheme.value = next
    }
    fun setAccentColor(hex: Long) {
        appPrefs.edit().putLong("accent_hex", hex).apply()
        accentHex.value = hex
    }
    fun continueOfflineLocal() {
        GoogleDriveAuthManager.saveSignedInUser(getApplication(), "offline@local", "")
        userEmailFlow.value = "offline@local"
        userNameFlow.value = ""
    }

    fun addTransactions(txs: List<TransactionEntity>) = viewModelScope.launch {
        // Validate raw amounts BEFORE sanitizing so oversized values are rejected rather than silently clamped
        val valid = txs.filter { Money.isValidAmount(it.amount) }
        if (valid.isNotEmpty()) repository.insertTransactionsSynced(valid)
    }

    /**
     * Crash-safe, idempotent recurring-bill auto-logger:
     * Checks existing occurrence tags in Room, inserts only new occurrences on IO,
     * and returns the inserted count so callers advance SharedPreferences due dates ONLY after Room commits.
     */
    suspend fun insertAutoLoggedBillTransactionsIdempotent(txs: List<TransactionEntity>): Int =
        withContext(Dispatchers.IO) {
            val valid = txs
                .filter { Money.isValidAmount(it.amount) }
                .map { LedgerInvariants.syncTransactionFromMajor(it) }
            if (valid.isEmpty()) return@withContext 0
            val existingNotes = dao.getBillRefNotesOnce().toSet()
            val toInsert = valid.filter { tx ->
                val refTag = Regex("""\[bill-ref:[^\]]+\]""").find(tx.note)?.value
                refTag == null || existingNotes.none { it.contains(refTag) }
            }
            if (toInsert.isNotEmpty()) {
                dao.insertTransactions(toInsert)
            }
            toInsert.size
        }

    fun addOrderVaultTransactions(txs: List<TransactionEntity>) = viewModelScope.launch {
        val valid = txs.filter { Money.isValidAmount(it.amount) }
        if (valid.isNotEmpty()) repository.insertTransactionsIgnoreConflictsSynced(valid)
    }
    fun deleteTransaction(tx: TransactionEntity) = viewModelScope.launch { repository.deleteTransactionAtomic(tx) }
    fun restoreTransaction(tx: TransactionEntity) = viewModelScope.launch {
        repository.insertTransactionSynced(tx)
    }
    fun bulkUpdateTransactionCategory(txIds: List<Long>, newCategoryId: Long) = viewModelScope.launch {
        if (txIds.isEmpty()) return@launch
        withContext(Dispatchers.IO) {
            db.withTransaction {
                txIds.chunked(400).forEach { chunk -> dao.bulkUpdateCategoryForTransactions(chunk, newCategoryId) }
            }
        }
    }

    fun bulkUpdateTransactionWallet(txIds: List<Long>, newWalletId: Long) = viewModelScope.launch {
        if (txIds.isEmpty()) return@launch
        withContext(Dispatchers.IO) {
            db.withTransaction {
                txIds.chunked(400).forEach { chunk -> dao.bulkUpdateWalletForTransactions(chunk, newWalletId) }
            }
        }
    }

    fun bulkDeleteTransactions(txs: List<TransactionEntity>) = viewModelScope.launch {
        val ids = txs.map { it.id }
        if (ids.isEmpty()) return@launch
        withContext(Dispatchers.IO) {
            db.withTransaction {
                ids.chunked(400).forEach { chunk -> dao.deleteTransactionsByIds(chunk) }
            }
            if (txs.any { it.note.contains("[receipt:") }) {
                val activeNotes = dao.getTransactionsOnce().map { it.note }
                ReceiptAttachmentStore.pruneOrphanReceipts(getApplication(), activeNotes)
            }
        }
    }
    fun bulkUpdateCategory(txs: List<TransactionEntity>, categoryId: Long) =
        bulkUpdateTransactionCategory(txs.map { it.id }, categoryId)

    private val orderVaultSyncMutex = Mutex()

    fun importOrderVaultOrders(
        vaultOrders: List<VaultOrder>,
        targetWalletId: Long?,
        targetCategoryId: Long?,
        isAuto: Boolean,
        onDone: (insertedCount: Int, skippedExistingCount: Int, skippedUndatedCount: Int) -> Unit = { _, _, _ -> }
    ) = viewModelScope.launch {
        val (inserted, skippedExisting, skippedUndated) = orderVaultCoordinator.importOrders(
            vaultOrders = vaultOrders,
            targetWalletId = targetWalletId,
            selectedWalletId = selectedWalletId.value,
            targetCategoryId = targetCategoryId,
            isAuto = isAuto
        )
        onDone(inserted, skippedExisting, skippedUndated)
    }

    fun purgeFailedOrderVaultTransactions(failedCanonicalIds: Collection<String>) = viewModelScope.launch {
        orderVaultCoordinator.purgeFailedTransactions(failedCanonicalIds)
    }

    fun mergeOrderIntoExistingTx(
        order: VaultOrder,
        existingTx: TransactionEntity,
        updateTitle: Boolean = false,
        onDone: (String) -> Unit = {}
    ) = mergeOrdersIntoExistingTx(
        orders = listOf(order),
        existingTx = existingTx,
        updateTitle = updateTitle,
        onDone = onDone
    )

    fun mergeOrdersIntoExistingTx(
        orders: List<VaultOrder>,
        existingTx: TransactionEntity,
        updateTitle: Boolean = false,
        onDone: (String) -> Unit = {}
    ) = viewModelScope.launch {
        if (orders.isEmpty()) {
            onDone("No orders selected to merge.")
            return@launch
        }
        val msg = orderVaultCoordinator.mergeOrdersIntoExistingTx(orders, existingTx, updateTitle)
        onDone(msg)
    }

    fun autoMatchAndUpdateOldRecords(
        orders: List<VaultOrder>,
        onDone: (updatedCount: Int, actionRequiredCount: Int) -> Unit
    ) = viewModelScope.launch {
        val (updated, actionReq) = orderVaultCoordinator.autoMatchAndUpdateOldRecords(orders)
        onDone(updated, actionReq)
    }

    fun updateOrderVaultNotesByDateAndAmount(
        orders: List<VaultOrder>,
        onDone: (updatedCount: Int) -> Unit
    ) = viewModelScope.launch {
        val updated = orderVaultCoordinator.updateMatchingNotesByDateAndAmount(orders)
        onDone(updated)
    }

    fun updateTransaction(tx: TransactionEntity) = viewModelScope.launch {
        if (!Money.isValidAmount(tx.amount)) return@launch
        repository.updateTransactionSynced(tx)
        StatementImportReconciler.extractUpiId(tx.title, tx.note)?.let { upiId ->
            upsertAssociatedTitleInternal(upiId, tx.categoryId, isExactMatch = false)
        }
    }
    fun markTransactionPaid(tx: TransactionEntity) = viewModelScope.launch { repository.updateTransactionSynced(tx.copy(isPaid = true)) }

    fun addWallet(name: String, initialBalance: Double, colorHex: Long) = viewModelScope.launch {
        val cleanName = Money.sanitizeText(name)
        if (cleanName.isBlank()) return@launch
        repository.insertWalletSynced(
            WalletEntity(name = cleanName, initialBalance = Money.sanitize(initialBalance), colorHex = colorHex)
        )
    }

    fun addCategory(
        name: String,
        parentCategoryId: Long? = null,
        isIncome: Boolean = false,
        colorHex: Long = 0xFF6366F1,
        iconKey: String? = null,
        onCreated: (Long) -> Unit = {}
    ) =
        viewModelScope.launch {
            val clean = Money.sanitizeText(name)
            if (clean.isBlank()) return@launch
            val parentName = parentCategoryId?.let { pid ->
                dao.getCategoriesOnce().firstOrNull { it.id == pid }?.name
            }
            val resolvedIconKey = iconKey?.takeIf { it.isNotBlank() }
                ?: CategoryIconPack.encodePackIcon(
                    CategoryIconPack.resolveIconForCategory(
                        name = clean,
                        parentName = parentName,
                        isIncome = isIncome
                    ).id
                )
                ?: if (parentCategoryId != null) "subdirectory_arrow_right" else "category"
            val newId = dao.insertCategory(
                CategoryEntity(
                    name = clean,
                    parentCategoryId = parentCategoryId,
                    iconKey = resolvedIconKey,
                    colorHex = colorHex,
                    isIncome = isIncome
                )
            )
            onCreated(newId)
        }

    suspend fun resolveTargetCategoryId(
        parentNameInput: String,
        subNameInput: String,
        fallbackCategoryId: Long,
        isIncome: Boolean = false
    ): Long {
        val pClean = Money.sanitizeText(parentNameInput)
        val sClean = Money.sanitizeText(subNameInput)
        if (pClean.isBlank()) return fallbackCategoryId

        val existing = dao.getCategoriesOnce()
        var parentCat = existing.firstOrNull {
            it.parentCategoryId == null && it.isIncome == isIncome && it.name.equals(pClean, ignoreCase = true)
        }
        if (parentCat == null) {
            val newParentId = dao.insertCategory(
                CategoryEntity(
                    name = pClean,
                    parentCategoryId = null,
                    iconKey = "category",
                    colorHex = 0xFF6366F1,
                    isIncome = isIncome
                )
            )
            parentCat = CategoryEntity(id = newParentId, name = pClean, isIncome = isIncome)
        }

        if (sClean.isBlank()) return parentCat.id

        val latest = dao.getCategoriesOnce()
        val existingSub = latest.firstOrNull {
            it.parentCategoryId == parentCat.id && it.name.equals(sClean, ignoreCase = true)
        }
        if (existingSub != null) return existingSub.id

        return dao.insertCategory(
            CategoryEntity(
                name = sClean,
                parentCategoryId = parentCat.id,
                iconKey = "subdirectory_arrow_right",
                colorHex = parentCat.colorHex,
                isIncome = isIncome
            )
        )
    }

    fun saveTransactionsSmart(
        parentCategoryName: String,
        subCategoryName: String,
        fallbackCategoryId: Long,
        isIncome: Boolean = false,
        buildBatch: (Long) -> List<TransactionEntity>
    ) = viewModelScope.launch {
        val targetCatId = resolveTargetCategoryId(parentCategoryName, subCategoryName, fallbackCategoryId, isIncome)
        val valid = buildBatch(targetCatId).filter { Money.isValidAmount(it.amount) }
        if (valid.isNotEmpty()) repository.insertTransactionsSynced(valid)
    }

    fun updateTransactionSmart(
        tx: TransactionEntity,
        parentCategoryName: String,
        subCategoryName: String
    ) = viewModelScope.launch {
        if (!Money.isValidAmount(tx.amount)) return@launch
        val targetCatId = resolveTargetCategoryId(parentCategoryName, subCategoryName, tx.categoryId, tx.type == TxType.INCOME)
        repository.updateTransactionSynced(tx.copy(categoryId = targetCatId))
        StatementImportReconciler.extractUpiId(tx.title, tx.note)?.let { upiId ->
            upsertAssociatedTitleInternal(upiId, targetCatId, isExactMatch = false)
        }
    }

    fun mergeCategories(fromCategoryId: Long, toCategoryId: Long, onResult: (Boolean, String) -> Unit = { _, _ -> }) = viewModelScope.launch {
        if (fromCategoryId == toCategoryId) {
            onResult(false, "Choose two different categories.")
            return@launch
        }
        val allCats = dao.getCategoriesOnce().associateBy { it.id }
        val fromCat = allCats[fromCategoryId]
        val toCat = allCats[toCategoryId]
        if (fromCat == null || toCat == null) {
            onResult(false, "Selected category no longer exists.")
            return@launch
        }
        if (fromCat.isIncome != toCat.isIncome) {
            onResult(false, "Cannot merge an expense category with an income category.")
            return@launch
        }
        // Cycle guard: ensure `toCategoryId` is not a descendant of `fromCategoryId`
        var cursor: Long? = toCat.parentCategoryId
        var hops = 0
        while (cursor != null && hops < 50) {
            if (cursor == fromCategoryId) {
                onResult(false, "Cannot merge a parent category into one of its own subcategories.")
                return@launch
            }
            cursor = allCats[cursor]?.parentCategoryId
            hops++
        }
        val hasSubs = allCats.values.any { it.parentCategoryId == fromCategoryId }
        if (hasSubs && toCat.parentCategoryId != null) {
            onResult(false, "Cannot merge a parent category with subcategories into a subcategory.")
            return@launch
        }
        db.withTransaction {
            dao.reassignTransactionsCategory(fromCategoryId, toCategoryId)
            dao.reassignSubcategoriesParent(fromCategoryId, toCategoryId)
            dao.reassignBudgetsCategory(fromCategoryId, toCategoryId)
            dao.reassignAssociatedTitlesCategory(fromCategoryId, toCategoryId)
            dao.deleteCategoryById(fromCategoryId)
        }
        if (OrderVaultStore.getSyncCategoryId(getApplication()) == fromCategoryId) {
            OrderVaultStore.setSyncCategoryId(getApplication(), toCategoryId)
        }
        onResult(true, "Categories merged")
    }

    fun mergeMultipleCategories(
        fromCategoryIds: Collection<Long>,
        toCategoryId: Long,
        onResult: (Boolean, String) -> Unit = { _, _ -> }
    ) = viewModelScope.launch {
        val uniqueFrom = fromCategoryIds.filter { it != toCategoryId }.distinct()
        if (uniqueFrom.isEmpty()) {
            onResult(false, "Select at least one category different from the target.")
            return@launch
        }
        val allCats = dao.getCategoriesOnce().associateBy { it.id }
        val toCat = allCats[toCategoryId]
        if (toCat == null) {
            onResult(false, "Target category no longer exists.")
            return@launch
        }
        val validSources = mutableListOf<CategoryEntity>()
        for (srcId in uniqueFrom) {
            val src = allCats[srcId] ?: continue
            if (src.isIncome != toCat.isIncome) continue
            var cursor: Long? = toCat.parentCategoryId
            var isAncestor = false
            var hops = 0
            while (cursor != null && hops < 50) {
                if (cursor == srcId) {
                    isAncestor = true
                    break
                }
                cursor = allCats[cursor]?.parentCategoryId
                hops++
            }
            if (isAncestor) continue
            val hasSubs = allCats.values.any { it.parentCategoryId == srcId && it.id !in uniqueFrom }
            if (hasSubs && toCat.parentCategoryId != null) continue
            validSources.add(src)
        }
        if (validSources.isEmpty()) {
            onResult(false, "Selected categories could not be merged into ${toCat.name}.")
            return@launch
        }
        // Merge children first, then parents
        val ordered = validSources.sortedByDescending { it.parentCategoryId != null }
        db.withTransaction {
            for (src in ordered) {
                dao.reassignTransactionsCategory(src.id, toCategoryId)
                dao.reassignSubcategoriesParent(src.id, toCategoryId)
                dao.reassignBudgetsCategory(src.id, toCategoryId)
                dao.reassignAssociatedTitlesCategory(src.id, toCategoryId)
                dao.deleteCategoryById(src.id)
            }
        }
        val mergedIds = ordered.mapTo(HashSet()) { it.id }
        if (OrderVaultStore.getSyncCategoryId(getApplication()) in mergedIds) {
            OrderVaultStore.setSyncCategoryId(getApplication(), toCategoryId)
        }
        onResult(true, "Merged ${ordered.size} into ${toCat.name}")
    }

    fun addBudgetPaise(name: String, limitPaise: Long, categoryId: Long?, colorHex: Long = 0xFF10B981L) = viewModelScope.launch {
        val cleanName = Money.sanitizeText(name)
        if (cleanName.isBlank() || limitPaise <= 0L) return@launch
        repository.insertBudgetSynced(
            BudgetEntity(
                name = cleanName,
                limitAmount = Money.fromPaise(limitPaise),
                limitAmountPaise = limitPaise,
                categoryId = categoryId,
                colorHex = colorHex
            )
        )
    }

    fun addBudget(name: String, limit: Double, categoryId: Long?, colorHex: Long = 0xFF10B981L) =
        addBudgetPaise(name, if (Money.isValidAmount(limit)) Money.toPaise(limit) else 0L, categoryId, colorHex)
    fun deleteBudget(b: BudgetEntity) = viewModelScope.launch { dao.deleteBudget(b) }

    fun updateWallet(wallet: WalletEntity) = viewModelScope.launch {
        val cleanName = Money.sanitizeText(wallet.name)
        if (cleanName.isBlank()) return@launch
        repository.updateWalletSynced(wallet.copy(name = cleanName))
    }
    fun deleteWalletSafe(walletId: Long, onDone: (Boolean, String) -> Unit) = viewModelScope.launch {
        val allWallets = dao.getWalletsOnce()
        if (allWallets.size <= 1) {
            onDone(false, "Cannot delete the last remaining account.")
            return@launch
        }
        val txCount = dao.countTransactionsForWallet(walletId)
        val budgets = dao.getBudgetsOnce()
        if (txCount > 0) {
            onDone(false, "Account has transactions. Move or delete them first.")
            return@launch
        }
        if (budgets.any { it.walletId == walletId }) {
            onDone(false, "Account is linked to a budget. Delete or update that budget first.")
            return@launch
        }
        dao.deleteWalletById(walletId)
        if (selectedWalletId.value == walletId) selectedWalletId.value = null
        if (OrderVaultStore.getSyncWalletId(getApplication()) == walletId) {
            OrderVaultStore.clearSyncWalletId(getApplication())
        }
        onDone(true, "Account deleted")
    }

    fun updateCategory(cat: CategoryEntity) = viewModelScope.launch {
        val cleanName = Money.sanitizeText(cat.name)
        if (cleanName.isBlank()) return@launch
        dao.updateCategory(cat.copy(name = cleanName))
    }
    fun deleteCategorySafe(catId: Long, onDone: (Boolean, String) -> Unit) = viewModelScope.launch {
        val txCount = dao.countTransactionsForCategory(catId)
        val cats = dao.getCategoriesOnce()
        val budgets = dao.getBudgetsOnce()
        val assocTitles = dao.getAssociatedTitlesOnce()
        if (txCount > 0 || cats.any { it.parentCategoryId == catId }) {
            onDone(false, "Category has transactions or subcategories. Merge or reassign them first.")
            return@launch
        }
        if (budgets.any { it.categoryId == catId }) {
            onDone(false, "Category is linked to a budget. Delete or update that budget first.")
            return@launch
        }
        assocTitles.filter { it.categoryId == catId }.forEach { dao.deleteAssociatedTitleById(it.id) }
        dao.deleteCategoryById(catId)
        if (OrderVaultStore.getSyncCategoryId(getApplication()) == catId) {
            OrderVaultStore.clearSyncCategoryId(getApplication())
        }
        onDone(true, "Category deleted")
    }

    fun bulkDeleteCategoriesSafe(
        catIds: Collection<Long>,
        onDone: (Int, Int, String) -> Unit = { _, _, _ -> }
    ) = viewModelScope.launch {
        val uniqueIds = catIds.distinct()
        if (uniqueIds.isEmpty()) {
            onDone(0, 0, "No categories selected")
            return@launch
        }
        val allCats = dao.getCategoriesOnce().associateBy { it.id }
        // Delete subcategories before parents so selecting a parent + its 0-tx subcategories works cleanly
        val ordered = uniqueIds.sortedByDescending { allCats[it]?.parentCategoryId != null }
        val budgets = dao.getBudgetsOnce()
        val assocTitles = dao.getAssociatedTitlesOnce()
        var deleted = 0
        var skipped = 0
        val remainingCats = allCats.toMutableMap()

        for (id in ordered) {
            val txCount = dao.countTransactionsForCategory(id)
            val hasChildren = remainingCats.values.any { it.parentCategoryId == id }
            val hasBudget = budgets.any { it.categoryId == id }
            if (txCount > 0 || hasChildren || hasBudget) {
                skipped++
                continue
            }
            assocTitles.filter { it.categoryId == id }.forEach { dao.deleteAssociatedTitleById(it.id) }
            dao.deleteCategoryById(id)
            remainingCats.remove(id)
            if (OrderVaultStore.getSyncCategoryId(getApplication()) == id) {
                OrderVaultStore.clearSyncCategoryId(getApplication())
            }
            deleted++
        }
        val msg = when {
            deleted > 0 && skipped == 0 -> "Deleted $deleted item(s)"
            deleted > 0 && skipped > 0 -> "Deleted $deleted item(s) • Skipped $skipped in use"
            else -> "Skipped $skipped item(s) with transactions, subcategories, or budgets"
        }
        onDone(deleted, skipped, msg)
    }

    fun addAssociatedTitle(title: String, categoryId: Long, isExactMatch: Boolean = false) = viewModelScope.launch {
        val clean = Money.sanitizeText(title)
        if (clean.isNotBlank()) {
            dao.insertAssociatedTitle(AssociatedTitleEntity(title = clean, categoryId = categoryId, isExactMatch = isExactMatch))
        }
    }
    fun deleteAssociatedTitle(id: Long) = viewModelScope.launch { dao.deleteAssociatedTitleById(id) }

    fun renameOrMergeCategoryTitles(
        categoryId: Long,
        sourceTitles: Set<String>,
        targetTitle: String,
        onResult: (Int) -> Unit = {}
    ) = viewModelScope.launch {
        val cleanTarget = Money.sanitizeText(targetTitle).trim()
        val normalizedSources = sourceTitles.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        if (cleanTarget.isBlank() || normalizedSources.isEmpty()) {
            onResult(0)
            return@launch
        }
        val sourceLower = normalizedSources.map { it.lowercase() }.toSet()
        val matchingTxs = dao.getTransactionsOnce().filter { tx ->
            tx.categoryId == categoryId && tx.title.trim() in normalizedSources && tx.title.trim() != cleanTarget
        }
        matchingTxs.forEach { tx ->
            repository.updateTransactionSynced(tx.copy(title = cleanTarget))
        }
        val existingRules = dao.getAssociatedTitlesOnce().filter { it.categoryId == categoryId }
        val affectedRules = existingRules.filter { it.title.trim().lowercase() in sourceLower }
        if (affectedRules.isNotEmpty()) {
            val hadExact = affectedRules.any { it.isExactMatch }
            affectedRules.forEach { dao.deleteAssociatedTitleById(it.id) }
            val stillHasTarget = existingRules.any {
                it.id !in affectedRules.map { r -> r.id }.toSet() &&
                    it.title.trim().equals(cleanTarget, ignoreCase = true)
            }
            if (!stillHasTarget) {
                dao.insertAssociatedTitle(
                    AssociatedTitleEntity(
                        title = cleanTarget,
                        categoryId = categoryId,
                        isExactMatch = hadExact
                    )
                )
            }
        }
        onResult(matchingTxs.size)
    }

    fun saveUpiCategoryRule(upiId: String, categoryId: Long) = viewModelScope.launch {
        val cleanUpi = Money.sanitizeText(upiId).trim().lowercase()
        if (cleanUpi.isNotBlank()) {
            upsertAssociatedTitleInternal(cleanUpi, categoryId, isExactMatch = false)
        }
    }

    private suspend fun upsertAssociatedTitleInternal(
        key: String,
        categoryId: Long,
        isExactMatch: Boolean
    ) {
        val clean = Money.sanitizeText(key).trim()
        if (clean.isBlank()) return
        val existing = dao.getAssociatedTitlesOnce()
            .filter { it.title.trim().equals(clean, ignoreCase = true) }
        if (existing.size == 1 && existing.first().categoryId == categoryId) return
        existing.forEach { dao.deleteAssociatedTitleById(it.id) }
        dao.insertAssociatedTitle(
            AssociatedTitleEntity(
                title = clean,
                categoryId = categoryId,
                isExactMatch = isExactMatch
            )
        )
    }

    fun updateBudget(budget: BudgetEntity) = viewModelScope.launch {
        val cleanName = Money.sanitizeText(budget.name)
        if (cleanName.isBlank()) return@launch
        repository.updateBudgetSynced(budget.copy(name = cleanName))
    }
    fun updateGoal(goal: GoalEntity) = viewModelScope.launch {
        val cleanName = Money.sanitizeText(goal.name)
        if (cleanName.isBlank()) return@launch
        repository.updateGoalSynced(goal.copy(name = cleanName))
    }


    fun addGoalPaise(name: String, targetPaise: Long, savedPaise: Long, colorHex: Long = 0xFF3B82F6L) = viewModelScope.launch {
        val cleanName = Money.sanitizeText(name)
        if (cleanName.isBlank() || targetPaise <= 0L) return@launch
        val safeSavedPaise = savedPaise.coerceAtLeast(0L)
        repository.insertGoalSynced(
            GoalEntity(
                name = cleanName,
                targetAmount = Money.fromPaise(targetPaise),
                savedAmount = Money.fromPaise(safeSavedPaise),
                targetAmountPaise = targetPaise,
                savedAmountPaise = safeSavedPaise,
                colorHex = colorHex
            )
        )
    }

    fun addGoal(name: String, target: Double, saved: Double, colorHex: Long = 0xFF3B82F6L) =
        addGoalPaise(
            name = name,
            targetPaise = if (Money.isValidAmount(target)) Money.toPaise(target) else 0L,
            savedPaise = if (saved > 0.0) Money.toPaise(saved) else 0L,
            colorHex = colorHex
        )

    fun contributeToGoalPaise(goal: GoalEntity, amountPaise: Long) = viewModelScope.launch {
        if (amountPaise <= 0L) return@launch
        val updatedPaise = (goal.effectiveSavedAmountPaise + amountPaise).coerceAtLeast(0L)
        repository.updateGoalSynced(
            goal.copy(
                savedAmount = Money.fromPaise(updatedPaise),
                savedAmountPaise = updatedPaise
            )
        )
    }

    fun contributeToGoal(goal: GoalEntity, amount: Double) =
        contributeToGoalPaise(goal, if (Money.isValidAmount(amount)) Money.toPaise(amount) else 0L)
    fun deleteGoal(g: GoalEntity) = viewModelScope.launch { dao.deleteGoal(g) }

    fun importCashewSql(uri: Uri, onResult: (Result<CashewImportSummary>) -> Unit) = viewModelScope.launch {
        val result = withContext(Dispatchers.IO) {
            runCatchingNonCancellation {
                val summary = CashewSqlImporter.importFromUri(getApplication(), db, uri)
                resetOrderVaultPrefsAfterRestore()
                summary
            }
        }
        onResult(result)
    }

    fun exportCashewSqlBytes(onReady: (Result<ByteArray>) -> Unit) = viewModelScope.launch {
        val result = withContext(Dispatchers.IO) {
            runCatchingNonCancellation { CashewSqlExporter.buildCashewSqliteBytes(getApplication(), dao) }
        }
        onReady(result)
    }

    fun buildExportCsv(onReady: (Result<String>) -> Unit) = viewModelScope.launch {
        val state = uiState.value
        val result = withContext(Dispatchers.Default) {
            runCatchingNonCancellation {
                BackupAndCsvManager.exportTransactionsCsv(
                    transactions = state.filteredTransactions,
                    wallets = state.wallets.associateBy { it.id },
                    categories = state.categories.associateBy { it.id }
                )
            }
        }
        onReady(result)
    }

    fun importStatementTransactions(
        transactions: List<TransactionEntity>,
        onDone: (Result<Int>) -> Unit
    ) = viewModelScope.launch {
        val result = withContext(Dispatchers.IO) {
            runCatchingNonCancellation {
                val valid = transactions
                    .filter { it.effectiveAmountPaise > 0L && Money.isValidAmount(Money.fromPaise(it.effectiveAmountPaise)) }
                    .map { LedgerInvariants.synchronizeTransactionAmounts(it) }
                if (valid.isNotEmpty()) {
                    dao.insertTransactions(valid).count { it != -1L }
                } else {
                    0
                }
            }
        }
        onDone(result)
    }

    fun importCsv(csvText: String, onDone: (Result<Int>) -> Unit) = viewModelScope.launch {
        val state = uiState.value
        val targetWalletId = state.selectedWalletId ?: state.wallets.firstOrNull()?.id ?: 1L
        val result = withContext(Dispatchers.Default) {
            runCatchingNonCancellation {
                if (csvText.isBlank()) throw IllegalArgumentException("CSV file is empty.")
                val parsed = BackupAndCsvManager.parseCsvToTransactions(csvText, targetWalletId, state.categories, state.wallets, state.transactions)
                if (parsed.isNotEmpty()) {
                    dao.insertTransactions(parsed.map { LedgerInvariants.syncTransactionFromMajor(it) }).count { it != -1L }
                } else 0
            }
        }
        onDone(result)
    }

    fun exportDriveJson(onReady: (Result<String>) -> Unit) = viewModelScope.launch {
        val result = withContext(Dispatchers.Default) {
            runCatchingNonCancellation { BackupAndCsvManager.exportFullBackupJson(dao, getApplication(), db) }
        }
        onReady(result)
    }

    fun restoreDriveJson(jsonStr: String, onDone: (Result<Int>) -> Unit) = viewModelScope.launch {
        val result = withContext(Dispatchers.Default) {
            runCatchingNonCancellation {
                if (jsonStr.isBlank()) throw IllegalArgumentException("Backup file is empty or unreadable.")
                val unwrappedJson = GoogleDriveAuthManager.unwrapDownloadedPayload(getApplication(), jsonStr)
                val count = BackupAndCsvManager.restoreFullBackupJson(db, dao, unwrappedJson, getApplication())
                resetOrderVaultPrefsAfterRestore()
                count
            }
        }
        onDone(result)
    }

    fun repairAlreadySyncedOrderVaultData(onDone: (SyncedRepairSummary) -> Unit) = viewModelScope.launch {
        val summary = orderVaultCoordinator.repairAlreadySyncedData()
        onDone(summary)
    }

    fun bulkUpdateCategoryByIds(ids: Set<Long>, categoryId: Long) = viewModelScope.launch {
        if (ids.isEmpty()) return@launch
        withContext(Dispatchers.IO) { dao.bulkUpdateCategoryForTransactions(ids.toList(), categoryId) }
    }

    fun bulkMoveWalletByIds(ids: Set<Long>, walletId: Long) = viewModelScope.launch {
        if (ids.isEmpty()) return@launch
        withContext(Dispatchers.IO) { dao.bulkUpdateWalletForTransactions(ids.toList(), walletId) }
    }

    fun bulkToggleTagByIds(ids: Set<Long>, tag: String, add: Boolean) = viewModelScope.launch {
        val norm = TransactionTagEngine.normalizeTag(tag)
        if (ids.isEmpty() || norm.isEmpty()) return@launch
        withContext(Dispatchers.IO) {
            val updated = uiState.value.transactions
                .filter { it.id in ids }
                .map { tx ->
                    val nextNote = if (add) TransactionTagEngine.appendTag(tx.note, norm)
                    else TransactionTagEngine.removeTag(tx.note, norm)
                    tx.copy(note = nextNote)
                }
            if (updated.isNotEmpty()) dao.updateTransactions(updated)
        }
    }

    fun bulkSetBudgetExcludedByIds(ids: Set<Long>, excluded: Boolean) = viewModelScope.launch {
        if (ids.isEmpty()) return@launch
        withContext(Dispatchers.IO) {
            val updated = uiState.value.transactions
                .filter { it.id in ids }
                .map { tx -> tx.copy(note = BudgetEnhancementsStore.setBudgetExcluded(tx.note, excluded)) }
            if (updated.isNotEmpty()) dao.updateTransactions(updated)
        }
    }

    fun bulkDeleteTransactionsByIds(ids: Set<Long>) = viewModelScope.launch {
        if (ids.isEmpty()) return@launch
        withContext(Dispatchers.IO) { dao.deleteTransactionsByIds(ids.toList()) }
    }

    fun recordLoanSettlement(tx: TransactionEntity) = viewModelScope.launch {
        if (tx.effectiveAmountPaise <= 0L) return@launch
        withContext(Dispatchers.IO) { repository.insertTransactionSynced(tx) }
    }

    fun removeAllOrderVaultSyncedTransactions(onDone: (Int) -> Unit) = viewModelScope.launch {
        val removedCount = orderVaultCoordinator.removeAllSyncedTransactions()
        onDone(removedCount)
    }
}

private fun hasSecondaryLocalData(localJson: String): Boolean {
    val root = runCatching { JSONObject(localJson) }.getOrNull() ?: return false
    val mileageObj = root.optJSONObject("mileage")
    val hasMileage = (mileageObj?.optJSONArray("entries")?.length() ?: 0) > 0 ||
        (mileageObj?.optJSONArray("vehicles")?.length() ?: 0) > 0 ||
        (mileageObj?.optJSONArray("logs")?.length() ?: 0) > 0
    val hasWeight = (root.optJSONObject("weightTracker")?.optJSONArray("entries")?.length() ?: 0) > 0
    val khataObj = root.optJSONObject("businessKhataInventory")
    val hasKhata = (khataObj?.optJSONArray("khataEntries")?.length() ?: 0) > 0 ||
        (khataObj?.optJSONArray("inventoryItems")?.length() ?: 0) > 0
    val hasOptionalModules = listOf("hub2027", "reserveLab", "gpsOdometer").any { key ->
        (root.optJSONObject(key)?.length() ?: 0) > 0
    }
    return hasMileage || hasWeight || hasKhata || hasOptionalModules
}
