package ru.epbloger.zaranee.domain

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class ExternalInputAndVacationTest {
    @Test fun externalInputIsBoundedAndPreservesLongNotes(){
        assertNull(SharedTaskInput.bounded("   "))
        val raw=requireNotNull(SharedTaskInput.bounded("x".repeat(10000)))
        assertEquals(2001,raw.length)
        assertEquals(200,SharedTaskInput.title(raw).length)
        assertEquals(2000,SharedTaskInput.notes(raw).length)
        assertEquals("Замена фильтра каждые 30 дней",SharedTaskInput.title("Замена фильтра\nкаждые 30 дней"))
        assertNotNull(QuickTaskInput.parse(SharedTaskInput.title("Замена фильтра каждые 30 дней"),LocalDate.of(2026,11,28)))
    }
    @Test fun vacationNeverSuppressesCriticalOrChangesEndBoundary(){
        val end=LocalDate.of(2026,12,10)
        assertFalse(VacationPolicy.allows(end,end,false,1))
        assertTrue(VacationPolicy.allows(end,end,true,0))
        assertTrue(VacationPolicy.allows(end,end,false,2))
        assertTrue(VacationPolicy.allows(end,end.plusDays(1),false,0))
        assertTrue(VacationPolicy.allows(null,end,false,0))
    }
    @Test fun seasonalIdeasAreOptionalAndBounded(){
        for(month in 1..12)assertTrue(SeasonalIdeas.ids(month).size in 1..4)
        assertTrue("2-18" in SeasonalIdeas.ids(4))
        assertTrue("7-16" in SeasonalIdeas.ids(10))
    }
}
