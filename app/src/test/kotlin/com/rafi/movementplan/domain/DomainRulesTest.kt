package com.rafi.movementplan.domain

import com.rafi.movementplan.domain.date.Dates
import com.rafi.movementplan.domain.units.Units
import com.rafi.movementplan.widget.TodaySnapshot
import com.rafi.movementplan.widget.walkLabel
import com.rafi.movementplan.widget.weekStartFromIso
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class DomainRulesTest {
    @Test
    fun mondayOfTheLocalWeekMatchesThePage() {
        assertEquals(LocalDate.parse("2026-11-23"), Dates.weekStart(LocalDate.parse("2026-11-29")))
        assertEquals(LocalDate.parse("2026-11-23"), Dates.weekStart(LocalDate.parse("2026-11-23")))
        assertEquals(LocalDate.parse("2026-11-30"), Dates.weekStart(LocalDate.parse("2026-11-30")))
        assertEquals("2026-11-23", weekStartFromIso("2026-11-25"))
    }

    @Test
    fun sundayBelongsToThePreviousMonday() {
        assertEquals(LocalDate.parse("2026-11-23"), Dates.weekStart(LocalDate.parse("2026-11-29")))
    }

    @Test
    fun midnightFollowsTheDeviceZone() {
        val jakarta = ZoneId.of("Asia/Jakarta")
        val before = Instant.parse("2026-11-29T16:59:00Z")
        val after = Instant.parse("2026-11-29T17:00:15Z")
        assertEquals(LocalDate.parse("2026-11-29"), Dates.localDate(before, jakarta))
        assertEquals(LocalDate.parse("2026-11-30"), Dates.localDate(after, jakarta))
        assertEquals(LocalDate.parse("2026-11-23"), Dates.weekStart(Dates.localDate(before, jakarta)))
        assertEquals(LocalDate.parse("2026-11-30"), Dates.weekStart(Dates.localDate(after, jakarta)))

        val losAngeles = ZoneId.of("America/Los_Angeles")
        val laBefore = Instant.parse("2026-11-30T07:59:00Z")
        val laAfter = Instant.parse("2026-11-30T08:00:15Z")
        assertEquals(LocalDate.parse("2026-11-29"), Dates.localDate(laBefore, losAngeles))
        assertEquals(LocalDate.parse("2026-11-30"), Dates.localDate(laAfter, losAngeles))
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

    @Test
    fun unitsRoundTripAndBmiStayMetric() {
        val kg = 72.4
        val lb = Units.kgToLb(kg)
        assertEquals(kg, Units.lbToKg(lb), 1e-9)
        assertEquals(159.6, Units.round1(lb), 0.0)
        val cm = 172.0
        val feet = Units.cmToFeetInches(cm)
        assertEquals(cm, Units.feetInchesToCm(feet.feet, feet.inches), 1e-9)
        assertEquals(5, feet.feet)
        val bmi = Units.bmi(kg, cm)
        assertEquals(24.5, Units.round1(bmi!!), 0.0)
        assertNull(Units.bmi(kg, 0.0))
        assertEquals(kg, Units.weightToKg("159.6", Units.IMPERIAL)!!, 0.05)
        assertEquals(kg, Units.weightToKg("72.4", Units.METRIC)!!, 0.0)
        assertEquals("159.6", Units.formatWeightValue(kg, Units.IMPERIAL))
        assertEquals("72.4", Units.formatWeightValue(kg, Units.METRIC))
        assertEquals("\u22123.6", Units.formatSignedWeight(-3.6, Units.METRIC))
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
}
