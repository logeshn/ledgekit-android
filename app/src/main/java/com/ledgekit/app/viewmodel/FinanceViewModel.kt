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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.round

data class FinanceUiState(
    val wallets: List<WalletEntity> = emptyList(),
    val selectedWalletId: Long? = null,
    val categories: List<CategoryEntity> = emptyList(),
    val transactions: List<TransactionEntity> = emptyList(),
    val budgets: List<BudgetEntity> = emptyList(),
    val goals: List<GoalEntity> = emptyList(),
    val associatedTitles: List<AssociatedTitleEntity> = emptyList(),
    val darkTheme: Boolean = true,
    val accentHex: Long = 0xFF2563EB,
    val userEmail: String? = null,
    val userName: String? = null,
    val lastDriveSyncMillis: Long = 0L,
    val biometricLockEnabled: Boolean = false,
    val onboardingCompleted: Boolean = true
) {
    // Cached lookups: built once per state emission instead of per row.
    // Previously categoryEmoji()/categoryDisplayName() rebuilt
    // associateBy on every call and walletBalance() scanned all
    // transactions per wallet — O(rows × txs) on every recomposition.
    private val categoryById: Map<Long, CategoryEntity> by lazy {
        categories.associateBy { it.id }
    }

    private fun endOfTodayMillis(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }.timeInMillis

    fun isUpcoming(tx: TransactionEntity, cutoffMillis: Long = endOfTodayMillis()): Boolean =
        !tx.isPaid || tx.dateMillis > cutoffMillis

    private val walletBalancesPaise: Map<Long, Long> by lazy {
        val cutoff = endOfTodayMillis()
        val balances = wallets.associate { it.id to it.effectiveInitialBalancePaise }.toMutableMap()
        for (tx in transactions) {
            if (isUpcoming(tx, cutoff)) continue
            val amtPaise = tx.effectiveAmountPaise
            when (tx.type) {
                TxType.INCOME -> balances[tx.walletId] = (balances[tx.walletId] ?: 0L) + amtPaise
                TxType.EXPENSE -> balances[tx.walletId] = (balances[tx.walletId] ?: 0L) - amtPaise
                TxType.TRANSFER -> {
                    balances[tx.walletId] = (balances[tx.walletId] ?: 0L) - amtPaise
                    tx.toWalletId?.let { balances[it] = (balances[it] ?: 0L) + amtPaise }
                }
                TxType.BORROWED -> balances[tx.walletId] = (balances[tx.walletId] ?: 0L) + amtPaise
                TxType.LENT -> balances[tx.walletId] = (balances[tx.walletId] ?: 0L) - amtPaise
            }
        }
        balances
    }

    private val walletBalances: Map<Long, Double> by lazy {
        walletBalancesPaise.mapValues { (_, paise) -> Money.fromPaise(paise) }
    }

    val filteredTransactions: List<TransactionEntity>
        get() = if (selectedWalletId == null) transactions
        else transactions.filter { it.walletId == selectedWalletId || it.toWalletId == selectedWalletId }

    val analyticsTransactions: List<TransactionEntity>
        get() = if (selectedWalletId != null) filteredTransactions
        else {
            val primarySymbol = wallets.firstOrNull()?.currencySymbol ?: "₹"
            val walletIds = wallets.filter { it.currencySymbol == primarySymbol }.map { it.id }.toSet()
            transactions.filter { it.walletId in walletIds || it.toWalletId?.let { destId -> destId in walletIds } == true }
        }

    fun categoryEmoji(catId: Long): String {
        val cat = categoryById[catId] ?: return "🏷️"
        val parent = cat.parentCategoryId?.let { categoryById[it] }
        return CategoryEmojiHelper.emojiFor(cat.name, parent?.name, cat.isIncome)
    }

    fun categoryDisplayName(catId: Long): String {
        val cat = categoryById[catId] ?: return "Other"
        val parent = cat.parentCategoryId?.let { categoryById[it] }
        val em = CategoryEmojiHelper.emojiFor(cat.name, parent?.name, cat.isIncome)
        return if (parent != null) "$em ${parent.name} › ${cat.name}" else "$em ${cat.name}"
    }

    fun walletBalance(wallet: WalletEntity): Double =
        walletBalances[wallet.id] ?: Money.fromPaise(wallet.effectiveInitialBalancePaise)

    val currencySubtotals: List<CurrencySubtotal>
        get() = CurrencyCatalog.computeSubtotals(wallets, walletBalances)

    val isMultiCurrency: Boolean
        get() = currencySubtotals.size > 1

    val primaryCurrencyIso: String
        get() = CurrencyCatalog.resolveIsoCode(totalBalanceCurrencySymbol)

    val totalBalance: Double
        get() = if (selectedWalletId == null) {
            val primaryIso = CurrencyCatalog.resolveIsoCode(wallets.firstOrNull()?.currencySymbol ?: "₹")
            val totalPaise = wallets
                .filter { CurrencyCatalog.resolveIsoCode(it.currencySymbol) == primaryIso }
                .sumOf { walletBalancesPaise[it.id] ?: it.effectiveInitialBalancePaise }
            Money.fromPaise(totalPaise)
        } else {
            wallets.firstOrNull { it.id == selectedWalletId }?.let { walletBalance(it) } ?: 0.0
        }

    val totalBalanceCurrencySymbol: String
        get() = wallets.firstOrNull { it.id == selectedWalletId }?.currencySymbol
            ?: wallets.firstOrNull()?.currencySymbol ?: "₹"

    private fun isCurrentMonth(millis: Long): Boolean {
        val now = Calendar.getInstance()
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        return now.get(Calendar.YEAR) == cal.get(Calendar.YEAR) &&
            now.get(Calendar.MONTH) == cal.get(Calendar.MONTH)
    }

    val monthIncome: Double
        get() {
            val cutoff = endOfTodayMillis()
            val paise = analyticsTransactions
                .filter { !isUpcoming(it, cutoff) && it.type == TxType.INCOME && isCurrentMonth(it.dateMillis) }
                .sumOf { it.effectiveAmountPaise }
            return Money.fromPaise(paise)
        }

    val monthExpense: Double
        get() {
            val cutoff = endOfTodayMillis()
            val paise = analyticsTransactions
                .filter { !isUpcoming(it, cutoff) && it.type == TxType.EXPENSE && isCurrentMonth(it.dateMillis) }
                .sumOf { it.effectiveAmountPaise }
            return Money.fromPaise(paise)
        }

    fun budgetSpent(budget: BudgetEntity): Double =
        SpendAlertManager.calculateBudgetSpent(
            budget = budget,
            transactions = transactions,
            categories = categories,
            wallets = wallets
        )
}


data class SyncedRepairSummary(
    val updatedCategories: Int,
    val fixedDates: Int,
    val removedDuplicates: Int,
    val removedInvalidDates: Int,
    val removedFailed: Int = 0
)

class FinanceViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.getInstance(application)
    private val dao = db.dao()
    private val repository = FinanceRepository(db, dao)

    private val appPrefs = application.getSharedPreferences("ledgekit_prefs", Context.MODE_PRIVATE)
    private val initialEmail = GoogleDriveAuthManager.getSavedEmail(application) ?: "offline@local"
    private val initialName = GoogleDriveAuthManager.getSavedName(application)?.takeUnless { it.equals("Local User", ignoreCase = true) } ?: ""
    private val initialLastSync = GoogleDriveAuthManager.getLastSyncTime(application)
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
    private var cachedAccessToken: String? = null
    private val recurringMutex = Mutex()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            processDueRecurringTransactions()
        }
    }

    fun refreshRecurringTransactions() {
        viewModelScope.launch(Dispatchers.IO) {
            processDueRecurringTransactions()
        }
    }

    private suspend fun processDueRecurringTransactions() = recurringMutex.withLock {
        val db = AppDatabase.getInstance(getApplication())
        val now = System.currentTimeMillis()
        val allTxs = dao.getTransactionsOnce()
        val recurringTemplates = allTxs.filter { it.isRecurring && it.recurringDays > 0 }
        if (recurringTemplates.isEmpty()) return@withLock

        val newInstances = mutableListOf<TransactionEntity>()
        val retiredTemplates = mutableListOf<TransactionEntity>()

        for (tpl in recurringTemplates) {
            val anchorDay = tpl.recurringAnchorDay?.takeIf { it in 1..31 }
                ?: Calendar.getInstance().apply { timeInMillis = tpl.dateMillis }.get(Calendar.DAY_OF_MONTH)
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


    private val coreFlow = combine(
        dao.observeWallets(),
        dao.observeCategories(),
        dao.observeTransactions(),
        dao.observeBudgets(),
        dao.observeGoals()
    ) { w, c, t, b, g -> arrayOf(w, c, t, b, g) }

    private val authFlow = combine(userEmailFlow, userNameFlow, lastSyncFlow) { e, n, s -> Triple(e, n, s) }
    private val prefsFlow = combine(selectedWalletId, darkTheme, accentHex, biometricLockFlow, onboardingCompletedFlow) { w, d, a, bio, onb ->
        arrayOf<Any?>(w, d, a, bio, onb)
    }

    val uiState: StateFlow<FinanceUiState> = combine(
        coreFlow,
        dao.observeAssociatedTitles(),
        prefsFlow,
        authFlow
    ) { core, assoc, prefs, auth ->
        @Suppress("UNCHECKED_CAST")
        FinanceUiState(
            wallets = core[0] as List<WalletEntity>,
            categories = core[1] as List<CategoryEntity>,
            transactions = core[2] as List<TransactionEntity>,
            budgets = core[3] as List<BudgetEntity>,
            goals = core[4] as List<GoalEntity>,
            associatedTitles = assoc,
            selectedWalletId = prefs[0] as Long?,
            darkTheme = prefs[1] as Boolean,
            accentHex = prefs[2] as Long,
            userEmail = auth.first,
            userName = auth.second,
            lastDriveSyncMillis = auth.third,
            biometricLockEnabled = prefs[3] as Boolean,
            onboardingCompleted = prefs[4] as Boolean
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        FinanceUiState(
            userEmail = initialEmail,
            userName = initialName,
            lastDriveSyncMillis = initialLastSync,
            biometricLockEnabled = initialBiometricLock,
            onboardingCompleted = initialOnboardingCompleted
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

    fun completeGoogleSignIn(accessToken: String, onDone: (Result<String>) -> Unit) = viewModelScope.launch {
        val result = runCatching {
            val (email, name) = GoogleDriveAuthManager.fetchUserProfile(accessToken)
            cachedAccessToken = accessToken
            GoogleDriveAuthManager.saveSignedInUser(getApplication(), email, name)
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
        val result = runCatching {
            val plainJson = BackupAndCsvManager.exportFullBackupJson(dao, getApplication(), AppDatabase.getInstance(getApplication()))
            val payload = GoogleDriveAuthManager.prepareUploadPayload(getApplication(), plainJson)
            GoogleDriveAuthManager.uploadBackupToDrive(accessToken, payload)
            val now = System.currentTimeMillis()
            GoogleDriveAuthManager.saveLastSyncTime(getApplication(), now)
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
        val result = runCatching {
            val rawPayload = GoogleDriveAuthManager.downloadBackupFromDrive(accessToken)
            val json = GoogleDriveAuthManager.unwrapDownloadedPayload(getApplication(), rawPayload)
            val count = withContext(Dispatchers.Default) {
                BackupAndCsvManager.restoreFullBackupJson(AppDatabase.getInstance(getApplication()), dao, json, getApplication())
            }
            resetOrderVaultPrefsAfterRestore()
            count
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
    ): Pair<Double, Double> = withContext(Dispatchers.IO) {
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
            txIds.chunked(400).forEach { chunk -> dao.bulkUpdateCategoryForTransactions(chunk, newCategoryId) }
        }
    }

    fun bulkUpdateTransactionWallet(txIds: List<Long>, newWalletId: Long) = viewModelScope.launch {
        if (txIds.isEmpty()) return@launch
        withContext(Dispatchers.IO) {
            txIds.chunked(400).forEach { chunk -> dao.bulkUpdateWalletForTransactions(chunk, newWalletId) }
        }
    }

    fun bulkDeleteTransactions(txs: List<TransactionEntity>) = viewModelScope.launch {
        val ids = txs.map { it.id }
        if (ids.isNotEmpty()) dao.deleteTransactionsByIds(ids)
    }
    fun bulkUpdateCategory(txs: List<TransactionEntity>, categoryId: Long) = viewModelScope.launch {
        if (txs.isNotEmpty()) {
            dao.updateTransactions(txs.map { it.copy(categoryId = categoryId) })
        }
    }

    private val orderVaultSyncMutex = Mutex()

    fun importOrderVaultOrders(
        vaultOrders: List<VaultOrder>,
        targetWalletId: Long?,
        targetCategoryId: Long?,
        isAuto: Boolean,
        onDone: (insertedCount: Int, skippedExistingCount: Int, skippedUndatedCount: Int) -> Unit = { _, _, _ -> }
    ) = viewModelScope.launch {
        val (inserted, skippedExisting, skippedUndated) = withContext(Dispatchers.IO) {
            orderVaultSyncMutex.withLock {
                val wallets = dao.getWalletsOnce()
                val categories = dao.getCategoriesOnce()
                val datedOrders = vaultOrders.filter { it.hasValidDate && it.dateMillis > 0L }
                val existingTxs = if (datedOrders.isNotEmpty()) {
                    val padMs = 3L * 24L * 60L * 60L * 1000L
                    val minMs = (datedOrders.minOf { it.dateMillis } - padMs).coerceAtLeast(0L)
                    val maxMs = datedOrders.maxOf { it.dateMillis } + padMs
                    dao.getTransactionsInRangeOnce(minMs, maxMs)
                } else {
                    dao.getTransactionsOnce()
                }
                val walletId = targetWalletId
                    ?: selectedWalletId.value
                    ?: wallets.firstOrNull()?.id
                    ?: 1L

                val existingSourceIds = existingTxs
                    .flatMap { OrderVaultStore.parseSourceOrderIds(it.sourceOrderId) }
                    .toMutableSet()
                val claimedManualIds = mutableSetOf<Long>()
                val ledgerMatcher = OrderVaultStore.LedgerMatcher(existingTxs)

                val toInsert = mutableListOf<TransactionEntity>()
                var existingCount = 0
                var undatedCount = 0

                for (o in vaultOrders) {
                    if (OrderVaultStore.isOrderCancelledOrFailed(o)) continue
                    val cleanAmount = Money.sanitize(o.amount)
                    if (!Money.isValidAmount(cleanAmount)) continue
                    if (!o.hasValidDate && isAuto) {
                        undatedCount++
                        continue
                    }

                    val canonId = OrderVaultStore.canonicalOrderId(o.id)
                    if (canonId.isNotBlank() && canonId in existingSourceIds) {
                        existingCount++
                        continue
                    }
                    if (o.hasValidDate) {
                        val match = ledgerMatcher.findMatchingLedgerTx(o, claimedManualIds)
                        if (match != null) {
                            claimedManualIds.add(match.id)
                            existingCount++
                            continue
                        }
                    }

                    if (canonId.isNotBlank()) existingSourceIds.add(canonId)
                    val effectiveDate = if (o.hasValidDate && o.dateMillis > 0L) o.dateMillis else System.currentTimeMillis()
                    val orderForMeta = o.copy(dateMillis = effectiveDate)
                    val resolvedCatId = targetCategoryId
                        ?: OrderVaultStore.resolveSmartCategoryId(
                            order = orderForMeta,
                            categories = categories,
                            fallbackCategoryId = null
                        )
                    val resolvedCatName = categories.firstOrNull { it.id == resolvedCatId }?.name
                    val catPath = OrderVaultStore.formatCategoryPath(resolvedCatId, categories)

                    toInsert.add(
                        TransactionEntity(
                            walletId = walletId,
                            categoryId = resolvedCatId,
                            type = TxType.EXPENSE,
                            amount = cleanAmount,
                            amountPaise = Money.toPaise(cleanAmount),
                            title = Money.sanitizeText(OrderVaultStore.buildCleanLedgerTitle(orderForMeta, resolvedCatName, catPath)),
                            note = Money.sanitizeText(OrderVaultStore.buildCleanLedgerNote(orderForMeta)),
                            dateMillis = effectiveDate,
                            isPaid = true,
                            sourceOrderId = canonId.ifBlank { null }
                        )
                    )
                }

                if (toInsert.isNotEmpty()) {
                    toInsert.chunked(400).forEach { batch ->
                        dao.insertTransactionsIgnoreConflicts(batch)
                    }
                    OrderVaultStore.markOrdersSynced(
                        getApplication(),
                        toInsert.mapNotNull { it.sourceOrderId }
                    )
                }
                Triple(toInsert.size, existingCount, undatedCount)
            }
        }
        onDone(inserted, skippedExisting, skippedUndated)
    }

    fun purgeFailedOrderVaultTransactions(failedCanonicalIds: Collection<String>) = viewModelScope.launch(Dispatchers.IO) {
        if (failedCanonicalIds.isEmpty()) return@launch
        val variants = failedCanonicalIds
            .flatMap { raw ->
                val c = OrderVaultStore.canonicalOrderId(raw)
                buildList {
                    if (raw.isNotBlank()) add(raw.trim())
                    if (c.isNotBlank()) add(c)
                    if (c.startsWith("SWIGGY_", ignoreCase = true)) {
                        val suffix = c.substring(7)
                        add("INSTAMART_$suffix")
                        add("SWIGGY_IM_$suffix")
                    }
                }
            }
            .distinct()
        if (variants.isNotEmpty()) {
            variants.chunked(400).forEach { chunk ->
                dao.deleteTransactionsBySourceOrderIds(chunk)
            }
        }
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
        val msg = withContext(Dispatchers.IO) {
            orderVaultSyncMutex.withLock {
                val cats = dao.getCategoriesOnce()
                val currentTx = dao.getTransactionByIdOnce(existingTx.id) ?: existingTx
                val linkedTxs = dao.getOrderVaultLinkedTransactionsOnce()
                val catName = cats.firstOrNull { it.id == currentTx.categoryId }?.name

                val mergedNote = OrderVaultStore.buildMergedLedgerNote(currentTx.note, orders)
                val otherLinkedIds = linkedTxs
                    .asSequence()
                    .filter { it.id != currentTx.id }
                    .flatMap { OrderVaultStore.parseSourceOrderIds(it.sourceOrderId).asSequence() }
                    .toSet()

                val safeCanonIds = orders
                    .map { OrderVaultStore.canonicalOrderId(it.id) }
                    .filter { it.isNotBlank() && it !in otherLinkedIds }
                    .distinct()
                val isManualOrigin = currentTx.sourceOrderId.isNullOrBlank() ||
                    OrderVaultStore.isMergedManualTransaction(currentTx.sourceOrderId)
                val safeSourceId = OrderVaultStore.combineSourceOrderIds(
                    existing = currentTx.sourceOrderId,
                    newIds = safeCanonIds,
                    markAsMergedManual = isManualOrigin
                )
                val isConsolidated = OrderVaultStore.parseSourceOrderIds(safeSourceId).size > 1 || orders.size > 1

                val newTitle = if (updateTitle && !isConsolidated) {
                    OrderVaultStore.buildCleanLedgerTitle(orders.first(), catName)
                } else {
                    currentTx.title
                }

                dao.updateTransaction(
                    currentTx.copy(
                        title = Money.sanitizeText(newTitle),
                        note = Money.sanitizeText(mergedNote),
                        sourceOrderId = safeSourceId
                    )
                )
                if (safeCanonIds.isNotEmpty()) {
                    OrderVaultStore.markOrdersSynced(getApplication(), safeCanonIds)
                }
                if (orders.size > 1) {
                    "Merged ${orders.size} orders into '${currentTx.title}'"
                } else if (OrderVaultStore.parseSourceOrderIds(currentTx.sourceOrderId).isNotEmpty()) {
                    "Appended order note into '${currentTx.title}'"
                } else {
                    "Merged note into '${currentTx.title}'"
                }
            }
        }
        onDone(msg)
    }

    fun autoMatchAndUpdateOldRecords(
        orders: List<VaultOrder>,
        onDone: (updatedCount: Int, actionRequiredCount: Int) -> Unit
    ) = viewModelScope.launch {
        val (updated, actionReq) = withContext(Dispatchers.IO) {
            orderVaultSyncMutex.withLock {
                val validDates = orders.filter { it.hasValidDate }.map { it.dateMillis }
                val candidateTxs = if (validDates.isNotEmpty()) {
                    val windowPadMs = 45L * 86_400_000L
                    val rangeTxs = dao.getTransactionsInRangeOnce(
                        (validDates.min() - windowPadMs).coerceAtLeast(0L),
                        validDates.max() + windowPadMs
                    )
                    val linkedTxs = dao.getOrderVaultLinkedTransactionsOnce()
                    (rangeTxs + linkedTxs).distinctBy { it.id }
                } else {
                    dao.getTransactionsOnce()
                }
                val cats = dao.getCategoriesOnce()
                val allVaultOrders = OrderVaultStore.loadOrdersSuspend(getApplication())
                val plan = OrderVaultStore.planAutoMatchReconciliation(
                    unmatchedOrders = orders,
                    allVaultOrders = allVaultOrders,
                    allTransactions = candidateTxs
                )

                var updatedCount = 0
                val syncedCanonIds = mutableListOf<String>()
                for (action in plan.actions) {
                    val target = action.transaction
                    val newCanonIds = action.orders
                        .map { OrderVaultStore.canonicalOrderId(it.id) }
                        .filter { it.isNotBlank() }
                        .distinct()
                    val isManualOrigin = target.sourceOrderId.isNullOrBlank() ||
                        OrderVaultStore.isMergedManualTransaction(target.sourceOrderId)
                    val combinedSourceId = OrderVaultStore.combineSourceOrderIds(
                        existing = target.sourceOrderId,
                        newIds = newCanonIds,
                        markAsMergedManual = isManualOrigin
                    )
                    val mergedNote = OrderVaultStore.buildMergedLedgerNote(target.note, action.orders)
                    val catName = cats.firstOrNull { it.id == target.categoryId }?.name
                    val cleanTitle = when {
                        action.isConsolidated && target.title.isNotBlank() -> target.title
                        target.title.contains("Online Order", ignoreCase = true) -> target.title
                        else -> OrderVaultStore.buildCleanLedgerTitle(action.orders.first(), catName)
                    }

                    dao.updateTransaction(
                        target.copy(
                            title = Money.sanitizeText(cleanTitle),
                            note = Money.sanitizeText(mergedNote),
                            sourceOrderId = combinedSourceId
                        )
                    )
                    syncedCanonIds.addAll(newCanonIds)
                    updatedCount += action.orders.size
                }
                if (syncedCanonIds.isNotEmpty()) {
                    OrderVaultStore.markOrdersSynced(getApplication(), syncedCanonIds)
                }
                updatedCount to plan.unmatchedCount
            }
        }
        onDone(updated, actionReq)
    }

    fun updateTransaction(tx: TransactionEntity) = viewModelScope.launch {
        if (!Money.isValidAmount(tx.amount)) return@launch
        repository.updateTransactionSynced(tx)
    }
    fun markTransactionPaid(tx: TransactionEntity) = viewModelScope.launch { repository.updateTransactionSynced(tx.copy(isPaid = true)) }

    fun addWallet(name: String, initialBalance: Double, colorHex: Long) = viewModelScope.launch {
        val cleanName = Money.sanitizeText(name)
        if (cleanName.isBlank()) return@launch
        repository.insertWalletSynced(
            WalletEntity(name = cleanName, initialBalance = Money.sanitize(initialBalance), colorHex = colorHex)
        )
    }

    fun addCategory(name: String, parentCategoryId: Long? = null, isIncome: Boolean = false, colorHex: Long = 0xFF6366F1) =
        viewModelScope.launch {
            val clean = Money.sanitizeText(name)
            if (clean.isBlank()) return@launch
            dao.insertCategory(
                CategoryEntity(
                    name = clean,
                    parentCategoryId = parentCategoryId,
                    iconKey = if (parentCategoryId != null) "subdirectory_arrow_right" else "category",
                    colorHex = colorHex,
                    isIncome = isIncome
                )
            )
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
        val db = AppDatabase.getInstance(getApplication())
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

    fun addBudget(name: String, limit: Double, categoryId: Long?, colorHex: Long = 0xFF10B981L) = viewModelScope.launch {
        val cleanName = Money.sanitizeText(name)
        if (cleanName.isBlank() || !Money.isValidAmount(limit)) return@launch
        repository.insertBudgetSynced(
            BudgetEntity(name = cleanName, limitAmount = Money.sanitize(limit), categoryId = categoryId, colorHex = colorHex)
        )
    }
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

    fun addAssociatedTitle(title: String, categoryId: Long, isExactMatch: Boolean = false) = viewModelScope.launch {
        val clean = Money.sanitizeText(title)
        if (clean.isNotBlank()) {
            dao.insertAssociatedTitle(AssociatedTitleEntity(title = clean, categoryId = categoryId, isExactMatch = isExactMatch))
        }
    }
    fun deleteAssociatedTitle(id: Long) = viewModelScope.launch { dao.deleteAssociatedTitleById(id) }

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


    fun addGoal(name: String, target: Double, saved: Double, colorHex: Long = 0xFF3B82F6L) = viewModelScope.launch {
        val cleanName = Money.sanitizeText(name)
        if (cleanName.isBlank() || !Money.isValidAmount(target)) return@launch
        repository.insertGoalSynced(
            GoalEntity(name = cleanName, targetAmount = Money.sanitize(target), savedAmount = Money.sanitize(saved.coerceAtLeast(0.0)), colorHex = colorHex)
        )
    }
    fun contributeToGoal(goal: GoalEntity, amount: Double) = viewModelScope.launch {
        if (!Money.isValidAmount(amount)) return@launch
        repository.updateGoalSynced(
            goal.copy(savedAmount = Money.sanitize((goal.savedAmount + amount).coerceAtLeast(0.0)))
        )
    }
    fun deleteGoal(g: GoalEntity) = viewModelScope.launch { dao.deleteGoal(g) }

    fun importCashewSql(uri: Uri, onResult: (Result<CashewImportSummary>) -> Unit) = viewModelScope.launch {
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val summary = CashewSqlImporter.importFromUri(getApplication(), AppDatabase.getInstance(getApplication()), uri)
                resetOrderVaultPrefsAfterRestore()
                summary
            }
        }
        onResult(result)
    }

    fun exportCashewSqlBytes(onReady: (Result<ByteArray>) -> Unit) = viewModelScope.launch {
        val result = withContext(Dispatchers.IO) {
            runCatching { CashewSqlExporter.buildCashewSqliteBytes(getApplication(), dao) }
        }
        onReady(result)
    }

    fun buildExportCsv(onReady: (Result<String>) -> Unit) = viewModelScope.launch {
        val state = uiState.value
        val result = withContext(Dispatchers.Default) {
            runCatching {
                BackupAndCsvManager.exportTransactionsCsv(
                    transactions = state.filteredTransactions,
                    wallets = state.wallets.associateBy { it.id },
                    categories = state.categories.associateBy { it.id }
                )
            }
        }
        onReady(result)
    }

    fun importCsv(csvText: String, onDone: (Result<Int>) -> Unit) = viewModelScope.launch {
        val state = uiState.value
        val targetWalletId = state.selectedWalletId ?: state.wallets.firstOrNull()?.id ?: 1L
        val result = withContext(Dispatchers.Default) {
            runCatching {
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
            runCatching { BackupAndCsvManager.exportFullBackupJson(dao, getApplication(), AppDatabase.getInstance(getApplication())) }
        }
        onReady(result)
    }

    fun restoreDriveJson(jsonStr: String, onDone: (Result<Int>) -> Unit) = viewModelScope.launch {
        val result = withContext(Dispatchers.Default) {
            runCatching {
                if (jsonStr.isBlank()) throw IllegalArgumentException("Backup file is empty or unreadable.")
                val count = BackupAndCsvManager.restoreFullBackupJson(AppDatabase.getInstance(getApplication()), dao, jsonStr, getApplication())
                resetOrderVaultPrefsAfterRestore()
                count
            }
        }
        onDone(result)
    }

    fun repairAlreadySyncedOrderVaultData(onDone: (SyncedRepairSummary) -> Unit) = viewModelScope.launch {
        val summary = withContext(Dispatchers.IO) {
            val app = getApplication<Application>()
            val allTxs = dao.getTransactionsOnce()
            val allCats = dao.getCategoriesOnce()
            val vaultOrders = OrderVaultStore.loadOrdersSuspend(app)

            val (ovTxs, manualTxs) = allTxs.partition { !it.sourceOrderId.isNullOrBlank() }

            val seenOvKeys = mutableSetOf<String>()
            val toDelete = mutableListOf<Long>()
            val toUpdate = mutableListOf<TransactionEntity>()
            val enrichedManualIds = mutableSetOf<Long>()
            var updatedCats = 0
            var fixedDates = 0
            var removedDups = 0
            var removedInvalid = 0
            var removedFailed = 0

            // Track used vault orders and already-matched manual ledger entries
            val remainingVault = vaultOrders.toMutableList()
            val claimedManualIds = mutableSetOf<Long>()

            for (tx in ovTxs) {
                val linkedSourceIds = OrderVaultStore.parseSourceOrderIds(tx.sourceOrderId)
                if (OrderVaultStore.isMergedManualTransaction(tx.sourceOrderId) || linkedSourceIds.size > 1) {
                    // User's manual transaction merged with OrderVault orders: preserve intact.
                    remainingVault.removeAll { OrderVaultStore.canonicalOrderId(it.id) in linkedSourceIds }
                    continue
                }
                if (OrderVaultStore.isStatusCancelledOrFailed(tx.title) || OrderVaultStore.isStatusCancelledOrFailed(tx.note)) {
                    toDelete.add(tx.id)
                    removedFailed++
                    continue
                }
                val (plat, merchant) = OrderVaultStore.extractPlatformAndMerchant(tx)
                val txAmtRounded = round(tx.amount).toLong()
                val matchedIdx = OrderVaultStore.findRepairVaultOrderIndex(tx, plat, merchant, remainingVault)
                val matchedVo = if (matchedIdx >= 0) remainingVault.removeAt(matchedIdx) else null
                if (matchedVo != null && OrderVaultStore.isOrderCancelledOrFailed(matchedVo)) {
                    toDelete.add(tx.id)
                    removedFailed++
                    continue
                }

                var targetDate = tx.dateMillis
                val freeTextDate = OrderVaultStore.parseDateFromFreeText(tx.note)
                    ?: OrderVaultStore.parseDateFromFreeText(matchedVo?.itemsSummary)

                if (freeTextDate != null && DateTimeFormatters.formatIsoDate(freeTextDate) != DateTimeFormatters.formatIsoDate(tx.dateMillis)) {
                    targetDate = freeTextDate
                    fixedDates++
                } else if (matchedVo != null && matchedVo.hasValidDate &&
                    DateTimeFormatters.formatIsoDate(matchedVo.dateMillis) != DateTimeFormatters.formatIsoDate(tx.dateMillis)
                ) {
                    targetDate = matchedVo.dateMillis
                    fixedDates++
                }

                val probeForMatch = (matchedVo ?: VaultOrder(
                    id = "TX_${tx.id}",
                    platform = plat,
                    restaurant = merchant,
                    amount = tx.amount,
                    dateMillis = targetDate,
                    itemsSummary = tx.note,
                    hasValidDate = true
                )).copy(dateMillis = targetDate)

                val existingManual = OrderVaultStore.findMatchingLedgerTx(probeForMatch, manualTxs, allCats, claimedManualIds)
                val ovKey = OrderVaultStore.repairDedupKey(tx, DateTimeFormatters.formatIsoDate(targetDate), txAmtRounded)

                if (existingManual != null) claimedManualIds.add(existingManual.id)
                if (existingManual != null || ovKey in seenOvKeys) {
                    // If older Cashew/manual record exists without items note, enrich its note with items before removing duplicate
                    if (existingManual != null && existingManual.note.isBlank() && existingManual.id !in enrichedManualIds) {
                        val itemsNote = matchedVo?.itemsSummary?.takeIf { it.isNotBlank() }
                        if (itemsNote != null) {
                            val dist = OrderVaultStore.inferDistrict(matchedVo)
                            toUpdate.add(existingManual.copy(note = "${matchedVo.platform} | ${matchedVo.restaurant} | $dist | Items: $itemsNote"))
                            enrichedManualIds.add(existingManual.id)
                        }
                    }
                    toDelete.add(tx.id)
                    removedDups++
                    continue
                }
                seenOvKeys.add(ovKey)

                val probeOrder = matchedVo ?: VaultOrder(
                    id = "TX_${tx.id}",
                    platform = plat,
                    restaurant = merchant,
                    amount = tx.amount,
                    dateMillis = targetDate,
                    itemsSummary = tx.note,
                    hasValidDate = true
                )
                val smartCatId = OrderVaultStore.resolveSmartCategoryId(
                    order = probeOrder.copy(dateMillis = targetDate),
                    categories = allCats,
                    fallbackCategoryId = tx.categoryId
                )

                val resolvedCatName = allCats.firstOrNull { it.id == smartCatId }?.name
                val catPath = OrderVaultStore.formatCategoryPath(smartCatId, allCats)
                val cleanTitle = OrderVaultStore.buildCleanLedgerTitle(probeOrder, resolvedCatName, catPath)
                val sanitizedFallbackNote = tx.note
                    .split("|")
                    .map { it.trim() }
                    .filter { seg ->
                        seg.isNotEmpty() &&
                            !Regex("^\\d{1,2}:\\d{2}(?::\\d{2})?\\s*(?:AM|PM|am|pm)?$").matches(seg) &&
                            !seg.startsWith("Arrived in", ignoreCase = true)
                    }
                    .joinToString(" | ")
                val cleanNote = if (matchedVo != null) {
                    OrderVaultStore.buildCleanLedgerNote(matchedVo)
                } else {
                    sanitizedFallbackNote.ifBlank { tx.note }
                }

                val catChanged = smartCatId != tx.categoryId
                val dateChanged = targetDate != tx.dateMillis
                val titleChanged = cleanTitle != tx.title
                val noteChanged = cleanNote != tx.note
                if (catChanged) {
                    updatedCats++
                    val oldCatPath = OrderVaultStore.formatCategoryPath(tx.categoryId, allCats)
                    AppLogger.vault("Re-categorized tx #${tx.id} '${tx.title}': '$oldCatPath' -> '$catPath'")
                }
                if (catChanged || dateChanged || titleChanged || noteChanged) {
                    toUpdate.add(
                        tx.copy(
                            categoryId = smartCatId,
                            dateMillis = targetDate,
                            title = cleanTitle,
                            note = cleanNote
                        )
                    )
                }
            }

            val db = AppDatabase.getInstance(app)
            db.withTransaction {
                if (toDelete.isNotEmpty()) {
                    toDelete.chunked(400).forEach { chunk -> dao.deleteTransactionsByIds(chunk) }
                }
                if (toUpdate.isNotEmpty()) {
                    dao.updateTransactions(toUpdate)
                }
            }
            OrderVaultStore.clearSyncedIds(app)

            SyncedRepairSummary(
                updatedCategories = updatedCats,
                fixedDates = fixedDates,
                removedDuplicates = removedDups,
                removedInvalidDates = removedInvalid,
                removedFailed = removedFailed
            )
        }
        onDone(summary)
    }

    fun removeAllOrderVaultSyncedTransactions(onDone: (Int) -> Unit) = viewModelScope.launch {
        val removedCount = withContext(Dispatchers.IO) {
            val app = getApplication<Application>()
            val linkedTxs = dao.getOrderVaultLinkedTransactionsOnce()
            val (mergedManualTxs, appCreatedOvTxs) = linkedTxs.partition { tx ->
                OrderVaultStore.isMergedManualTransaction(tx.sourceOrderId) ||
                    OrderVaultStore.parseSourceOrderIds(tx.sourceOrderId).size > 1
            }
            val db = AppDatabase.getInstance(app)
            db.withTransaction {
                if (mergedManualTxs.isNotEmpty()) {
                    // Unlink manual transactions instead of deleting the user's own entries.
                    dao.updateTransactions(mergedManualTxs.map { it.copy(sourceOrderId = null) })
                }
                val ovIds = appCreatedOvTxs.map { it.id }
                if (ovIds.isNotEmpty()) {
                    ovIds.chunked(400).forEach { chunk -> dao.deleteTransactionsByIds(chunk) }
                }
            }
            OrderVaultStore.clearSyncedIds(app)
            appCreatedOvTxs.size
        }
        onDone(removedCount)
    }
}
