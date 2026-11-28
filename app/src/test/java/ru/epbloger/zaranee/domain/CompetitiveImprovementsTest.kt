package ru.epbloger.zaranee.domain

import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.*
import org.junit.Test

class CompetitiveImprovementsTest {
    @Test fun nthAndLastWeekdaysPreserveRuleAcrossMonths(){
        for(year in 2024..2032)for(month in 1..12)for(day in 1..7)for(n in listOf(1,2,3,4,null)){
            val ym=YearMonth.of(year,month)
            val anchor=Schedule.monthlyWeekday(ym,day,n)
            val rule=Rule(if(n==null)Mode.MONTH_LAST_WEEKDAY else Mode.MONTH_NTH_WEEKDAY,anchor,1,UnitOfTime.MONTH)
            assertEquals(anchor,Schedule.first(rule))
            val next=Schedule.next(rule,anchor,anchor)
            assertEquals(Schedule.monthlyWeekday(ym.plusMonths(1),day,n),next)
            assertEquals(day,next!!.dayOfWeek.value)
            assertEquals(next,Schedule.skip(rule,anchor))
        }
    }
    @Test fun naturalTextRequiresUnambiguousSuffix(){
        val today=LocalDate.of(2026,2,20)
        assertEquals(Rule(Mode.RELATIVE,today,3,UnitOfTime.MONTH),QuickTaskInput.parse("Фильтр раз в три месяца",today)?.rule)
        assertEquals(Rule(Mode.ONCE,today.plusWeeks(2)),QuickTaskInput.parse("Фильтр через две недели",today)?.rule)
        val proposal=requireNotNull(QuickTaskInput.parse("Оплата каждое 31-е число",today))
        assertEquals(LocalDate.of(2026,2,28),proposal.firstDue)
        assertEquals(LocalDate.of(2026,3,31),Schedule.next(proposal.rule,proposal.firstDue,proposal.firstDue!!))
        assertNull(QuickTaskInput.parse("Фильтр завтра через две недели",today))
        assertNull(QuickTaskInput.parse("Фильтр через 0 дней",today))
    }
    @Test fun timingAndCounterDeduplication(){
        val date=LocalDate.of(2026,1,1)
        assertEquals(DeadlineStats.Result(2,2,3.0),DeadlineStats.calculate(listOf(-2L,0L,2L,4L).map{DeadlineStats.Sample(date,date.plusDays(it))}))
        assertEquals(DeadlineStats.Result(0,0,0.0),DeadlineStats.calculate(emptyList()))
        val key=CounterAlertPolicy.key(1,100,20)
        assertTrue(CounterAlertPolicy.shouldDeliver(key,null,false,true))
        assertFalse(CounterAlertPolicy.shouldDeliver(key,key,false,true))
        assertFalse(CounterAlertPolicy.shouldDeliver(key,null,true,true))
        assertFalse(CounterAlertPolicy.shouldDeliver(key,null,false,false))
        assertTrue(CounterAlertPolicy.shouldDeliver(CounterAlertPolicy.key(2,120,20),key,false,true))
    }
}
