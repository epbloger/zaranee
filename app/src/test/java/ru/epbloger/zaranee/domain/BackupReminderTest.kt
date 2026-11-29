package ru.epbloger.zaranee.domain

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class BackupReminderTest {
    @Test fun onlyRemindsAfterThirtyDaysWithData(){
        val day=LocalDate.of(2024,2,29)
        val state=BackupReminder().observeData(day)
        assertFalse(BackupReminder().due(day,true))
        assertEquals(state,state.observeData(day.plusDays(1)))
        for(i in -400L..400L){
            val now=day.plusDays(i)
            assertEquals(i<0||i>=30,state.due(now,true))
            assertFalse(state.due(now,false))
            val verified=state.postpone(now).verified(now)
            assertEquals(now,verified.lastVerified)
            assertNull(verified.postponedOn)
            assertFalse(verified.due(now,true))
            assertTrue(verified.due(now.plusDays(30),true))
        }
    }
    @Test fun postponeSuppressesForSevenDaysAndDoesNotPretendToExport(){
        val day=LocalDate.of(2024,2,29)
        val state=BackupReminder().observeData(day.minusDays(30)).postpone(day)
        assertNull(state.lastVerified)
        for(i in 0L..6L)assertFalse(state.due(day.plusDays(i),true))
        assertTrue(state.due(day.plusDays(7),true))
        assertTrue(state.due(day.minusDays(1),true).not())
        assertTrue(state.due(day.minusDays(31),true))
    }
}
