package ru.epbloger.zaranee.domain
import org.junit.Test
import org.junit.Assert.*
import java.time.LocalDate
class LoadPlannerTest{
    @Test fun movesOnlyFlexibleWithinWindow(){
        val day=LocalDate.parse("2026-11-28")
        val items=listOf(PlanningItem("strict",0,day,day,60,2,0,true),PlanningItem("flex",0,day,day,30,0,1,false))
        val plan=LoadPlanner.plan(day,60,items)
        assertEquals(listOf(PlannedMove("flex",0,day,day.plusDays(1))),plan.moves)
        assertEquals(90,plan.before[day]);assertEquals(60,plan.after[day]);assertEquals(30,plan.after[day.plusDays(1)])
    }
}
