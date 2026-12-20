package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrderVaultAccountProfilesTest {

    @Test
    fun serializeAndDeserializeProfilesRoundTripsMultipleAccounts() {
        val input = listOf(
            VaultAccountProfile(
                id = "p1",
                platformName = VaultPlatform.SWIGGY.name,
                label = "Personal",
                cookiesByOrigin = mapOf(
                    "https://www.swiggy.com" to "_is_logged_in=1; user_id=101; token=abc==;"
                ),
                savedAtMillis = 1_700_000_000_000L,
                ordersUrl = "https://www.zomato.com/users/sample-123/ordering"
            ),
            VaultAccountProfile(
                id = "p2",
                platformName = VaultPlatform.ZOMATO.name,
                label = "Family",
                cookiesByOrigin = mapOf(
                    "https://www.zomato.com" to "zat=xyz123; fbcity=1"
                ),
                savedAtMillis = 1_700_000_050_000L
            )
        )

        val json = OrderVaultAccountProfileStore.serializeProfiles(input)
        val parsed = OrderVaultAccountProfileStore.deserializeProfiles(json)

        assertEquals(2, parsed.size)
        assertEquals("Personal", parsed[0].label)
        assertEquals(VaultPlatform.SWIGGY.name, parsed[0].platformName)
        assertEquals(
            "_is_logged_in=1; user_id=101; token=abc==;",
            parsed[0].cookiesByOrigin["https://www.swiggy.com"]
        )
        assertEquals("Family", parsed[1].label)
        assertEquals("zat=xyz123; fbcity=1", parsed[1].cookiesByOrigin["https://www.zomato.com"])
    }

    @Test
    fun buildCookieRestoreHeadersPreservesEqualsInValuesAndSetsRootDomain() {
        val headers = OrderVaultAccountProfileStore.buildCookieRestoreHeaders(
            cookieHeader = "_is_logged_in=1; auth_tok=YWJj==; empty_key=",
            domain = "swiggy.com"
        )
        assertTrue(headers.any { it == "_is_logged_in=1; Domain=.swiggy.com; Path=/; Secure" })
        assertTrue(headers.any { it == "_is_logged_in=1; Path=/; Secure" })
        assertTrue(headers.any { it == "auth_tok=YWJj==; Domain=.swiggy.com; Path=/; Secure" })
        assertTrue(OrderVaultAccountProfileStore.buildCookieRestoreHeaders("", "swiggy.com").isEmpty())
    }

    @Test
    fun hasLikelyLoggedInSessionCookie_distinguishesAuthCookiesFromAnonymousTrackers() {
        assertFalse(
            OrderVaultAccountProfileStore.hasLikelyLoggedInSessionCookie(
                VaultPlatform.ZOMATO,
                mapOf("https://www.zomato.com" to "_ga=GA1.2.123; _fbp=fb.1.456; csrf=abc")
            )
        )
        assertTrue(
            OrderVaultAccountProfileStore.hasLikelyLoggedInSessionCookie(
                VaultPlatform.ZOMATO,
                mapOf("https://www.zomato.com" to "_ga=GA1.2.123; zat=real_auth_token_123")
            )
        )
        assertTrue(
            OrderVaultAccountProfileStore.hasLikelyLoggedInSessionCookie(
                VaultPlatform.SWIGGY,
                mapOf("https://www.swiggy.com" to "_is_logged_in=1; _sid=xyz")
            )
        )
        assertFalse(
            OrderVaultAccountProfileStore.hasLikelyLoggedInSessionCookie(
                VaultPlatform.SWIGGY,
                mapOf("https://www.swiggy.com" to "_is_logged_in=0; _ga=GA1.1")
            )
        )
        assertTrue(
            OrderVaultAccountProfileStore.hasLikelyLoggedInSessionCookie(
                VaultPlatform.PLUXEE,
                mapOf("https://www.pluxee.in" to "pluxee_session=abc123; access_token=tok999")
            )
        )
    }
}
