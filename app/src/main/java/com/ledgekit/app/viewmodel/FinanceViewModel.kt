package com.ledgekit.app.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ledgekit.app.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

data class FinanceUiState(
    val wallets: List<WalletEntity> = emptyList(),
    val selectedWalletId: Long? = null,
    val categories: List<CategoryEntity> = emptyList(),
    val transactions: List<TransactionEntity> = emptyList(),
    val budgets: List<BudgetEntity> = emptyList(),
    val goals: List<GoalEntity> = emptyList(),
    val associatedTitles: List<AssociatedTitleEntity> = emptyList(),
    val darkTheme: Boolean = true,
    val accentHex: Long = 0xFF6366F1,
    val userEmail: String? = null,
    val userName: String? = null,
    val lastDriveSyncMillis: Long = 0L,
    val biometricLockEnabled: Boolean = false
) {
    val filteredTransactions: List<TransactionEntity>
        get() = if (selectedWalletId == null) transactions
        else transactions.filter { it.walletId == selectedWalletId || it.toWalletId == selectedWalletId }

    fun categoryEmoji(catId: Long): String {
        val map = categories.associateBy { it.id }
        val cat = map[catId] ?: return "🏷️"
        val parent = cat.parentCategoryId?.let { map[it] }
        return CategoryEmojiHelper.emojiFor(cat.name, parent?.name, cat.isIncome)
    }

    fun categoryDisplayName(catId: Long): String {
        val map = categories.associateBy { it.id }
        val cat = map[catId] ?: return "Other"
        val parent = cat.parentCategoryId?.let { map[it] }
        val em = CategoryEmojiHelper.emojiFor(cat.name, parent?.name, cat.isIncome)
        return if (parent != null) "$em ${parent.name} › ${cat.name}" else "$em ${cat.name}"
    }

    fun walletBalance(wallet: WalletEntity): Double {
        var bal = wallet.initialBalance
        for (tx in transactions) {
            if (!tx.isPaid) continue
            when (tx.type) {
                TxType.INCOME -> if (tx.walletId == wallet.id) bal += tx.amount
                TxType.EXPENSE -> if (tx.walletId == wallet.id) bal -= tx.amount
                TxType.TRANSFER -> {
                    if (tx.walletId == wallet.id) bal -= tx.amount
                    if (tx.toWalletId == wallet.id) bal += tx.amount
                }
                TxType.BORROWED -> if (tx.walletId == wallet.id) bal += tx.amount
                TxType.LENT -> if (tx.walletId == wallet.id) bal -= tx.amount
            }
        }
        return bal
    }

    val totalBalance: Double
        get() = if (selectedWalletId == null) {
            wallets.sumOf { walletBalance(it) }
        } else {
            wallets.firstOrNull { it.id == selectedWalletId }?.let { walletBalance(it) } ?: 0.0
        }

    private fun isCurrentMonth(millis: Long): Boolean {
        val now = Calendar.getInstance()
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        return now.get(Calendar.YEAR) == cal.get(Calendar.YEAR) &&
            now.get(Calendar.MONTH) == cal.get(Calendar.MONTH)
    }

    val monthIncome: Double
        get() = filteredTransactions
            .filter { it.isPaid && it.type == TxType.INCOME && isCurrentMonth(it.dateMillis) }
            .sumOf { it.amount }

    val monthExpense: Double
        get() = filteredTransactions
            .filter { it.isPaid && it.type == TxType.EXPENSE && isCurrentMonth(it.dateMillis) }
            .sumOf { it.amount }

    fun budgetSpent(budget: BudgetEntity): Double {
        val childIds = if (budget.categoryId != null) {
            categories.filter { it.parentCategoryId == budget.categoryId }.map { it.id }.toSet() + budget.categoryId
        } else emptySet()

        return filteredTransactions
            .filter {
                it.isPaid &&
                    it.type == TxType.EXPENSE &&
                    isCurrentMonth(it.dateMillis) &&
                    (budget.categoryId == null || it.categoryId in childIds)
            }
            .sumOf { it.amount }
    }
}

class FinanceViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = AppDatabase.getInstance(application).dao()

    private val appPrefs = application.getSharedPreferences("ledgekit_prefs", Context.MODE_PRIVATE)
    private val initialEmail = GoogleDriveAuthManager.getSavedEmail(application)
    private val initialName = GoogleDriveAuthManager.getSavedName(application)
    private val initialLastSync = GoogleDriveAuthManager.getLastSyncTime(application)
    private val initialBiometricLock = appPrefs.getBoolean("biometric_lock_enabled", false)

    private val selectedWalletId = MutableStateFlow<Long?>(null)
    private val darkTheme = MutableStateFlow(true)
    private val accentHex = MutableStateFlow(0xFF6366F1L)
    private val biometricLockFlow = MutableStateFlow(initialBiometricLock)
    private val userEmailFlow = MutableStateFlow(initialEmail)
    private val userNameFlow = MutableStateFlow(initialName)
    private val lastSyncFlow = MutableStateFlow(initialLastSync)
    private var cachedAccessToken: String? = null

    private val coreFlow = combine(
        dao.observeWallets(),
        dao.observeCategories(),
        dao.observeTransactions(),
        dao.observeBudgets(),
        dao.observeGoals()
    ) { w, c, t, b, g -> arrayOf(w, c, t, b, g) }

    private val authFlow = combine(userEmailFlow, userNameFlow, lastSyncFlow) { e, n, s -> Triple(e, n, s) }
    private val prefsFlow = combine(selectedWalletId, darkTheme, accentHex, biometricLockFlow) { w, d, a, bio ->
        arrayOf(w, d, a, bio)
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
            biometricLockEnabled = prefs[3] as Boolean
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        FinanceUiState(
            userEmail = initialEmail,
            userName = initialName,
            lastDriveSyncMillis = initialLastSync,
            biometricLockEnabled = initialBiometricLock
        )
    )

    fun setBiometricLockEnabled(enabled: Boolean) {
        appPrefs.edit().putBoolean("biometric_lock_enabled", enabled).apply()
        biometricLockFlow.value = enabled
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
        cachedAccessToken = null
        GoogleDriveAuthManager.clearSession(getApplication())
        userEmailFlow.value = null
        userNameFlow.value = null
        lastSyncFlow.value = 0L
    }

    fun backupToSignedInDrive(accessToken: String, onDone: (Result<Unit>) -> Unit) = viewModelScope.launch {
        val result = runCatching {
            val json = BackupAndCsvManager.exportFullBackupJson(dao)
            GoogleDriveAuthManager.uploadBackupToDrive(accessToken, json)
            val now = System.currentTimeMillis()
            GoogleDriveAuthManager.saveLastSyncTime(getApplication(), now)
            lastSyncFlow.value = now
        }
        onDone(result)
    }

    fun restoreFromSignedInDrive(accessToken: String, onDone: (Result<Int>) -> Unit) = viewModelScope.launch {
        val result = runCatching {
            val json = GoogleDriveAuthManager.downloadBackupFromDrive(accessToken)
            BackupAndCsvManager.restoreFullBackupJson(dao, json)
        }
        onDone(result)
    }

    fun selectWallet(id: Long?) { selectedWalletId.value = id }
    fun toggleDarkTheme() { darkTheme.value = !darkTheme.value }
    fun setAccentColor(hex: Long) { accentHex.value = hex }

    fun addTransactions(txs: List<TransactionEntity>) = viewModelScope.launch { dao.insertTransactions(txs) }
    fun deleteTransaction(tx: TransactionEntity) = viewModelScope.launch { dao.deleteTransaction(tx) }
    fun updateTransaction(tx: TransactionEntity) = viewModelScope.launch { dao.updateTransaction(tx) }
    fun markTransactionPaid(tx: TransactionEntity) = viewModelScope.launch { dao.updateTransaction(tx.copy(isPaid = true)) }

    fun addWallet(name: String, initialBalance: Double, colorHex: Long) = viewModelScope.launch {
        dao.insertWallet(WalletEntity(name = name, initialBalance = initialBalance, colorHex = colorHex))
    }

    fun addCategory(name: String, parentCategoryId: Long? = null, isIncome: Boolean = false, colorHex: Long = 0xFF6366F1) =
        viewModelScope.launch {
            val clean = name.trim()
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
        val pClean = parentNameInput.trim()
        val sClean = subNameInput.trim()
        if (pClean.isBlank()) return fallbackCategoryId

        val existing = dao.getCategoriesOnce()
        var parentCat = existing.firstOrNull {
            it.parentCategoryId == null && it.name.equals(pClean, ignoreCase = true)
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
        dao.insertTransactions(buildBatch(targetCatId))
    }

    fun updateTransactionSmart(
        tx: TransactionEntity,
        parentCategoryName: String,
        subCategoryName: String
    ) = viewModelScope.launch {
        val targetCatId = resolveTargetCategoryId(parentCategoryName, subCategoryName, tx.categoryId, tx.type == TxType.INCOME)
        dao.updateTransaction(tx.copy(categoryId = targetCatId))
    }

    fun mergeCategories(fromCategoryId: Long, toCategoryId: Long, onDone: () -> Unit = {}) = viewModelScope.launch {
        if (fromCategoryId == toCategoryId) return@launch
        dao.reassignTransactionsCategory(fromCategoryId, toCategoryId)
        dao.reassignSubcategoriesParent(fromCategoryId, toCategoryId)
        dao.reassignBudgetsCategory(fromCategoryId, toCategoryId)
        dao.reassignAssociatedTitlesCategory(fromCategoryId, toCategoryId)
        dao.deleteCategoryById(fromCategoryId)
        onDone()
    }

    fun addBudget(name: String, limit: Double, categoryId: Long?, colorHex: Long = 0xFF10B981L) = viewModelScope.launch {
        dao.insertBudget(BudgetEntity(name = name, limitAmount = limit, categoryId = categoryId, colorHex = colorHex))
    }
    fun deleteBudget(b: BudgetEntity) = viewModelScope.launch { dao.deleteBudget(b) }

    fun addGoal(name: String, target: Double, saved: Double, colorHex: Long = 0xFF3B82F6L) = viewModelScope.launch {
        dao.insertGoal(GoalEntity(name = name, targetAmount = target, savedAmount = saved, colorHex = colorHex))
    }
    fun contributeToGoal(goal: GoalEntity, amount: Double) = viewModelScope.launch {
        dao.updateGoal(goal.copy(savedAmount = (goal.savedAmount + amount).coerceAtLeast(0.0)))
    }
    fun deleteGoal(g: GoalEntity) = viewModelScope.launch { dao.deleteGoal(g) }

    fun importCashewSql(uri: Uri, onResult: (Result<CashewImportSummary>) -> Unit) = viewModelScope.launch {
        val result = withContext(Dispatchers.IO) {
            runCatching {
                CashewSqlImporter.importFromUri(getApplication(), uri, dao)
            }
        }
        onResult(result)
    }

    fun exportCashewSqlBytes(onReady: (ByteArray) -> Unit) = viewModelScope.launch {
        val bytes = withContext(Dispatchers.IO) {
            CashewSqlExporter.buildCashewSqliteBytes(getApplication(), dao)
        }
        onReady(bytes)
    }

    fun buildExportCsv(): String {
        val state = uiState.value
        return BackupAndCsvManager.exportTransactionsCsv(
            transactions = state.filteredTransactions,
            wallets = state.wallets.associateBy { it.id },
            categories = state.categories.associateBy { it.id }
        )
    }

    fun importCsv(csvText: String, onDone: (Int) -> Unit) = viewModelScope.launch {
        val state = uiState.value
        val targetWalletId = state.selectedWalletId ?: state.wallets.firstOrNull()?.id ?: 1L
        val parsed = BackupAndCsvManager.parseCsvToTransactions(csvText, targetWalletId, state.categories)
        if (parsed.isNotEmpty()) dao.insertTransactions(parsed)
        onDone(parsed.size)
    }

    fun exportDriveJson(onReady: (String) -> Unit) = viewModelScope.launch {
        onReady(BackupAndCsvManager.exportFullBackupJson(dao))
    }

    fun restoreDriveJson(jsonStr: String, onDone: (Int) -> Unit) = viewModelScope.launch {
        val count = BackupAndCsvManager.restoreFullBackupJson(dao, jsonStr)
        onDone(count)
    }
}
