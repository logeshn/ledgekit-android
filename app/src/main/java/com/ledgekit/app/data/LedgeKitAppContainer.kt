package com.ledgekit.app.data

import android.content.Context
import com.ledgekit.app.viewmodel.FinanceOrderVaultCoordinator

/**
 * Lightweight constructor-injection container for LedgeKit's core singletons.
 * Decouples ViewModels and workers from direct [AppDatabase.getInstance] lookups
 * without requiring annotation-processing overhead.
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

    companion object {
        @Volatile
        private var INSTANCE: LedgeKitAppContainer? = null

        fun getInstance(context: Context): LedgeKitAppContainer =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: LedgeKitAppContainer(context.applicationContext).also { INSTANCE = it }
            }
    }
}
