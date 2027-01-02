package com.ledgekit.app.ui.navigation

import java.util.Locale

/**
 * Typed navigation contract for LedgeKit screens and deep links.
 * Centralizes route paths, screen titles, and deep-link parsing cleanly ahead of
 * full Navigation Compose migration.
 */
sealed class LedgeKitRoute(
    val route: String,
    val title: String,
    val tabIndex: Int? = null,
    val isOverlay: Boolean = false
) {
    data object Home : LedgeKitRoute("home", "Home", tabIndex = 0)
    data object Calendar : LedgeKitRoute("calendar", "Calendar", tabIndex = 1)
    data object Budgets : LedgeKitRoute("budgets", "Budgets & Goals", tabIndex = 2)
    data object Analytics : LedgeKitRoute("analytics", "Analytics", tabIndex = 3)
    data object Settings : LedgeKitRoute("settings", "More", tabIndex = 4)
    data object OrderVault : LedgeKitRoute("ordervault", "OrderVault", isOverlay = true)
    data object BusinessHub : LedgeKitRoute("business", "Net Worth & Business", isOverlay = true)
    data object Mileage : LedgeKitRoute("mileage", "Mileage Calculator", isOverlay = true)
    data object Bills : LedgeKitRoute("bills", "Recurring Bills", isOverlay = true)
    data object Splits : LedgeKitRoute("splits", "Split Bills", isOverlay = true)
    data object WeightTracker : LedgeKitRoute("weight", "Weight Tracker", isOverlay = true)
    data object DebtManager : LedgeKitRoute("debt_manager", "Debt Manager", isOverlay = true)
    data object StatementImport : LedgeKitRoute("statement_import", "Statement Importer", isOverlay = true)
    data object Hub2027 : LedgeKitRoute("hub_2027", "2027 Hub", isOverlay = true)
    data object Memories : LedgeKitRoute("memories", "Memories & Holiday Planner", isOverlay = true)

    companion object {
        val ALL_ROUTES: List<LedgeKitRoute> by lazy {
            listOf(
                Home, Analytics, Budgets, Calendar, Settings,
                OrderVault, BusinessHub, Mileage, Bills, Splits, WeightTracker, DebtManager, StatementImport, Hub2027, Memories
            )
        }

        fun fromRoute(raw: String?): LedgeKitRoute {
            val key = raw?.trim()?.lowercase(Locale.US).orEmpty()
            return ALL_ROUTES.firstOrNull { it.route == key } ?: Home
        }

        fun fromTabIndex(index: Int): LedgeKitRoute =
            ALL_ROUTES.firstOrNull { it.tabIndex == index } ?: Home

        fun fromDeepLink(uriString: String?): LedgeKitRoute {
            if (uriString.isNullOrBlank()) return Home
            val lower = uriString.trim().lowercase(Locale.US)
            return when {
                lower.contains("ordervault") -> OrderVault
                lower.contains("business") || lower.contains("networth") -> BusinessHub
                lower.contains("mileage") -> Mileage
                lower.contains("bills") || lower.contains("recurring") -> Bills
                lower.contains("split") -> Splits
                lower.contains("weight") -> WeightTracker
                lower.contains("debt") || lower.contains("loan") -> DebtManager
                lower.contains("statement") -> StatementImport
                lower.contains("hub_2027") || lower.contains("2027") -> Hub2027
                lower.contains("memor") || lower.contains("holiday") -> Memories
                lower.contains("analytics") -> Analytics
                lower.contains("budget") || lower.contains("goal") -> Budgets
                lower.contains("calendar") -> Calendar
                lower.contains("settings") || lower.contains("more") -> Settings
                else -> Home
            }
        }
    }
}
