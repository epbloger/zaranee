package ru.epbloger.zaranee.domain
import org.junit.Test
import org.junit.Assert.*
import java.time.LocalDate
import java.time.LocalDateTime
class ReminderPolicyTest{
    @Test fun validTimes(){assertEquals(570,ReminderPolicy.parseTime("09:30"));assertEquals(0,ReminderPolicy.parseTime("0:00"));assertNull(ReminderPolicy.parseTime("24:00"));assertNull(ReminderPolicy.parseTime("12:60"))}
    @Test fun leadAcrossMonth(){assertEquals(LocalDateTime.parse("2026-11-30T09:00"),ReminderPolicy.target(LocalDate.parse("2026-12-02"),540,2))}
    @Test fun notBeforeTargetAndSnooze(){val d=LocalDate.parse("2026-12-02");assertFalse(ReminderPolicy.ready(d,540,0,d.atTime(8,59)));assertTrue(ReminderPolicy.ready(d,540,0,d.atTime(9,0)));assertFalse(ReminderPolicy.ready(d,540,0,d.atTime(9,30),d.atTime(10,0)));assertTrue(ReminderPolicy.ready(d,540,0,d.atTime(10,0),d.atTime(10,0)))}
}
