package ru.epbloger.zaranee.domain

import org.junit.Test
import org.junit.Assert.*
import java.time.LocalDate
import java.time.YearMonth

class ScheduleBoundaryTest{
    @Test fun allMonthEndAnchorsRecoverOverLeapYears(){
        for(year in 1999..2032)for(month in 1..12){
            val start=YearMonth.of(year,month).atEndOfMonth()
            val rule=Rule(Mode.MONTH_DAY,start)
            for(n in 1L..24){
                val before=start.plusMonths(n-1)
                assertEquals(start.plusMonths(n),Schedule.fixedAfter(rule,before))
            }
        }
    }
    @Test fun fixedScheduleAlwaysMovesForward(){
        val anchor=LocalDate.of(2024,2,29)
        for(unit in UnitOfTime.entries)for(interval in listOf(1,2,7,3650)){
            val rule=Rule(Mode.FIXED,anchor,interval,unit)
            for(offset in listOf(0L,1L,31L,365L,4000L)){
                val after=anchor.plusDays(offset)
                assertTrue(Schedule.fixedAfter(rule,after)>after)
            }
        }
    }
    @Test fun datesAndNumbersCannotOverflowStorage(){
        assertEquals(LocalDate.of(1900,1,1),DataBounds.parse("1900-01-01"))
        assertTrue(runCatching{DataBounds.parse("1899-12-31")}.isFailure)
        assertTrue(runCatching{DataBounds.parse("+10000-01-01")}.isFailure)
        assertTrue(runCatching{DataBounds.parse("2026-02-29")}.isFailure)
        assertEquals(Long.MAX_VALUE,DataBounds.counter(Long.MAX_VALUE-1,1))
        assertTrue(runCatching{DataBounds.counter(Long.MAX_VALUE,1)}.isFailure)
        assertTrue(runCatching{DataBounds.revision(Long.MAX_VALUE)}.isFailure)
    }

    @Test fun trueLastDayOfMonthDoesNotDrift(){
        for(year in 1900..2100)for(month in 1..12){
            val ym=YearMonth.of(year,month)
            for(day in listOf(1,ym.lengthOfMonth()/2,ym.lengthOfMonth()))for(interval in listOf(1,2,3,6,12,3650)){
                val rule=Rule(Mode.MONTH_END,ym.atDay(day),interval,UnitOfTime.MONTH)
                assertEquals(ym.atEndOfMonth(),Schedule.first(rule))
                for(k in 0L..5L){
                    val due=ym.plusMonths(k*interval).atEndOfMonth()
                    val next=ym.plusMonths((k+1)*interval).atEndOfMonth()
                    assertEquals(due,Schedule.fixedAfter(rule,due.minusDays(1)))
                    assertEquals(next,Schedule.next(rule,due,due))
                    assertEquals(next,Schedule.skip(rule,due))
                }
            }
        }
    }
    @Test fun seasonalIntervalsKeepChosenDayAndCalendarPreview(){
        val anchor=LocalDate.of(2024,1,31)
        for(interval in listOf(3,6)){
            val rule=Rule(Mode.FIXED,anchor,interval,UnitOfTime.MONTH)
            for(k in 0L..12L)assertEquals(anchor.plusMonths((k+1)*interval),Schedule.fixedAfter(rule,anchor.plusMonths(k*interval)))
        }
        val rule=Rule(Mode.MONTH_END,LocalDate.of(2024,2,5))
        assertEquals(listOf(LocalDate.of(2024,2,29),LocalDate.of(2024,3,31),LocalDate.of(2024,4,30)),CalendarProjection.dates(rule,Schedule.first(rule),null,LocalDate.of(2024,2,5),LocalDate.of(2024,2,1),LocalDate.of(2024,4,30)).map{it.date})
    }
}
