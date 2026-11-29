package ru.epbloger.zaranee.domain

import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** Calendar periods, not elapsed timers. The first period begins at the chosen start. */
data class GoalPeriod(val start:LocalDate,val end:LocalDate){
    companion object {
        const val MAX_TARGET=1000000
        fun of(anchor:LocalDate,day:LocalDate,unit:UnitOfTime):GoalPeriod{
            DataBounds.date(anchor);DataBounds.date(day)
            val date=maxOf(anchor,day)
            val first=when(unit){
                UnitOfTime.DAY->date
                UnitOfTime.WEEK->date.minusDays((date.dayOfWeek.value-1).toLong())
                UnitOfTime.MONTH->date.withDayOfMonth(1)
                else->error("Unsupported goal period")
            }
            val last=when(unit){
                UnitOfTime.DAY->date
                UnitOfTime.WEEK->first.plusDays(6)
                UnitOfTime.MONTH->date.with(TemporalAdjusters.lastDayOfMonth())
                else->error("Unsupported goal period")
            }
            return GoalPeriod(maxOf(anchor,first),minOf(last,DataBounds.latest))
        }
    }
}
