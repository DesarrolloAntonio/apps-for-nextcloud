package com.desarrollodroide.nextcloudapps.data.tasks

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class RepeatRuleTest {

    /** The days after [first], each one worked out from the one before, as it is done with a task. */
    private fun after(first: String, rule: String, times: Int): List<String> {
        val read = assertNotNull(RepeatRule.parse(rule), rule)
        return generateSequence(LocalDate.parse(first)) { read.nextAfter(it) }.drop(1).take(times)
            .map { it.toString() }.toList()
    }

    private fun check(first: String, rule: String, vararg days: String) =
        assertEquals(days.toList(), after(first, rule, days.size), rule)

    /** The examples of the RFC that defines them, with its dates. */
    @Test
    fun `the examples of the standard`() {
        check("1997-09-02", "FREQ=DAILY;INTERVAL=10;COUNT=5", "1997-09-12", "1997-09-22", "1997-10-02", "1997-10-12")
        check("1997-09-02", "FREQ=WEEKLY;INTERVAL=2;WKST=SU", "1997-09-16", "1997-09-30", "1997-10-14", "1997-10-28")
        check(
            "1997-09-02", "FREQ=WEEKLY;UNTIL=19971007T000000Z;WKST=SU;BYDAY=TU,TH",
            "1997-09-04", "1997-09-09", "1997-09-11"
        )
        check(
            "1997-09-01", "FREQ=WEEKLY;INTERVAL=2;UNTIL=19971224T000000Z;WKST=SU;BYDAY=MO,WE,FR",
            "1997-09-03", "1997-09-05", "1997-09-15", "1997-09-17", "1997-09-19", "1997-09-29"
        )
        check("1997-09-05", "FREQ=MONTHLY;COUNT=10;BYDAY=1FR", "1997-10-03", "1997-11-07", "1997-12-05", "1998-01-02")
        check(
            "1997-09-07", "FREQ=MONTHLY;INTERVAL=2;COUNT=10;BYDAY=1SU,-1SU",
            "1997-09-28", "1997-11-02", "1997-11-30", "1998-01-04", "1998-01-25",
            "1998-03-01", "1998-03-29", "1998-05-03"
        )
        check("1997-09-22", "FREQ=MONTHLY;COUNT=6;BYDAY=-2MO", "1997-10-20", "1997-11-17", "1997-12-22", "1998-01-19")
        check(
            "1997-09-28", "FREQ=MONTHLY;BYMONTHDAY=-3",
            "1997-10-29", "1997-11-28", "1997-12-29", "1998-01-29", "1998-02-26"
        )
        check("1997-09-30", "FREQ=MONTHLY;BYMONTHDAY=1,-1", "1997-10-01", "1997-10-31", "1997-11-01", "1997-11-30")
        check(
            "1997-09-10", "FREQ=MONTHLY;INTERVAL=18;BYMONTHDAY=10,11,12,13,14,15",
            "1997-09-11", "1997-09-12", "1997-09-13", "1997-09-14", "1997-09-15", "1999-03-10", "1999-03-11"
        )
        check(
            "1997-09-30", "FREQ=MONTHLY;INTERVAL=2;BYDAY=TU",
            "1997-11-04", "1997-11-11", "1997-11-18", "1997-11-25", "1998-01-06"
        )
        check("1997-06-10", "FREQ=YEARLY;COUNT=10;BYMONTH=6,7", "1997-07-10", "1998-06-10", "1998-07-10")
        check(
            "1997-03-10", "FREQ=YEARLY;INTERVAL=2;BYMONTH=1,2,3",
            "1999-01-10", "1999-02-10", "1999-03-10", "2001-01-10"
        )
        check("1997-05-19", "FREQ=YEARLY;BYDAY=20MO", "1998-05-18", "1999-05-17")
        check(
            "1997-03-27", "FREQ=YEARLY;BYMONTH=3;BYDAY=TH",
            "1998-03-05", "1998-03-12", "1998-03-19", "1998-03-26", "1999-03-04"
        )
        check(
            "1997-09-02", "FREQ=MONTHLY;BYDAY=FR;BYMONTHDAY=13",
            "1998-02-13", "1998-03-13", "1998-11-13", "1999-08-13", "2000-10-13"
        )
        check(
            "1997-09-13", "FREQ=MONTHLY;BYDAY=SA;BYMONTHDAY=7,8,9,10,11,12,13",
            "1997-10-11", "1997-11-08", "1997-12-13", "1998-01-10"
        )
        check(
            "1996-11-05", "FREQ=YEARLY;INTERVAL=4;BYMONTH=11;BYDAY=TU;BYMONTHDAY=2,3,4,5,6,7,8",
            "2000-11-07", "2004-11-02"
        )
        check("1997-09-04", "FREQ=MONTHLY;COUNT=3;BYDAY=TU,WE,TH;BYSETPOS=3", "1997-10-07", "1997-11-06")
        check(
            "1997-09-29", "FREQ=MONTHLY;BYDAY=MO,TU,WE,TH,FR;BYSETPOS=-2",
            "1997-10-30", "1997-11-27", "1997-12-30", "1998-01-29"
        )
        check(
            "1997-08-05", "FREQ=WEEKLY;INTERVAL=2;COUNT=4;BYDAY=TU,SU;WKST=MO",
            "1997-08-10", "1997-08-19", "1997-08-24"
        )
        check(
            "1997-08-05", "FREQ=WEEKLY;INTERVAL=2;COUNT=4;BYDAY=TU,SU;WKST=SU",
            "1997-08-17", "1997-08-19", "1997-08-31"
        )
        check(
            "2007-01-15", "FREQ=MONTHLY;BYMONTHDAY=15,30;COUNT=5",
            "2007-01-30", "2007-02-15", "2007-03-15", "2007-03-30"
        )
    }

    @Test
    fun `what the rule does not say is as in the first day`() {
        check("2026-12-24", "FREQ=DAILY", "2026-12-25")
        check("2026-12-24", "FREQ=WEEKLY", "2026-12-31", "2027-01-07")
        check("2026-12-24", "FREQ=MONTHLY;INTERVAL=3", "2027-03-24", "2027-06-24")
        check("2026-12-24", "freq=yearly", "2027-12-24", "2028-12-24")
    }

    @Test
    fun `a day that a month does not have is skipped and not moved`() {
        check("2027-01-31", "FREQ=MONTHLY", "2027-03-31", "2027-05-31", "2027-07-31", "2027-08-31")
        check("2028-02-29", "FREQ=YEARLY", "2032-02-29", "2036-02-29")
        check("2096-02-29", "FREQ=YEARLY", "2104-02-29")
        check("2027-01-31", "FREQ=MONTHLY;BYMONTHDAY=-1", "2027-02-28", "2027-03-31")
    }

    @Test
    fun `a first day that is not one of the rule goes to the next that is`() {
        // The 24th of December of 2026 is a Thursday.
        check("2026-12-24", "FREQ=WEEKLY;BYDAY=SU", "2026-12-27", "2027-01-03")
        check("2026-12-24", "FREQ=MONTHLY;BYDAY=-1FR", "2026-12-25", "2027-01-29")
        check("2026-12-24", "FREQ=YEARLY;BYMONTH=3;BYMONTHDAY=1", "2027-03-01")
    }

    @Test
    fun `by days with some left out`() {
        check("2026-12-24", "FREQ=DAILY;BYDAY=MO,TU,WE,TH,FR", "2026-12-25", "2026-12-28")
        check("2026-12-31", "FREQ=DAILY;BYMONTH=12", "2027-12-01")
    }

    @Test
    fun `one that cannot come has no next`() {
        assertNull(RepeatRule.parse("FREQ=YEARLY;BYMONTH=2;BYMONTHDAY=30")!!.nextAfter(LocalDate(2026, 1, 1)))
    }

    @Test
    fun `what is not understood is not guessed`() {
        val odd = listOf(
            "", "RDATE", "FREQ=HOURLY", "INTERVAL=2", "FREQ=DAILY;BYHOUR=9", "FREQ=YEARLY;BYWEEKNO=20",
            "FREQ=YEARLY;BYYEARDAY=1", "FREQ=DAILY;INTERVAL=0", "FREQ=DAILY;INTERVAL=x", "FREQ=WEEKLY;BYDAY=2MO",
            "FREQ=WEEKLY;BYMONTHDAY=3", "FREQ=MONTHLY;BYDAY=XX", "FREQ=MONTHLY;BYMONTHDAY=0",
            "FREQ=MONTHLY;BYMONTHDAY=32", "FREQ=DAILY;COUNT=0", "FREQ=DAILY;UNTIL=soon", "FREQ=DAILY;X-NEW=1",
            "FREQ=MONTHLY;BYDAY=0MO", "FREQ=MONTHLY;RSCALE=CHINESE", "FREQ=DAILY;WKST=XX", "FREQ=YEARLY;BYMONTH=1,x"
        )

        for (rule in odd) assertNull(RepeatRule.parse(rule), rule)
    }

    @Test
    fun `how many are left and until when`() {
        val rule = assertNotNull(RepeatRule.parse("FREQ=DAILY;COUNT=5;UNTIL=20270131T000000Z;"))

        assertEquals(5, rule.count)
        assertEquals("2027-01-31T00:00 UTC", rule.until?.toStored())
    }
}
