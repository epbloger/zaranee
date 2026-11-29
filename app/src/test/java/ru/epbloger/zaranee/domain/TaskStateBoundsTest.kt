package ru.epbloger.zaranee.domain
import org.junit.Test
import org.junit.Assert.*
import java.time.LocalDate
class TaskStateBoundsTest{
    @Test fun validatesOpenClosedAndCounterStates(){
        val d=LocalDate.of(2026,11,28)
        for(mode in Mode.entries){
            val unit=if(Schedule.isMonthlyWeekday(mode))UnitOfTime.MONTH else UnitOfTime.DAY
            val r=Rule(mode,d,unit=unit,weekdays=if(mode==Mode.WEEKDAYS)setOf(d.dayOfWeek.value)else emptySet())
            val due=Schedule.first(r)?.toString()
            TaskStateBounds.validate(r,due,false,null,null)
            assertEquals(mode==Mode.ONCE,runCatching{TaskStateBounds.validate(r,null,true,null,null)}.isSuccess)
            assertEquals(mode!=Mode.ONCE,runCatching{TaskStateBounds.validate(r,due,false,1,null)}.isSuccess)
            assertEquals(mode==Mode.UNSCHEDULED,runCatching{TaskStateBounds.validate(r,null,false,null,null)}.isSuccess)
        }
    }
    @Test fun monthlyWeekdayRulesRejectInvalidAnchorsAndUnits(){
        val fifth=LocalDate.of(2024,2,29)
        assertTrue(runCatching{Rule(Mode.MONTH_NTH_WEEKDAY,fifth,unit=UnitOfTime.MONTH)}.isFailure)
        val last=Rule(Mode.MONTH_LAST_WEEKDAY,fifth,unit=UnitOfTime.MONTH)
        assertEquals(fifth,Schedule.first(last))
        for(mode in listOf(Mode.MONTH_NTH_WEEKDAY,Mode.MONTH_LAST_WEEKDAY))for(unit in UnitOfTime.entries.filter{it!=UnitOfTime.MONTH}){
            assertTrue(runCatching{Rule(mode,fifth.minusDays(1),unit=unit)}.isFailure)
        }
    }
    @Test fun weekdayAtEndOfRangeCannotCreateInvalidDate(){
        val d=DataBounds.latest
        val r=Rule(Mode.WEEKDAYS,d,weekdays=setOf(d.dayOfWeek.value%7+1))
        assertTrue(runCatching{TaskStateBounds.validate(r,d.toString(),false,null,null)}.isFailure)
    }
}
