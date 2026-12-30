package com.desarrollodroide.nextcloudapps.data.tasks

import com.desarrollodroide.nextcloudapps.model.tasks.TaskDate
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class IcsDateTest {

    private val berlin = TimeZone.of("Europe/Berlin")
    private val christmas = LocalDate(2026, 12, 24).toEpochDays()

    private fun read(line: String) = IcsDate.of(IcsLine(line))

    private fun seenInBerlin(line: String) = read(line)?.inZone(berlin)

    @Test
    fun `a day is the same day everywhere`() {
        val day = read("DUE;VALUE=DATE:20261224")

        assertEquals(TaskDate(christmas), day?.inZone(berlin))
        assertEquals(TaskDate(christmas), day?.inZone(TimeZone.of("Pacific/Kiritimati")))
        // Some apps leave out what kind of value it is.
        assertEquals(TaskDate(christmas), seenInBerlin("DUE:20261224"))
    }

    @Test
    fun `a time is told in the one of the device`() {
        assertEquals(TaskDate(christmas, 18 * 60), seenInBerlin("DUE:20261224T170000Z"))
        assertEquals(TaskDate(christmas, 23 * 60 + 30), seenInBerlin("DUE;TZID=America/New_York:20261224T173000"))
        assertEquals(TaskDate(christmas + 1, 30), seenInBerlin("DUE:20261224T233000Z"))
    }

    @Test
    fun `a time without a zone is that time wherever you are`() {
        assertEquals(TaskDate(christmas, 9 * 60), seenInBerlin("DUE:20261224T090000"))
    }

    @Test
    fun `a zone with something before its name is understood`() {
        assertEquals(
            TaskDate(christmas, 23 * 60 + 30),
            seenInBerlin("DUE;TZID=/freeassociation.sourceforge.net/America/New_York:20261224T173000")
        )
        assertEquals(
            TaskDate(christmas, 21 * 60 + 30),
            seenInBerlin("DUE;TZID=/x/America/Argentina/Buenos_Aires:20261224T173000")
        )
    }

    @Test
    fun `a zone nobody knows is taken for the one of the device`() {
        assertEquals(TaskDate(christmas, 9 * 60), seenInBerlin("DUE;TZID=Office time:20261224T090000"))
    }

    @Test
    fun `what is not a date is no date`() {
        for (broken in listOf("DUE:", "DUE:tomorrow", "DUE:20261399", "DUE:20261224T250000", "DUE:2026-12-24")) {
            assertNull(read(broken), broken)
        }
    }

    @Test
    fun `it is stored and read back`() {
        val zoned = "A;TZID=Europe/Berlin:20261224T170000"
        val lines = listOf("A:20261224", "A:20261224T170000Z", "A:20261224T170005", zoned)
        for (line in lines) {
            val date = read(line)!!
            assertEquals(date, IcsDate.stored(date.toStored()), line)
        }
        assertNull(IcsDate.stored("nothing"))
    }

    @Test
    fun `a whole day ends after its hours`() {
        val nine = TaskDate(christmas, 9 * 60)

        assertEquals(listOf(nine, TaskDate(christmas), TaskDate(christmas + 1, 0)),
            listOf(TaskDate(christmas + 1, 0), TaskDate(christmas), nine).sorted())
        assertEquals(false, TaskDate(christmas).isBefore(TaskDate(christmas, 23 * 60 + 59)))
        assertEquals(true, nine.isBefore(TaskDate(christmas, 9 * 60 + 1)))
    }
}
