package ru.epbloger.zaranee.domain
import org.junit.Assert.*
import org.junit.Test
import java.time.*
class ReminderBoundaryTest{
    @Test fun springGapAndAutumnOverlapAreDeterministic(){
        val zone=ZoneId.of("Europe/Berlin")
        val spring=LocalDate.of(2026,3,29)
        assertFalse(ReminderPolicy.readyAt(spring,150,0,Instant.parse("2026-03-29T01:29:59Z"),zone))
        assertTrue(ReminderPolicy.readyAt(spring,150,0,Instant.parse("2026-03-29T01:30:00Z"),zone))
        val autumn=LocalDate.of(2026,10,25)
        assertTrue(ReminderPolicy.readyAt(autumn,150,0,Instant.parse("2026-10-25T00:30:00Z"),zone))
        assertTrue(ReminderPolicy.readyAt(autumn,150,0,Instant.parse("2026-10-25T01:30:00Z"),zone))
    }
    @Test fun snoozeLastsOneRealHourAcrossTimezoneChanges(){
        val start=Instant.parse("2026-10-25T00:50:00Z")
        val until=ReminderPolicy.snooze(start)
        assertEquals(3600L,Duration.between(start,until).seconds)
        val due=LocalDate.of(2026,10,24)
        for(zone in listOf(ZoneId.of("Europe/Berlin"),ZoneId.of("Asia/Yekaterinburg"),ZoneOffset.UTC)){
            assertFalse(ReminderPolicy.readyAt(due,540,0,until.minusSeconds(1),zone,until))
            assertTrue(ReminderPolicy.readyAt(due,540,0,until,zone,until))
        }
    }
    @Test fun reminderIdentityChangesWhenScheduleOrOccurrenceChanges(){
        val d=LocalDate.of(2026,11,28)
        val id=ReminderPolicy.identity(1,d,540,0)
        assertNotEquals(id,ReminderPolicy.identity(2,d,540,0))
        assertNotEquals(id,ReminderPolicy.identity(1,d.plusDays(1),540,0))
        assertNotEquals(id,ReminderPolicy.identity(1,d,541,0))
        assertNotEquals(id,ReminderPolicy.identity(1,d,540,1))
    }

    @Test fun staleOrRepeatedDeliveryCannotSnoozeAgain(){
        val token=ReminderPolicy.identity(4,LocalDate.of(2026,11,28),540,0)
        val original=ReminderPolicy.deliveryKey(token,null)
        val later=ReminderPolicy.deliveryKey(token,Instant.parse("2026-11-28T10:00:00Z"))
        assertTrue(ReminderPolicy.canAct(original,original,original))
        assertFalse(ReminderPolicy.canAct(original,original,later))
        assertFalse(ReminderPolicy.canAct(original,later,later))
        assertFalse(ReminderPolicy.canAct(null,later,later))
        assertFalse(ReminderPolicy.canAct(later,null,later))
        assertTrue(ReminderPolicy.canAct(later,later,later))
    }
}
