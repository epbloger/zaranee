package ru.epbloger.zaranee.domain

import java.time.LocalDate
import java.time.DayOfWeek
import java.time.temporal.TemporalAdjusters
import java.time.YearMonth
import java.time.temporal.ChronoUnit

enum class Mode { ONCE, RELATIVE, FIXED, MONTH_DAY, YEARLY, WEEKDAYS, UNSCHEDULED, MONTH_END, MONTH_NTH_WEEKDAY, MONTH_LAST_WEEKDAY }
enum class UnitOfTime { DAY, WEEK, MONTH, YEAR }
data class Rule(val mode: Mode, val anchor: LocalDate, val interval: Int = 1, val unit: UnitOfTime = UnitOfTime.DAY, val weekdays: Set<Int> = emptySet()) {
    init { require(interval in 1..3650); require(weekdays.all { it in 1..7 }); require(mode != Mode.WEEKDAYS || weekdays.isNotEmpty()); require(mode!=Mode.MONTH_NTH_WEEKDAY||anchor.dayOfMonth<=28); require(mode !in setOf(Mode.MONTH_NTH_WEEKDAY,Mode.MONTH_LAST_WEEKDAY)||unit==UnitOfTime.MONTH) }
}
object Schedule {
    fun ordinal(date:LocalDate):Int=((date.dayOfMonth-1)/7+1).coerceAtMost(4)
    fun monthlyWeekday(month:YearMonth,weekday:Int,ordinal:Int?):LocalDate{
        require(weekday in 1..7 && (ordinal==null||ordinal in 1..4))
        val day=DayOfWeek.of(weekday)
        return if(ordinal==null)month.atEndOfMonth().with(TemporalAdjusters.previousOrSame(day))
        else month.atDay(1).with(TemporalAdjusters.dayOfWeekInMonth(ordinal,day))
    }
    fun isMonthlyWeekday(mode:Mode)=mode==Mode.MONTH_NTH_WEEKDAY||mode==Mode.MONTH_LAST_WEEKDAY
    private fun monthOccurrence(rule:Rule,month:YearMonth):LocalDate =
        if(rule.mode==Mode.MONTH_END)month.atEndOfMonth()
        else monthlyWeekday(month,rule.anchor.dayOfWeek.value,if(rule.mode==Mode.MONTH_LAST_WEEKDAY)null else ordinal(rule.anchor))
    private fun add(date: LocalDate, amount: Long, unit: UnitOfTime): LocalDate = when(unit) {
        UnitOfTime.DAY -> date.plusDays(amount)
        UnitOfTime.WEEK -> date.plusWeeks(amount)
        UnitOfTime.MONTH -> date.plusMonths(amount)
        UnitOfTime.YEAR -> date.plusYears(amount)
    }
    /** Earliest fixed occurrence strictly after date; always calculated from original anchor. */
    fun fixedAfter(rule: Rule, date: LocalDate): LocalDate {
        val anchor = rule.anchor
        if(rule.mode==Mode.MONTH_END||isMonthlyWeekday(rule.mode)){
            val month=YearMonth.from(anchor)
            val first=monthOccurrence(rule,month)
            if(date<first)return first
            val elapsed=ChronoUnit.MONTHS.between(month,YearMonth.from(date))
            var k=elapsed/rule.interval
            var candidate=monthOccurrence(rule,month.plusMonths(Math.multiplyExact(k,rule.interval.toLong())))
            if(candidate<=date){k++;candidate=monthOccurrence(rule,month.plusMonths(Math.multiplyExact(k,rule.interval.toLong())))}
            return candidate
        }
        if (date < anchor) return anchor
        val unit = when(rule.mode) { Mode.MONTH_DAY -> UnitOfTime.MONTH; Mode.YEARLY -> UnitOfTime.YEAR; else -> rule.unit }
        val elapsed = when(unit) {
            UnitOfTime.DAY -> ChronoUnit.DAYS.between(anchor,date)
            UnitOfTime.WEEK -> ChronoUnit.WEEKS.between(anchor,date)
            UnitOfTime.MONTH -> ChronoUnit.MONTHS.between(YearMonth.from(anchor),YearMonth.from(date))
            UnitOfTime.YEAR -> (date.year-anchor.year).toLong()
        }
        var k = elapsed / rule.interval
        var candidate = add(anchor, Math.multiplyExact(k,rule.interval.toLong()),unit)
        if (candidate <= date) { k++; candidate = add(anchor,Math.multiplyExact(k,rule.interval.toLong()),unit) }
        return candidate
    }
    fun first(rule: Rule): LocalDate? = when(rule.mode) {
        Mode.UNSCHEDULED -> null
        Mode.WEEKDAYS -> weekdayAfter(rule,rule.anchor.minusDays(1))
        Mode.MONTH_END,Mode.MONTH_NTH_WEEKDAY,Mode.MONTH_LAST_WEEKDAY -> monthOccurrence(rule,YearMonth.from(rule.anchor))
        else -> rule.anchor
    }
    private fun weekdayAfter(rule: Rule,date: LocalDate): LocalDate {
        val start = maxOf(date.plusDays(1),rule.anchor)
        return (0L..6L).asSequence().map { start.plusDays(it) }.first { it.dayOfWeek.value in rule.weekdays }
    }
    fun next(rule: Rule, scheduled: LocalDate?, completed: LocalDate): LocalDate? = when(rule.mode) {
        Mode.ONCE,Mode.UNSCHEDULED -> null
        Mode.RELATIVE -> add(completed,rule.interval.toLong(),rule.unit)
        Mode.FIXED,Mode.MONTH_DAY,Mode.YEARLY,Mode.MONTH_END,Mode.MONTH_NTH_WEEKDAY,Mode.MONTH_LAST_WEEKDAY -> fixedAfter(rule,maxOf(scheduled ?: completed,completed))
        Mode.WEEKDAYS -> weekdayAfter(rule,maxOf(scheduled ?: completed,completed))
    }
    fun skip(rule: Rule,scheduled: LocalDate): LocalDate? = next(rule,scheduled,scheduled)
}
data class CounterRule(val lastService: Long,val interval: Long) {
    init { require(lastService >= 0); require(interval > 0) }
    val dueAt: Long get() = Math.addExact(lastService,interval)
    fun remaining(reading: Long): Long { require(reading >= lastService); return (dueAt-reading).coerceAtLeast(0) }
}
data class ServiceStatus(val dateDue: Boolean,val counterDue: Boolean) { val due: Boolean get() = dateDue || counterDue }
fun serviceStatus(today: LocalDate, date: LocalDate?, reading: Long?, counter: CounterRule?): ServiceStatus = ServiceStatus(date != null && today >= date, reading != null && counter != null && reading >= counter.dueAt)
data class Candidate(val id:String,val minutes:Int,val urgency:Int) { init { require(minutes > 0) } }
fun selectTasks(minutes:Int, candidates:List<Candidate>):List<Candidate> {
    require(minutes >= 0)
    var remaining = minutes
    return candidates.distinctBy { it.id }.sortedWith(compareByDescending<Candidate>{it.urgency}.thenBy{it.minutes}.thenBy{it.id}).filter { if(it.minutes<=remaining) { remaining-=it.minutes; true } else false }
}
