package com.desarrollodroide.nextcloudapps.common.utils

import kotlin.test.Test
import kotlin.test.assertTrue

class DateUtilsTest {

    @Test
    fun `the month is abbreviated in mixed case`() {
        // 2024-01-15T12:00:00Z: mid-month, so the month and year are the same in every time zone.
        val formatted = DateUtils.formatFullTimestamp(1_705_320_000)

        assertTrue(" Jan 2024 at " in formatted, "was: $formatted")
    }
}
