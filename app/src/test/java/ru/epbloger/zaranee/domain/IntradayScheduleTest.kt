package ru.epbloger.zaranee.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class IntradayScheduleTest {
    private val zone = ZoneId.of("Europe/Amsterdam")
    private val day = LocalDate.of(2026, 11, 29)
    private val times = listOf(480, 840, 1200)
    private val noon = day.atTime(12, 0).atZone(zone).toInstant()

    @Test fun explicitAndHourlySchedulesAreCanonical() {
        assertEquals(times, IntradaySchedule.parseTimes(listOf("20:00", "8:00", "14:00")))
        assertEquals(times, IntradaySchedule.decode(IntradaySchedule.encode(times)))
        assertEquals(times, IntradaySchedule.everyHours(480, 6))
        assertEquals(24, IntradaySchedule.everyHours(0, 1).size)
        assertNull(IntradaySchedule.parseTimes(listOf("08:00", "08:00")))
        assertNull(IntradaySchedule.parseTimes(listOf("24:00", "14:00")))
        assertNull(IntradaySchedule.parseTimes(listOf("08:00")))
        assertTrue(runCatching { IntradaySchedule.decode("840,480") }.isFailure)
        assertTrue(runCatching { IntradaySchedule.everyHours(1400, 2) }.isFailure)
    }
    @Test fun completionAndSkipAreIndependentAndDatesNeverOverlap() {
        val morning = IntradaySchedule.Mark(IntradaySchedule.Slot(day, 480), false)
        val evening = IntradaySchedule.Mark(IntradaySchedule.Slot(day, 1200), true)
        val rows = IntradaySchedule.events(times, day, day, noon, zone, listOf(morning, evening))
        assertEquals(listOf(IntradaySchedule.Status.COMPLETED, IntradaySchedule.Status.UPCOMING, IntradaySchedule.Status.SKIPPED), rows.map { it.status })
        assertEquals(IntradaySchedule.Slot(day, 840), IntradaySchedule.nextFuture(times, day, noon, zone, listOf(morning, evening)))
        val tomorrow = day.plusDays(1)
        assertTrue(IntradaySchedule.events(times, day, tomorrow, noon, zone, listOf(morning, evening)).all { it.status == IntradaySchedule.Status.UPCOMING })
        assertTrue(IntradaySchedule.events(times, day, day.minusDays(1), noon, zone, emptyList()).isEmpty())
        assertTrue(runCatching { IntradaySchedule.events(times, day, day, noon, zone, listOf(morning, morning)) }.isFailure)
    }
    @Test fun rolloverDoesNotResendPastDaysAndHandlesDateLimit() {
        val yesterday = day.minusDays(1)
        assertTrue(IntradaySchedule.events(times, yesterday, yesterday, noon, zone, emptyList()).all { it.status == IntradaySchedule.Status.MISSED })
        val late = day.atTime(23, 59).atZone(zone).toInstant()
        assertEquals(IntradaySchedule.Slot(day.plusDays(1), 480), IntradaySchedule.nextFuture(times, yesterday, late, zone, emptyList()))
        val last = LocalDate.of(9999, 12, 31)
        assertNull(IntradaySchedule.nextFuture(times, day, last.atTime(23, 59).atZone(zone).toInstant(), zone, emptyList()))
    }
    @Test fun daylightSavingChangesDoNotDuplicateLocalSlotIdentity() {
        val spring = LocalDate.of(2026, 3, 29)
        val autumn = LocalDate.of(2026, 10, 25)
        for (date in listOf(spring, autumn)) {
            val slots = IntradaySchedule.events(listOf(90, 150, 210), date, date, date.atStartOfDay(zone).toInstant(), zone, emptyList())
            assertEquals(3, slots.map { it.slot }.distinct().size)
            assertEquals(listOf(90, 150, 210), slots.map { it.slot.minute })
            assertTrue(slots.all { it.slot.target(zone) >= date.atStartOfDay(zone).toInstant() })
        }
    }
    @Test fun springForwardOrdersFutureSlotsByActualInstant(){
        val spring=LocalDate.of(2026,3,29)
        val now=spring.atTime(1,59).atZone(zone).toInstant()
        val minutes=listOf(150,180,240)
        assertEquals(IntradaySchedule.Slot(spring,180),IntradaySchedule.nextFuture(minutes,spring,now,zone,emptyList()))
        val afterThree=spring.atTime(3,1).atZone(zone).toInstant()
        assertEquals(IntradaySchedule.Slot(spring,150),IntradaySchedule.nextFuture(minutes,spring,afterThree,zone,emptyList()))
    }

    @Test fun weekdaySelectionSkipsOffDaysAndDoesNotChangeSlotTimes(){
        val monday=LocalDate.of(2026,11,30)
        val friday=monday.plusDays(4)
        val days=setOf(1,5)
        assertEquals(monday,IntradaySchedule.nextDay(monday,monday,days))
        assertEquals(friday,IntradaySchedule.nextDay(monday,monday.plusDays(1),days))
        val after=monday.atTime(23,59).atZone(zone).toInstant()
        assertEquals(IntradaySchedule.Slot(friday,480),IntradaySchedule.nextFuture(times,monday,after,zone,emptyList(),days))
        assertTrue(IntradaySchedule.events(times,monday,monday.plusDays(1),after,zone,emptyList(),days).isEmpty())
        val last=LocalDate.of(9999,12,31)
        assertNull(IntradaySchedule.nextDay(last,last,setOf(last.dayOfWeek.value%7+1)))
    }

}
