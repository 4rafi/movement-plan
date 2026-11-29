package com.rafi.movementplan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class TodaySnapshotTest {
    @Test
    fun mondayOfTheLocalWeekMatchesThePage() {
        assertEquals("2026-11-23", localWeekStart(calendar(2026, Calendar.NOVEMBER, 29)))
        assertEquals("2026-11-23", localWeekStart(calendar(2026, Calendar.NOVEMBER, 23)))
        assertEquals("2026-11-30", localWeekStart(calendar(2026, Calendar.NOVEMBER, 30)))
        assertEquals("2026-11-23", weekStartFromIso("2026-11-25"))
    }

    @Test
    fun newDayInTheSameWeekClearsDailyRingsAndKeepsWalk() {
        val stored = snapshot(date = "2026-11-28", weekStart = "2026-11-23", walkMin = 60)
        val shown = stored.forToday(today = "2026-11-29", todayWeekStart = "2026-11-23")
        assertFalse(shown.logDone)
        assertFalse(shown.fastDone)
        assertFalse(shown.trainDone)
        assertEquals(60, shown.walkMin)
        assertEquals(90, shown.walkTargetMin)
        assertEquals("2026-11-23", shown.weekStart)
    }

    @Test
    fun newWeekClearsWalkMinutes() {
        val stored = snapshot(date = "2026-11-29", weekStart = "2026-11-23", walkMin = 90)
        val shown = stored.forToday(today = "2026-11-30", todayWeekStart = "2026-11-30")
        assertEquals(0, shown.walkMin)
        assertEquals(90, shown.walkTargetMin)
        assertFalse(shown.logDone)
    }

    @Test
    fun missingWeekStartIsDerivedFromTheStoredDate() {
        val stored = snapshot(date = "2026-11-28", weekStart = "", walkMin = 30)
        val shown = stored.forToday(today = "2026-11-29", todayWeekStart = "2026-11-23")
        assertEquals(30, shown.walkMin)
        assertFalse(shown.logDone)
    }

    @Test
    fun sameDayIsUnchanged() {
        val stored = snapshot(date = "2026-11-29", weekStart = "2026-11-23", walkMin = 60)
        assertTrue(stored.forToday("2026-11-29", "2026-11-23") === stored)
    }

    @Test
    fun narrowOrLargeFontDropsTheMinuteSuffix() {
        assertEquals("60/90 min", walkLabel(60, 90, compact = false))
        assertEquals("60/90", walkLabel(60, 90, compact = true))
    }

    private fun snapshot(date: String, weekStart: String, walkMin: Int) = TodaySnapshot(
        date = date,
        weekStart = weekStart,
        logDone = true,
        fastDone = true,
        trainDone = true,
        walkMin = walkMin,
        walkTargetMin = 90,
    )

    private fun calendar(year: Int, month: Int, day: Int): Calendar {
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, 15)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }
}
