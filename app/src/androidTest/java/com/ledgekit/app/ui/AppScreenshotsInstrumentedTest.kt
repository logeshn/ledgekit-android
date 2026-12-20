package com.ledgekit.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ledgekit.app.MainActivity
import com.ledgekit.app.data.AppDatabase
import com.ledgekit.app.data.BillCycle
import com.ledgekit.app.data.BillTag
import com.ledgekit.app.data.BudgetEntity
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.DebtEntryKind
import com.ledgekit.app.data.DebtManagerStore
import com.ledgekit.app.data.FeatureFlagsStore
import com.ledgekit.app.data.FuelFillEntry
import com.ledgekit.app.data.GoalEntity
import com.ledgekit.app.data.MileageStore
import com.ledgekit.app.data.RecurringBill
import com.ledgekit.app.data.RecurringBillsStore
import com.ledgekit.app.data.SplitBillsStore
import com.ledgekit.app.data.SplitExpenseItem
import com.ledgekit.app.data.SplitGroup
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.VaultOrderEntity
import com.ledgekit.app.data.VehicleProfile
import com.ledgekit.app.data.WalletEntity
import com.ledgekit.app.data.WeightEntry
import com.ledgekit.app.data.WeightPersonProfile
import com.ledgekit.app.data.WeightTrackerStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

/**
 * End-to-end visual screenshot suite running against the REAL MainActivity APK
 * on an API 34 emulator using 100% synthetic demo data (zero personal data).
 */
@RunWith(AndroidJUnit4::class)
class AppScreenshotsInstrumentedTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private val tag = "LedgeKitScreenshots"
    private val captured = mutableListOf<String>()
    private val warnings = mutableListOf<String>()

    @Test
    fun captureAllAppScreens() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val outDir = File(context.getExternalFilesDir(null), "screenshots").apply {
            if (exists()) deleteRecursively()
            mkdirs()
        }

        // Start from a clean, deterministic state with synthetic data.
        seedSyntheticData(context, darkTheme = true)

        // 1. Capture Sign-In & Onboarding first (with userEmail cleared).
        context.getSharedPreferences("ledgekit_prefs", Context.MODE_PRIVATE).edit()
            .remove("user_email")
            .putBoolean("onboarding_completed", false)
            .commit()

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitForTextOrTimeout("Continue offline on this device", timeoutMs = 20_000)
            sleepAndIdle(900)
            takeShot(outDir, "01_signin.png")

            // Enter offline local mode -> Onboarding
            runCatching {
                composeRule.onNodeWithText("Continue offline on this device").performClick()
                waitForTextOrTimeout("Skip", timeoutMs = 10_000)
                sleepAndIdle(900)
                takeShot(outDir, "02_onboarding.png")
                composeRule.onNodeWithText("Skip").performClick()
                sleepAndIdle(1_500)
            }.onFailure { err ->
                warnings.add("02_onboarding flow: ${err.message}")
            }

            // Ensure Home loaded
            waitForTextOrTimeout("Home", timeoutMs = 15_000)
            sleepAndIdle(1_800)
            takeShot(outDir, "03_home_dark.png")

            // 4. Activity / Calendar tab
            clickAndCapture(outDir, "04_activity_calendar.png") {
                composeRule.onNodeWithText("Activity", useUnmergedTree = true).performClick()
            }

            // 5. Budgets & Goals tab
            clickAndCapture(outDir, "05_budgets_goals.png") {
                composeRule.onNodeWithText("Budgets", useUnmergedTree = true).performClick()
            }

            // 6. Analytics / Insights tab
            clickAndCapture(outDir, "06_analytics_insights.png") {
                composeRule.onNodeWithText("Insights", useUnmergedTree = true).performClick()
            }

            // Return to Home to open modals & overlays via real UI buttons
            runCatching {
                composeRule.onNodeWithText("Home", useUnmergedTree = true).performClick()
                sleepAndIdle(1_000)
            }

            // 7. Add Transaction sheet
            captureModalFromHome(outDir, "07_add_transaction.png") {
                composeRule.onNodeWithContentDescription("Add Transaction").performClick()
            }

            // 8. Ask LedgeKit sheet
            captureModalFromHome(outDir, "08_ask_ledgekit.png") {
                composeRule.onNodeWithContentDescription("Ask LedgeKit").performClick()
            }

            // 9. More & Settings
            clickAndCapture(outDir, "09_settings_more.png") {
                composeRule.onNodeWithContentDescription("More & Settings").performClick()
            }

            // 10. Statement Importer (opened from Settings)
            captureOverlay(outDir, "10_statement_import.png") {
                composeRule.onNodeWithText("Import Statement", useUnmergedTree = true).performScrollTo().performClick()
            }

            // Return to Home for quick-tool overlays
            goBackToHome()

            // 11. Debt Manager
            captureOverlay(outDir, "11_debt_manager.png") {
                composeRule.onNodeWithText("Debt Manager", useUnmergedTree = true).performScrollTo().performClick()
            }

            // 12. Debt Manager -> Add record sheet (exercises 4+ wallet chips visually!)
            runCatching {
                composeRule.onNodeWithText("Debt Manager", useUnmergedTree = true).performScrollTo().performClick()
                sleepAndIdle(1_000)
                composeRule.onNodeWithText("Add record", useUnmergedTree = true).performClick()
                sleepAndIdle(1_000)
                takeShot(outDir, "12_debt_add_sheet.png")
                instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
                sleepAndIdle(600)
                instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
                sleepAndIdle(600)
            }.onFailure { err ->
                warnings.add("12_debt_add_sheet: ${err.message}")
                goBackToHome()
            }

            // 13. Recurring Bills
            captureOverlay(outDir, "13_recurring_bills.png") {
                composeRule.onNodeWithText("Recurring", useUnmergedTree = true).performScrollTo().performClick()
            }

            // 14. Split Bills
            captureOverlay(outDir, "14_split_bills.png") {
                composeRule.onNodeWithText("Split", useUnmergedTree = true).performScrollTo().performClick()
            }

            // 15. Mileage Calculator
            captureOverlay(outDir, "15_mileage.png") {
                composeRule.onNodeWithText("Mileage", useUnmergedTree = true).performScrollTo().performClick()
            }

            // 16. Weight Tracker
            captureOverlay(outDir, "16_weight_tracker.png") {
                composeRule.onNodeWithText("Weight", useUnmergedTree = true).performScrollTo().performClick()
            }

            // 17. Net Worth & Business Hub
            captureOverlay(outDir, "17_business_net_worth.png") {
                composeRule.onNodeWithText("Net Worth", useUnmergedTree = true).performScrollTo().performClick()
            }

            // 18. OrderVault
            captureOverlay(outDir, "18_ordervault.png") {
                composeRule.onNodeWithText("OrderVault", useUnmergedTree = true).performScrollTo().performClick()
            }

            scenario.close()
        }

        // 19. Capture Light-Theme Home for visual contrast verification
        context.getSharedPreferences("ledgekit_prefs", Context.MODE_PRIVATE).edit()
            .putBoolean("dark_theme", false)
            .putString("user_email", "offline@local")
            .putBoolean("onboarding_completed", true)
            .commit()

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitForTextOrTimeout("Home", timeoutMs = 15_000)
            sleepAndIdle(1_800)
            takeShot(outDir, "19_home_light.png")
            scenario.close()
        }

        // Write summary manifest alongside PNGs
        val summary = buildString {
            appendLine("Captured screenshots (${captured.size}):")
            captured.forEach { appendLine("  - $it") }
            if (warnings.isNotEmpty()) {
                appendLine("\nWarnings (${warnings.size}):")
                warnings.forEach { appendLine("  - $it") }
            }
        }
        File(outDir, "summary.txt").writeText(summary)
        Log.i(tag, summary)

        assertTrue("Expected at least 10 screenshots, got ${captured.size}: $captured", captured.size >= 10)
    }

    private fun seedSyntheticData(context: Context, darkTheme: Boolean) {
        val now = System.currentTimeMillis()
        val day = 86_400_000L

        context.getSharedPreferences("ledgekit_prefs", Context.MODE_PRIVATE).edit()
            .putBoolean("dark_theme", darkTheme)
            .putBoolean("biometric_lock_enabled", false)
            .putBoolean("flag_secure_enabled", false)
            .putString("user_name", "Demo User")
            .commit()

        FeatureFlagsStore.setMileageModuleEnabled(context, true)
        FeatureFlagsStore.setWeightTrackerEnabled(context, true)
        FeatureFlagsStore.setDebtInExpenseTrackerEnabled(context, true)

        runBlocking {
            val db = AppDatabase.getInstance(context)
            val dao = db.dao()

            // Clear any prior rows cleanly if reusing emulator state
            db.clearAllTables()

            val wPersonal = dao.insertWallet(
                WalletEntity(name = "Personal", currencySymbol = "₹", initialBalance = 42_500.0, colorHex = 0xFF6366F1)
            )
            val wBusiness = dao.insertWallet(
                WalletEntity(name = "Business", currencySymbol = "₹", initialBalance = 128_000.0, colorHex = 0xFF10B981)
            )
            val wSavings = dao.insertWallet(
                WalletEntity(name = "Savings", currencySymbol = "₹", initialBalance = 215_000.0, colorHex = 0xFF0EA5E9)
            )
            val wCard = dao.insertWallet(
                WalletEntity(name = "Credit Card", currencySymbol = "₹", initialBalance = 0.0, colorHex = 0xFFF59E0B)
            )

            val cFood = dao.insertCategory(CategoryEntity(name = "Food & Dining", colorHex = 0xFFEF4444, iconKey = "restaurant"))
            val cGroceries = dao.insertCategory(CategoryEntity(name = "Groceries", colorHex = 0xFF10B981, iconKey = "shopping_cart"))
            val cTransport = dao.insertCategory(CategoryEntity(name = "Transport", colorHex = 0xFF3B82F6, iconKey = "directions_car"))
            val cRent = dao.insertCategory(CategoryEntity(name = "Rent & Bills", colorHex = 0xFF8B5CF6, iconKey = "home"))
            val cShopping = dao.insertCategory(CategoryEntity(name = "Shopping", colorHex = 0xFFEC4899, iconKey = "shopping_bag"))
            val cSalary = dao.insertCategory(CategoryEntity(name = "Salary", colorHex = 0xFF14B8A6, iconKey = "payments", isIncome = true))

            dao.insertTransactions(
                listOf(
                    TransactionEntity(walletId = wPersonal, categoryId = cSalary, title = "Monthly Salary", note = "Demo credit", amount = 85_000.0, type = TxType.INCOME, dateMillis = now - 10 * day),
                    TransactionEntity(walletId = wPersonal, categoryId = cRent, title = "Apartment Rent", note = "Demo rent", amount = 18_500.0, type = TxType.EXPENSE, dateMillis = now - 9 * day),
                    TransactionEntity(walletId = wPersonal, categoryId = cGroceries, title = "Fresh Mart Groceries", note = "Weekly basket", amount = 2_450.50, type = TxType.EXPENSE, dateMillis = now - 6 * day),
                    TransactionEntity(walletId = wCard, categoryId = cFood, title = "Spice Garden Dinner", note = "Family dinner", amount = 1_280.0, type = TxType.EXPENSE, dateMillis = now - 4 * day),
                    TransactionEntity(walletId = wPersonal, categoryId = cTransport, title = "Highway Fuel Fill", note = "Full tank", amount = 1_120.0, type = TxType.EXPENSE, dateMillis = now - 3 * day),
                    TransactionEntity(walletId = wPersonal, categoryId = cFood, title = "Filter Coffee & Snacks", note = "Morning cafe", amount = 185.0, type = TxType.EXPENSE, dateMillis = now - 1 * day),
                    TransactionEntity(walletId = wCard, categoryId = cShopping, title = "Running Shoes", note = "Store purchase", amount = 3_499.0, type = TxType.EXPENSE, dateMillis = now - 2 * day),
                    TransactionEntity(walletId = wBusiness, categoryId = cSalary, title = "Client Invoice #104", note = "Consulting", amount = 32_000.0, type = TxType.INCOME, dateMillis = now - 5 * day),
                    TransactionEntity(walletId = wBusiness, categoryId = cShopping, title = "Cloud Hosting", note = "Monthly server", amount = 2_100.0, type = TxType.EXPENSE, dateMillis = now - 2 * day),
                    TransactionEntity(walletId = wPersonal, toWalletId = wSavings, categoryId = cRent, title = "SIP Transfer", note = "Monthly savings", amount = 10_000.0, type = TxType.TRANSFER, dateMillis = now - 8 * day)
                )
            )

            dao.insertBudget(BudgetEntity(name = "Food & Dining", limitAmount = 6_000.0, categoryId = cFood, colorHex = 0xFFEF4444, periodDays = 30))
            dao.insertBudget(BudgetEntity(name = "Groceries", limitAmount = 8_000.0, categoryId = cGroceries, colorHex = 0xFF10B981, periodDays = 30))
            dao.insertBudget(BudgetEntity(name = "Monthly Overall", limitAmount = 45_000.0, categoryId = null, colorHex = 0xFF6366F1, periodDays = 30))

            dao.insertGoal(GoalEntity(name = "Emergency Fund", targetAmount = 300_000.0, savedAmount = 195_000.0, colorHex = 0xFF10B981))
            dao.insertGoal(GoalEntity(name = "Goa Trip", targetAmount = 40_000.0, savedAmount = 18_500.0, colorHex = 0xFF3B82F6))

            dao.upsertVaultOrders(
                listOf(
                    VaultOrderEntity(
                        canonicalId = "swiggy_demo_101",
                        rawId = "SWG-101",
                        platform = "Swiggy",
                        restaurant = "Demo Biryani House",
                        amountPaise = 42_500L,
                        dateMillis = now - 2 * day,
                        itemsSummary = "1x Veg Biryani, 1x Raita",
                        status = "Delivered",
                        district = "Chennai"
                    ),
                    VaultOrderEntity(
                        canonicalId = "zepto_demo_202",
                        rawId = "ZPT-202",
                        platform = "Zepto",
                        restaurant = "Zepto Quick Mart",
                        amountPaise = 68_900L,
                        dateMillis = now - 4 * day,
                        itemsSummary = "Milk, Bread, Eggs, Coffee",
                        status = "Delivered",
                        district = "Chennai"
                    )
                )
            )

            RecurringBillsStore.saveBillsSuspend(
                context,
                listOf(
                    RecurringBill(name = "Home Broadband", amount = 999.0, cycle = BillCycle.MONTHLY, tag = BillTag.BROADBAND, nextDueMillis = now + 3 * day, walletId = wPersonal, categoryId = cRent),
                    RecurringBill(name = "Streaming Bundle", amount = 499.0, cycle = BillCycle.MONTHLY, tag = BillTag.OTT, nextDueMillis = now + 12 * day, walletId = wCard, categoryId = cRent),
                    RecurringBill(name = "Home Electricity", amount = 2_400.0, cycle = BillCycle.MONTHLY, tag = BillTag.ELECTRICITY, nextDueMillis = now + 1 * day, walletId = wPersonal, categoryId = cRent)
                )
            )

            SplitBillsStore.upsertGroupSuspend(
                context,
                SplitGroup(
                    name = "Weekend Road Trip",
                    members = listOf("You", "Arun", "Priya"),
                    expenses = listOf(
                        SplitExpenseItem(title = "Fuel & Toll", amount = 3_600.0, paidBy = "You", splitAmong = listOf("You", "Arun", "Priya"), dateMillis = now - 5 * day),
                        SplitExpenseItem(title = "Homestay", amount = 6_000.0, paidBy = "Arun", splitAmong = listOf("You", "Arun", "Priya"), dateMillis = now - 4 * day)
                    )
                )
            )

            MileageStore.addVehicleProfileSuspend(context, VehicleProfile(name = "City Commuter", tankCapacityLiters = 12.0, reserveCapacityLiters = 2.0))
            MileageStore.addEntrySuspend(context, FuelFillEntry(vehicleName = "City Commuter", dateMillis = now - 14 * day, odometerKm = 12_400.0, liters = 8.0, amountPaid = 840.0, pricePerLiter = 105.0, isFullTank = true))
            MileageStore.addEntrySuspend(context, FuelFillEntry(vehicleName = "City Commuter", dateMillis = now - 3 * day, odometerKm = 12_760.0, liters = 7.5, amountPaid = 787.5, pricePerLiter = 105.0, isFullTank = true))

            WeightTrackerStore.addPersonProfileSuspend(context, WeightPersonProfile(name = "Demo User", heightCm = 175.0, goalWeightKg = 70.0, age = 29))
            WeightTrackerStore.upsertEntrySuspend(context, WeightEntry(personName = "Demo User", dateMillis = now - 14 * day, weightKg = 74.2))
            WeightTrackerStore.upsertEntrySuspend(context, WeightEntry(personName = "Demo User", dateMillis = now - 7 * day, weightKg = 73.6))
            WeightTrackerStore.upsertEntrySuspend(context, WeightEntry(personName = "Demo User", dateMillis = now - 1 * day, weightKg = 73.1))

            // Seed Debt Manager (synthetic people)
            DebtManagerStore.savePeople(context, emptyList())
            val p1 = DebtManagerStore.addRecord(
                context = context,
                personName = "Karthik R",
                phone = "9800000001",
                fromContacts = false,
                kind = DebtEntryKind.GAVE,
                amountPaise = 500_000L,
                note = "Camera lens advance",
                dateMillis = now - 15 * day,
                dueDateMillis = now + 10 * day
            )
            DebtManagerStore.recordSettlement(context, p1.first().id, 200_000L, "UPI partial", now - 5 * day)
            DebtManagerStore.addRecord(
                context = context,
                personName = "Meena S",
                phone = "9800000002",
                fromContacts = false,
                kind = DebtEntryKind.BORROWED,
                amountPaise = 150_000L,
                note = "Concert tickets",
                dateMillis = now - 8 * day
            )
        }
    }

    private fun clickAndCapture(outDir: File, fileName: String, action: () -> Unit) {
        runCatching {
            action()
            sleepAndIdle(1_200)
            takeShot(outDir, fileName)
        }.onFailure { err ->
            warnings.add("$fileName: ${err.message}")
            Log.w(tag, "Failed $fileName: ${err.message}", err)
        }
    }

    private fun captureModalFromHome(outDir: File, fileName: String, action: () -> Unit) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        runCatching {
            action()
            sleepAndIdle(1_200)
            takeShot(outDir, fileName)
            instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
            sleepAndIdle(700)
        }.onFailure { err ->
            warnings.add("$fileName: ${err.message}")
            Log.w(tag, "Failed $fileName: ${err.message}", err)
        }
    }

    private fun captureOverlay(outDir: File, fileName: String, action: () -> Unit) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        runCatching {
            action()
            sleepAndIdle(1_300)
            takeShot(outDir, fileName)
            instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
            sleepAndIdle(700)
        }.onFailure { err ->
            warnings.add("$fileName: ${err.message}")
            Log.w(tag, "Failed $fileName: ${err.message}", err)
            goBackToHome()
        }
    }

    private fun goBackToHome() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        repeat(3) {
            if (hasNodeWithText("Debt Manager") || hasNodeWithText("OrderVault")) return
            runCatching { composeRule.onNodeWithText("Home", useUnmergedTree = true).performClick() }
                .onFailure { instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK) }
            sleepAndIdle(600)
        }
    }

    private fun hasNodeWithText(text: String): Boolean =
        runCatching { composeRule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            .getOrDefault(false)

    private fun waitForTextOrTimeout(text: String, timeoutMs: Long) {
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < timeoutMs) {
            if (hasNodeWithText(text)) return
            Thread.sleep(300)
        }
    }

    private fun sleepAndIdle(ms: Long) {
        Thread.sleep(ms)
        runCatching { composeRule.waitForIdle() }
    }

    private fun takeShot(outDir: File, fileName: String) {
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        if (bitmap == null) {
            warnings.add("$fileName: takeScreenshot returned null")
            return
        }
        val dest = File(outDir, fileName)
        FileOutputStream(dest).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        bitmap.recycle()
        captured.add(fileName)
        Log.i(tag, "Saved screenshot: ${dest.absolutePath} (${dest.length()} bytes)")
    }
}
