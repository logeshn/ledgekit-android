package com.ledgekit.app.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

class LedgeKitRouteTest {

    @Test
    fun resolvesRoutesAndDeepLinksDeterministically() {
        assertEquals(LedgeKitRoute.Home, LedgeKitRoute.fromRoute("home"))
        assertEquals(LedgeKitRoute.BusinessHub, LedgeKitRoute.fromRoute("business"))
        assertEquals(LedgeKitRoute.Home, LedgeKitRoute.fromRoute("unknown-route"))

        assertEquals(LedgeKitRoute.OrderVault, LedgeKitRoute.fromDeepLink("ledgekit://ordervault"))
        assertEquals(LedgeKitRoute.BusinessHub, LedgeKitRoute.fromDeepLink("ledgekit://networth"))
        assertEquals(LedgeKitRoute.Mileage, LedgeKitRoute.fromDeepLink("ledgekit://mileage"))
        assertEquals(LedgeKitRoute.Budgets, LedgeKitRoute.fromDeepLink("ledgekit://budgets"))
        assertEquals(LedgeKitRoute.StatementImport, LedgeKitRoute.fromDeepLink("ledgekit://statement"))
        assertEquals(LedgeKitRoute.Home, LedgeKitRoute.fromDeepLink(null))
        assertEquals(LedgeKitRoute.Calendar, LedgeKitRoute.fromTabIndex(1))
        assertEquals(LedgeKitRoute.Settings, LedgeKitRoute.fromTabIndex(4))
        assertEquals(true, LedgeKitRoute.OrderVault.isOverlay)
        assertEquals(false, LedgeKitRoute.Home.isOverlay)
    }
}
