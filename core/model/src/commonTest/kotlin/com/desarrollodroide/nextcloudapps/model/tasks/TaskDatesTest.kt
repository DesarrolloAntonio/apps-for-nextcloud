package com.desarrollodroide.nextcloudapps.model.tasks

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TaskDatesTest {

    @Test
    fun `one that goes past the other takes it along`() {
        val dates = TaskDates(TaskDate(10), TaskDate(12))

        assertEquals(TaskDates(TaskDate(15), TaskDate(15)), dates.withStart(TaskDate(15)))
        assertEquals(TaskDates(TaskDate(5), TaskDate(5)), dates.withDue(TaskDate(5)))
        assertEquals(TaskDates(TaskDate(11), TaskDate(12)), dates.withStart(TaskDate(11)))
    }

    @Test
    fun `both are for the whole day or both have a time`() {
        val dates = TaskDates(TaskDate(10), TaskDate(12))

        assertEquals(TaskDates(TaskDate(10, 540), TaskDate(12, 540)), dates.withDue(TaskDate(12, 540)))
        assertEquals(TaskDates(TaskDate(10, 60), TaskDate(12, 60)), dates.withTime(60))
        assertEquals(dates, dates.withTime(60).withTime(null))
        assertTrue(dates.isAllDay && !dates.withTime(0).isAllDay)
    }

    @Test
    fun `without one of them there is nothing to drag`() {
        assertEquals(TaskDates(null, TaskDate(5)), TaskDates().withDue(TaskDate(5)))
        assertEquals(TaskDates(TaskDate(1), null), TaskDates(TaskDate(1), TaskDate(5, 60)).withDue(null))
        assertEquals(TaskDates(TaskDate(1), null), TaskDates(TaskDate(1), null).mended())
    }

    @Test
    fun `what was not touched stays as it is now`() {
        val from = TaskDates(TaskDate(10), TaskDate(12))
        val now = TaskDates(TaskDate(17), TaskDate(19))

        assertEquals(now, now.changed(from, from))
        assertEquals(TaskDates(TaskDate(11), TaskDate(19)), now.changed(from.withStart(TaskDate(11)), from))
        assertEquals(TaskDates(TaskDate(17), TaskDate(20)), now.changed(from.withDue(TaskDate(20)), from))
        // The one that was chosen drags the other, as while choosing it.
        assertEquals(TaskDates(TaskDate(13), TaskDate(13)), now.changed(from.withDue(TaskDate(13)), from))
        assertEquals(from.withTime(60), now.changed(from.withTime(60), from))
        assertEquals(TaskDates(null, TaskDate(19)), now.changed(from.withStart(null), from))
    }

    @Test
    fun `with nothing new they are the chosen ones`() {
        val from = TaskDates(TaskDate(10), TaskDate(12))
        val chosen = TaskDates(TaskDate(1), TaskDate(30))

        assertEquals(chosen, from.changed(chosen, from))
    }
}
