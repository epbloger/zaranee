package ru.epbloger.zaranee.domain
import org.junit.Test
import org.junit.Assert.*
import java.time.LocalDate
class TaskStateBoundsTest{
    @Test fun validatesOpenClosedAndCounterStates(){
        val d=LocalDate.of(2026,11,28)
        for(mode in Mode.entries){
            val r=Rule(mode,d,weekdays=if(mode==Mode.WEEKDAYS)setOf(d.dayOfWeek.value)else emptySet())
            val due=Schedule.first(r)?.toString()
            TaskStateBounds.validate(r,due,false,null,null)
            assertEquals(mode==Mode.ONCE,runCatching{TaskStateBounds.validate(r,null,true,null,null)}.isSuccess)
            assertEquals(mode!=Mode.ONCE,runCatching{TaskStateBounds.validate(r,due,false,1,null)}.isSuccess)
            assertEquals(mode==Mode.UNSCHEDULED,runCatching{TaskStateBounds.validate(r,null,false,null,null)}.isSuccess)
        }
    }
    @Test fun weekdayAtEndOfRangeCannotCreateInvalidDate(){
        val d=DataBounds.latest
        val r=Rule(Mode.WEEKDAYS,d,weekdays=setOf(d.dayOfWeek.value%7+1))
        assertTrue(runCatching{TaskStateBounds.validate(r,d.toString(),false,null,null)}.isFailure)
    }
}
