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
    @Test fun doesNotPlanBeyondSupportedCalendarOrOverflowRevision(){
        val day=LocalDate.of(9999,12,30)
        val items=listOf(
            PlanningItem("strict",0,day,day,60,2,0,true),
            PlanningItem("flex",0,day,day,30,0,3,false),
            PlanningItem("old",Long.MAX_VALUE,day,day,30,0,3,false)
        )
        val plan=LoadPlanner.plan(day,60,items)
        assertEquals(setOf(day,DataBounds.latest),plan.after.keys)
        assertEquals(listOf(PlannedMove("flex",0,day,DataBounds.latest)),plan.moves)
        assertEquals(plan.before.values.sum(),plan.after.values.sum())
        assertTrue(LoadPlanner.plan(DataBounds.latest,60,items).moves.isEmpty())
    }
}
