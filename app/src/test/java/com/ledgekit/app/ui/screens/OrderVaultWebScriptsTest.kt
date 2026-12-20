package com.ledgekit.app.ui.screens

import com.ledgekit.app.data.VaultOrder
import com.ledgekit.app.data.VaultPlatform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrderVaultWebScriptsTest {

    @Test
    fun trustedVaultOriginRequiresHttpsAndStrictDomainSuffix() {
        assertTrue(isTrustedVaultOrigin("https://www.zomato.com/users/123/ordering"))
        assertTrue(isTrustedVaultOrigin("https://zomato.com/"))
        assertTrue(isTrustedVaultOrigin("https://instamart.in/orders"))
        assertTrue(isTrustedVaultOrigin("https://www.swiggy.com/dapi/order/all"))
        assertTrue(isTrustedVaultOrigin("https://www.bigbasket.com/order-history/"))

        assertFalse(isTrustedVaultOrigin("http://www.zomato.com/"))
        assertFalse(isTrustedVaultOrigin("https://evil-zomato.com/users/123"))
        assertFalse(isTrustedVaultOrigin("https://zomato.com.attacker.net/"))
        assertFalse(isTrustedVaultOrigin("javascript:alert(1)"))
        assertFalse(isTrustedVaultOrigin(""))
    }

    @Test
    fun platformUrlMatchRejectsLookalikeHosts() {
        assertTrue(isPlatformUrlMatch(VaultPlatform.ZOMATO, "https://www.zomato.com/"))
        assertTrue(isPlatformUrlMatch(VaultPlatform.ZOMATO, "https://zomato.com/users/abc/ordering"))
        assertFalse(isPlatformUrlMatch(VaultPlatform.ZOMATO, "https://evil-zomato.com/"))
        assertFalse(isPlatformUrlMatch(VaultPlatform.ZOMATO, "https://zomato.com.evil.org/"))
        assertFalse(isPlatformUrlMatch(VaultPlatform.ZOMATO, "https://www.swiggy.com/"))

        assertTrue(isPlatformUrlMatch(VaultPlatform.INSTAMART, "https://instamart.in/orders"))
        assertTrue(isPlatformUrlMatch(VaultPlatform.INSTAMART, "https://www.swiggy.com/my-account"))
        assertFalse(isPlatformUrlMatch(VaultPlatform.INSTAMART, "https://fake-instamart.in/orders"))

        assertTrue(isPlatformUrlMatch(VaultPlatform.ZEPTO, "https://www.zeptonow.com/account/orders"))
        assertFalse(isPlatformUrlMatch(VaultPlatform.ZEPTO, "https://notzepto.com/orders"))
    }

    @Test
    fun everyPlatformHasNonEmptyDomains() {
        for (platform in VaultPlatform.entries) {
            assertTrue("Expected domains for $platform", platformDomains(platform).isNotEmpty())
        }
    }

    @Test
    fun buildCookieExpirySetHeadersClearsRootAndSubdomainCookies() {
        val headers = buildCookieExpirySetHeaders("_is_logged_in=1; user_id=42; _is_logged_in=1", "zomato.com")
        assertEquals(4, headers.size)
        assertTrue(headers.any { it.startsWith("_is_logged_in=; Max-Age=0;") })
        assertTrue(headers.any { it.startsWith("_is_logged_in=; Domain=.zomato.com; Max-Age=0;") })
        assertTrue(headers.any { it.startsWith("user_id=; Max-Age=0;") })
        assertTrue(headers.any { it.startsWith("user_id=; Domain=.zomato.com; Max-Age=0;") })
        assertTrue(buildCookieExpirySetHeaders("", "zomato.com").isEmpty())
    }

    @Test
    fun extractKnownPlatformOrderIdsHandlesMultiAccountAndStripsPrefix() {
        val orders = listOf(
            VaultOrder("SWIGGY_1001", "Swiggy", "A2B", 240.0, 2000L, "Dosa"),
            VaultOrder("SWIGGY_2002", "Swiggy", "Dominos", 450.0, 3000L, "Pizza"),
            VaultOrder("ZOMATO_9001", "Zomato", "KFC", 350.0, 4000L, "Chicken")
        )
        val swiggyIds = extractKnownPlatformOrderIds(VaultPlatform.SWIGGY, orders)
        assertTrue("1001" in swiggyIds)
        assertTrue("2002" in swiggyIds)
        assertTrue("SWIGGY_1001" in swiggyIds)
        assertFalse("9001" in swiggyIds)
    }

    @Test
    fun buildFetchAllJsEnablesIncrementalModeByDefaultAndDisablesInFullSync() {
        val known = setOf("1001", "SWIGGY_1001")
        val incJs = buildFetchAllJs(VaultPlatform.INSTAMART, knownOrderIds = known, fullSync = false)
        assertTrue(incJs.contains("const incremental = true;"))
        assertTrue(incJs.contains("count=25"))
        assertTrue(incJs.contains("checkPageCaughtUp"))

        val fullJs = buildFetchAllJs(VaultPlatform.INSTAMART, knownOrderIds = known, fullSync = true)
        assertTrue(fullJs.contains("const incremental = false;"))
        assertTrue(fullJs.contains("count=10000"))
    }
}
