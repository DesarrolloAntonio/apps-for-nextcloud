package com.desarrollodroide.nextcloudapps.review

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReviewPolicyTest {

    private val day0 = 20_000L

    /** Opens the app on the given days (relative to [day0]) starting from zero. */
    private fun usedOn(vararg days: Int): ReviewState =
        days.fold(ReviewState()) { state, d -> ReviewPolicy.recordUse(state, day0 + d) }

    @Test
    fun given_firstUse_recordUse_startsCountingAtOneDay() {
        val state = usedOn(0)
        assertEquals(day0, state.firstUseEpochDay)
        assertEquals(1, state.usageDays)
    }

    @Test
    fun given_severalOpensSameDay_recordUse_countsOneDay() {
        assertEquals(1, usedOn(0, 0, 0).usageDays)
    }

    @Test
    fun given_clockGoesBackwards_recordUse_doesNotAddDays() {
        val state = usedOn(0, 3)
        assertEquals(state, ReviewPolicy.recordUse(state, day0 + 1))
    }

    @Test
    fun given_enoughDaysAndUse_shouldAsk_isTrue() {
        val state = usedOn(0, 1, 2, 4, 7)
        assertTrue(ReviewPolicy.shouldAsk(state, day0 + 7, "1.0.0"))
    }

    @Test
    fun given_fiveUsageDaysButLessThanAWeek_shouldAsk_isFalse() {
        val state = usedOn(0, 1, 2, 3, 4)
        assertFalse(ReviewPolicy.shouldAsk(state, day0 + 6, "1.0.0"))
    }

    @Test
    fun given_aWeekButFewUsageDays_shouldAsk_isFalse() {
        val state = usedOn(0, 10)
        assertFalse(ReviewPolicy.shouldAsk(state, day0 + 10, "1.0.0"))
    }

    @Test
    fun given_neverUsed_shouldAsk_isFalse() {
        assertFalse(ReviewPolicy.shouldAsk(ReviewState(), day0 + 30, "1.0.0"))
    }

    @Test
    fun given_alreadyAskedThisVersion_shouldAsk_isFalse_butTrueOnTheNextVersion() {
        val state = usedOn(0, 1, 2, 4, 7).copy(lastAskedVersion = "1.0.0")
        assertFalse(ReviewPolicy.shouldAsk(state, day0 + 8, "1.0.0"))
        assertTrue(ReviewPolicy.shouldAsk(state, day0 + 8, "1.1.0"))
    }
}
