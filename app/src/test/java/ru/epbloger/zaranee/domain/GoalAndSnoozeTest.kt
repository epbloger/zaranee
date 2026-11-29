package ru.epbloger.zaranee.domain

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class GoalAndSnoozeTest {
    @Test fun calendarPeriodsHaveStableBoundariesAndPartialFirstPeriod(){
        val anchor=LocalDate.of(2026,11,29)
        assertEquals(GoalPeriod(anchor,anchor),GoalPeriod.of(anchor,anchor.minusDays(1),UnitOfTime.DAY))
        assertEquals(GoalPeriod(anchor,anchor),GoalPeriod.of(anchor,anchor,UnitOfTime.WEEK))
        assertEquals(GoalPeriod(anchor.plusDays(1),anchor.plusDays(7)),GoalPeriod.of(anchor,anchor.plusDays(1),UnitOfTime.WEEK))
        assertEquals(GoalPeriod(anchor,anchor.plusDays(1)),GoalPeriod.of(anchor,anchor,UnitOfTime.MONTH))
        val leap=LocalDate.of(2028,2,2)
        assertEquals(LocalDate.of(2028,2,29),GoalPeriod.of(leap,leap,UnitOfTime.MONTH).end)
        val last=DataBounds.latest
        assertEquals(last,GoalPeriod.of(last,last,UnitOfTime.WEEK).end)
        assertTrue(runCatching{GoalPeriod.of(anchor,anchor,UnitOfTime.YEAR)}.isFailure)
    }
    @Test fun snoozeUsesExactOccurrenceAndDoesNotSpillIntoTomorrow(){
        val day=LocalDate.of(2026,11,29)
        val zone=ZoneId.of("Europe/Berlin")
        val first=IntradaySnooze.Event("a:|😀",day,480)
        val second=first.copy(minute=840)
        assertEquals(first,IntradaySnooze.parseKey(IntradaySnooze.key(first)))
        assertTrue(IntradaySnooze.key(first)!=IntradaySnooze.key(second))
        val now=day.atTime(8,5).atZone(zone).toInstant()
        for(n in listOf(10,30,60)){
            val target=IntradaySnooze.target(first,now,zone,n)
            assertEquals(now.plusSeconds(n*60L),target)
            assertEquals(first,IntradaySnooze.eventFromDelivery(first.taskId,IntradaySnooze.delivery(first,target)))
        }
        assertNull(IntradaySnooze.target(first,now,zone,5))
        assertNull(IntradaySnooze.target(first,day.atTime(23,55).atZone(zone).toInstant(),zone,10))
        assertNull(IntradaySnooze.target(first,now.plusSeconds(86400),zone,30))
        assertNull(IntradaySnooze.parseKey("5:x:2026-11-29:9999"))
    }
}
