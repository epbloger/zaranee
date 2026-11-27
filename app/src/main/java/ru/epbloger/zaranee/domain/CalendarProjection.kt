package ru.epbloger.zaranee.domain
import java.time.LocalDate

data class CalendarOccurrence(val date:LocalDate,val projected:Boolean)
object CalendarProjection{
    /** Future repeats are a preview, never stored as completed or real scheduled occurrences. */
    fun dates(rule:Rule,due:LocalDate?,original:LocalDate?,today:LocalDate,from:LocalDate,to:LocalDate):List<CalendarOccurrence>{
        if(due==null||from>to)return emptyList()
        val result=mutableListOf<CalendarOccurrence>()
        if(due in from..to)result+=CalendarOccurrence(due,false)
        if(due<today||due>to||due>today.plusDays(366)||rule.mode==Mode.ONCE||rule.mode==Mode.UNSCHEDULED)return result
        val end=minOf(to,today.plusDays(366),DataBounds.latest)
        var current:LocalDate=due
        var anchor=original?:due
        repeat(367){
            val next=Schedule.next(rule,anchor,current)?:return result
            if(next<=current||next>end)return result
            if(next>=from)result+=CalendarOccurrence(next,true)
            current=next
            anchor=next
        }
        return result
    }
}
