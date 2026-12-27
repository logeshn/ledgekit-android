package com.ledgekit.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.ledgekit.app.data.LapRouteTag
import com.ledgekit.app.data.MileageRidingInsights
import com.ledgekit.app.data.MileageRidingReport
import com.ledgekit.app.data.ReserveLabEvent
import com.ledgekit.app.data.ReserveLabEventType
import com.ledgekit.app.data.ReserveLabStore
import com.ledgekit.app.ui.theme.LedgeKitTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class MileageRidingInsightsUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun epochMs(year: Int, monthZeroBased: Int, day: Int, hour: Int = 9): Long =
        Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    private fun sampleReport(): MileageRidingReport {
        val events = listOf(
            ReserveLabEvent(
                id = "r0",
                vehicleName = "My Bike",
                type = ReserveLabEventType.RESERVE_HIT,
                odometerKm = 20000.0,
                timestampMs = epochMs(2026, Calendar.DECEMBER, 17)
            ),
            ReserveLabEvent(
                id = "f1",
                vehicleName = "My Bike",
                type = ReserveLabEventType.FILL_UP,
                odometerKm = 20000.0,
                timestampMs = epochMs(2026, Calendar.DECEMBER, 17, 10),
                amountInr = 101.0,
                pricePerLiter = 101.0,
                liters = 1.0
            ),
            ReserveLabEvent(
                id = "r1",
                vehicleName = "My Bike",
                type = ReserveLabEventType.RESERVE_HIT,
                odometerKm = 20037.0,
                timestampMs = epochMs(2026, Calendar.DECEMBER, 18),
                routeTag = LapRouteTag.CITY
            ),
            ReserveLabEvent(
                id = "f2",
                vehicleName = "My Bike",
                type = ReserveLabEventType.FILL_UP,
                odometerKm = 20037.0,
                timestampMs = epochMs(2026, Calendar.DECEMBER, 18, 10),
                amountInr = 202.0,
                pricePerLiter = 101.0,
                liters = 2.0
            ),
            ReserveLabEvent(
                id = "r2",
                vehicleName = "My Bike",
                type = ReserveLabEventType.RESERVE_HIT,
                odometerKm = 20137.0,
                timestampMs = epochMs(2026, Calendar.DECEMBER, 20),
                routeTag = LapRouteTag.HIGHWAY
            ),
            ReserveLabEvent(
                id = "f3",
                vehicleName = "My Bike",
                type = ReserveLabEventType.FILL_UP,
                odometerKm = 20137.0,
                timestampMs = epochMs(2026, Calendar.DECEMBER, 20, 10),
                amountInr = 101.0,
                pricePerLiter = 101.0,
                liters = 1.0
            ),
            ReserveLabEvent(
                id = "r3",
                vehicleName = "My Bike",
                type = ReserveLabEventType.RESERVE_HIT,
                odometerKm = 20182.0,
                timestampMs = epochMs(2026, Calendar.DECEMBER, 22)
            ),
            ReserveLabEvent(
                id = "f4",
                vehicleName = "My Bike",
                type = ReserveLabEventType.FILL_UP,
                odometerKm = 20182.0,
                timestampMs = epochMs(2026, Calendar.DECEMBER, 22, 10),
                amountInr = 202.0,
                pricePerLiter = 101.0,
                liters = 2.0
            ),
            ReserveLabEvent(
                id = "r4",
                vehicleName = "My Bike",
                type = ReserveLabEventType.RESERVE_HIT,
                odometerKm = 20280.0,
                timestampMs = epochMs(2026, Calendar.DECEMBER, 26)
            )
        )
        return MileageRidingInsights.compute(ReserveLabStore.computeSummary("My Bike", events))
    }

    @Test
    fun ridingStyleDnaCard_rendersScoreHeadlineAndMetrics() {
        val report = sampleReport()
        composeRule.setContent {
            LedgeKitTheme(darkTheme = false) {
                RidingStyleDnaCard(
                    pal = mileagePalette(),
                    report = report,
                    currencySymbol = "₹"
                )
            }
        }

        composeRule.onNodeWithText("Riding Style DNA").assertIsDisplayed()
        composeRule.onNodeWithText(report.dna.headline).assertIsDisplayed()
        composeRule.onNodeWithText("${report.dna.score}").assertIsDisplayed()
        composeRule.onNodeWithText("/100").assertIsDisplayed()
        composeRule.onNodeWithText("Daily pace").assertIsDisplayed()
        composeRule.onNodeWithText("Refill cycle").assertIsDisplayed()
        composeRule.onNodeWithText("Avg cost/km").assertIsDisplayed()
    }

    @Test
    fun dayByDayTable_filtersSortsExpandsAndInvokesLapMath() {
        val report = sampleReport()
        var openedLapEndId: String? = null

        composeRule.setContent {
            LedgeKitTheme(darkTheme = false) {
                DayByDayRidingTableCard(
                    pal = mileagePalette(),
                    report = report,
                    currencySymbol = "₹",
                    onOpenLapMath = { openedLapEndId = it }
                )
            }
        }

        // Initial render shows newest & oldest laps
        composeRule.onNodeWithText("Day-by-Day Mileage & Riding").assertIsDisplayed()
        composeRule.onNodeWithText("26 Dec").assertIsDisplayed()
        composeRule.onNodeWithText("18 Dec").assertIsDisplayed()

        // Filter to Eco -> hides Heavy City row (18 Dec), keeps Smooth Eco (26 Dec)
        composeRule.onAllNodesWithText("Eco").onFirst().performClick()
        composeRule.onNodeWithText("26 Dec").assertIsDisplayed()
        composeRule.onNodeWithText("18 Dec").assertDoesNotExist()

        // Reset to All and cycle sort mode
        composeRule.onNodeWithText("All").performClick()
        composeRule.onNodeWithText("18 Dec").assertIsDisplayed()
        composeRule.onNodeWithText("Sort: Newest").performClick()
        composeRule.onNodeWithText("Sort: Best km/L").assertIsDisplayed()

        // Tap row 26 Dec to expand detail drawer and invoke Inspect lap math
        composeRule.onNodeWithText("26 Dec").performClick()
        composeRule.onNodeWithText("Odometer stretch").assertIsDisplayed()
        composeRule.onNodeWithText("Riding pace").assertIsDisplayed()
        composeRule.onNodeWithText("Fuel rate & cost/km").assertIsDisplayed()
        composeRule.onNodeWithText("Inspect lap math ›").performClick()
        assertEquals("r4", openedLapEndId)
    }

    @Test
    fun patternBreakdownAndCoachingCards_renderComputedInsights() {
        val report = sampleReport()
        composeRule.setContent {
            LedgeKitTheme(darkTheme = false) {
                Column {
                    RidingPatternBreakdownCard(
                        pal = mileagePalette(),
                        report = report,
                        currencySymbol = "₹"
                    )
                    RidingCoachingInsightsCard(
                        pal = mileagePalette(),
                        report = report
                    )
                }
            }
        }

        composeRule.onNodeWithText("Riding Pattern Breakdown").assertIsDisplayed()
        composeRule.onNodeWithText("Weekday vs Weekend").assertIsDisplayed()
        composeRule.onNodeWithText("Small vs Larger Fill").assertIsDisplayed()
        composeRule.onNodeWithText("Best Stretch").assertIsDisplayed()
        composeRule.onNodeWithText("Projected Monthly").assertIsDisplayed()
        composeRule.onNodeWithText("Riding Insights").assertIsDisplayed()
        composeRule.onNodeWithText(report.tips.first().title).assertIsDisplayed()
    }

    @Test
    fun dayByDayTable_emptyHistory_showsGuidanceMessage() {
        val emptyReport = MileageRidingInsights.compute(
            ReserveLabStore.computeSummary("My Bike", emptyList())
        )
        composeRule.setContent {
            LedgeKitTheme(darkTheme = false) {
                DayByDayRidingTableCard(
                    pal = mileagePalette(),
                    report = emptyReport,
                    currencySymbol = "₹"
                )
            }
        }

        composeRule.onNodeWithText("Day-by-Day Mileage & Riding").assertIsDisplayed()
        composeRule.onNodeWithText(
            "Log 2+ reserve hits with fill-ups in between to see your day-by-day petrol, mileage, and riding style table."
        ).assertIsDisplayed()
    }
}
