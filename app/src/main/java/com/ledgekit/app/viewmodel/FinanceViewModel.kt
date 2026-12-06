package com.ledgekit.app.viewmodel

import android.app.Application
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
    val lastDriveSyncMillis: Long = 0L
) {
    val filteredTransactions: List<TransactionEntity>
        get() = if (selectedWalletId == null) transactions
        else transactions.filter { it.walletId == selectedWalletId || it.toWalletId == selectedWalletId }

    fun categoryDisplayName(catId: Long): String {
        val map = categories.associateBy { it.id }
        val cat = map[catId] ?: return "Other"
        val parent = cat.parentCategoryId?.let { map[it] }
        return if (parent != null) "${parent.name} › ${cat.name}" else cat.name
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

    private val selectedWalletId = MutableStateFlow<Long?>(null)
    private val darkTheme = MutableStateFlow(true)
    private val accentHex = MutableStateFlow(0xFF6366F1L)
    private val userEmailFlow = MutableStateFlow(GoogleDriveAuthManager.getSavedEmail(application))
    private val userNameFlow = MutableStateFlow(GoogleDriveAuthManager.getSavedName(application))
    private val lastSyncFlow = MutableStateFlow(GoogleDriveAuthManager.getLastSyncTime(application))
    private var cachedAccessToken: String? = null

    private val coreFlow = combine(
        dao.observeWallets(),
        dao.observeCategories(),
        dao.observeTransactions(),
        dao.observeBudgets(),
        dao.observeGoals()
    ) { w, c, t, b, g -> arrayOf(w, c, t, b, g) }

    private val authFlow = combine(userEmailFlow, userNameFlow, lastSyncFlow) { e, n, s -> Triple(e, n, s) }
    private val prefsFlow = combine(selectedWalletId, darkTheme, accentHex) { w, d, a -> Triple(w, d, a) }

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
            selectedWalletId = prefs.first,
            darkTheme = prefs.second,
            accentHex = prefs.third,
            userEmail = auth.first,
            userName = auth.second,
            lastDriveSyncMillis = auth.third
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FinanceUiState())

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

    fun addCategory(name: String, parentId: Long?, isIncome: Boolean, colorHex: Long) = viewModelScope.launch {
        dao.insertCategory(CategoryEntity(name = name, parentCategoryId = parentId, isIncome = isIncome, colorHex = colorHex))
    }

    fun mergeCategories(fromId: Long, toId: Long, onDone: () -> Unit) = viewModelScope.launch {
        if (fromId != toId) {
            dao.reassignCategory(fromId, toId)
            dao.deleteCategoryById(fromId)
        }
        onDone()
    }

    fun addBudget(name: String, limit: Double, categoryId: Long?, colorHex: Long) = viewModelScope.launch {
        dao.insertBudget(BudgetEntity(name = name, limitAmount = limit, categoryId = categoryId, colorHex = colorHex))
    }
    fun deleteBudget(b: BudgetEntity) = viewModelScope.launch { dao.deleteBudget(b) }

    fun addGoal(name: String, target: Double, saved: Double, colorHex: Long) = viewModelScope.launch {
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
