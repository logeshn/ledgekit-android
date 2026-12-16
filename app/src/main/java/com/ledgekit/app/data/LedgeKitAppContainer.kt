package com.ledgekit.app.data

import android.app.Application
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.ledgekit.app.viewmodel.FinanceOrderVaultCoordinator
import com.ledgekit.app.viewmodel.FinanceViewModel

/**
 * Lightweight constructor-injection container for LedgeKit's core singletons and ViewModel factories.
 * Decouples UI, ViewModels, and workers from direct [AppDatabase.getInstance] lookups
 * without annotation-processing build overhead.
 */
class LedgeKitAppContainer(appContext: Context) {
    private val context: Context = appContext.applicationContext

    val database: AppDatabase by lazy { AppDatabase.getInstance(context) }
    val dao: AppDao by lazy { database.dao() }
    val secondaryDao: SecondaryDao by lazy { database.secondaryDao() }
    val repository: FinanceRepository by lazy { FinanceRepository(database, dao) }
    val orderVaultCoordinator: FinanceOrderVaultCoordinator by lazy {
        FinanceOrderVaultCoordinator(context, database, dao)
    }

    fun financeViewModelFactory(application: Application): ViewModelProvider.Factory =
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                if (modelClass.isAssignableFrom(FinanceViewModel::class.java)) {
                    return FinanceViewModel(application, this@LedgeKitAppContainer) as T
                }
                throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
            }
        }

    companion object {
        @Volatile
        private var INSTANCE: LedgeKitAppContainer? = null

        fun getInstance(context: Context): LedgeKitAppContainer =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: LedgeKitAppContainer(context.applicationContext).also { INSTANCE = it }
            }
    }
}
