package ru.epbloger.zaranee.domain

import java.time.LocalDate
import java.time.YearMonth

/** Recognize explicit suffixes only. The editor never applies a suggestion automatically. */
data class QuickTaskSuggestion(val title:String,val rule:Rule,val caption:String,val firstDue:LocalDate?=null)
object QuickTaskInput {
    private val interval=Regex("^(.+?)\\s+(?:каждые|каждый|каждую)\\s+([0-9]{1,4})\\s+(день|дня|дней|неделю|недели|недель|месяц|месяца|месяцев|год|года|лет)$",RegexOption.IGNORE_CASE)
    private val simple=Regex("^(.+?)\\s+(каждый день|каждую неделю|каждый месяц|каждый год|раз в неделю|раз в месяц|раз в год|сегодня|завтра)$",RegexOption.IGNORE_CASE)
    private val scheduleWords=Regex("(?:^|\\s)(?:каждые|каждый|каждую|сегодня|завтра|раз в)(?:\\s|$)",RegexOption.IGNORE_CASE)
    private val words=mapOf("один" to 1,"одну" to 1,"одна" to 1,"два" to 2,"две" to 2,"три" to 3,"четыре" to 4,"пять" to 5,"шесть" to 6,"семь" to 7,"восемь" to 8,"девять" to 9,"десять" to 10,"двенадцать" to 12)
    private val extended=Regex("^(.+?)\\s+(раз в|через|каждые|каждый|каждую)\\s+([0-9]{1,4}|"+words.keys.joinToString("|")+")\\s+(день|дня|дней|неделю|недели|недель|месяц|месяца|месяцев|год|года|лет)$",RegexOption.IGNORE_CASE)
    private val monthDay=Regex("^(.+?)\\s+каждое\\s+([0-9]{1,2})(?:-е)?\\s+число(?: месяца)?$",RegexOption.IGNORE_CASE)
    private val extraWords=Regex("(?:^|\\s)(?:через|каждое)(?:\\s|$)",RegexOption.IGNORE_CASE)
    private fun extendedRule(text:String,today:LocalDate):QuickTaskSuggestion? {
        fun allowed(title:String)=title.isNotBlank()&&!scheduleWords.containsMatchIn(title)&&!extraWords.containsMatchIn(title)
        monthDay.matchEntire(text)?.let{match->
            val title=match.groupValues[1].trim()
            val day=match.groupValues[2].toIntOrNull()?.takeIf{it in 1..31}?:return null
            if(!allowed(title))return null
            // Use a real month with the requested day as the anchor, never clamp the permanent rule.
            val month=YearMonth.from(today)
            var anchorMonth=month
            repeat(2){if(day>anchorMonth.lengthOfMonth())anchorMonth=anchorMonth.minusMonths(1)}
            val anchor=anchorMonth.atDay(day)
            val rule=Rule(Mode.MONTH_DAY,anchor,1,UnitOfTime.MONTH)
            val next=Schedule.fixedAfter(rule,today.minusDays(1))
            if(anchor !in DataBounds.earliest..DataBounds.latest||next !in DataBounds.earliest..DataBounds.latest)return null
            return QuickTaskSuggestion(title,rule,"Каждое $day-е число",next)
        }
        val match=extended.matchEntire(text)?:return null
        val title=match.groupValues[1].trim()
        if(!allowed(title))return null
        val count=(match.groupValues[3].toIntOrNull()?:words[match.groupValues[3].lowercase()])?.takeIf{it in 1..3650}?:return null
        val unit=when(match.groupValues[4].lowercase()){
            "день","дня","дней"->UnitOfTime.DAY
            "неделю","недели","недель"->UnitOfTime.WEEK
            "месяц","месяца","месяцев"->UnitOfTime.MONTH
            else->UnitOfTime.YEAR
        }
        val once=match.groupValues[2].equals("через",true)
        val date=if(!once)today else when(unit){UnitOfTime.DAY->today.plusDays(count.toLong());UnitOfTime.WEEK->today.plusWeeks(count.toLong());UnitOfTime.MONTH->today.plusMonths(count.toLong());UnitOfTime.YEAR->today.plusYears(count.toLong())}
        if(date !in DataBounds.earliest..DataBounds.latest)return null
        val rule=if(once)Rule(Mode.ONCE,date) else Rule(Mode.RELATIVE,today,count,unit)
        return QuickTaskSuggestion(title,rule,if(once)"Один раз: "+date else "Повторение: "+match.groupValues[3]+" "+match.groupValues[4])
    }
    fun parse(input:String,today:LocalDate):QuickTaskSuggestion? {
        val text=input.trim()
        if(text.length>200||today !in DataBounds.earliest..DataBounds.latest)return null
        val numeric=interval.matchEntire(text)
        val title:String
        val rule:Rule
        val caption:String
        if(numeric!=null){
            title=numeric.groupValues[1].trim()
            val count=numeric.groupValues[2].toIntOrNull()?.takeIf{it in 1..3650}?:return null
            val unit=when(numeric.groupValues[3].lowercase()){
                "день","дня","дней"->UnitOfTime.DAY
                "неделю","недели","недель"->UnitOfTime.WEEK
                "месяц","месяца","месяцев"->UnitOfTime.MONTH
                else->UnitOfTime.YEAR
            }
            rule=Rule(Mode.RELATIVE,today,count,unit)
            caption="Повторение: "+numeric.groupValues[2]+" "+numeric.groupValues[3]
        }else{
            val match=simple.matchEntire(text)?:return extendedRule(text,today)
            title=match.groupValues[1].trim()
            val suffix=match.groupValues[2].lowercase()
            val mode=if(suffix=="сегодня"||suffix=="завтра")Mode.ONCE else Mode.RELATIVE
            val date=if(suffix=="завтра")today.plusDays(1)else today
            val unit=when(suffix){"каждую неделю","раз в неделю"->UnitOfTime.WEEK;"каждый месяц","раз в месяц"->UnitOfTime.MONTH;"каждый год","раз в год"->UnitOfTime.YEAR;else->UnitOfTime.DAY}
            rule=Rule(mode,date,1,unit)
            caption=suffix.replaceFirstChar{it.titlecase()}
        }
        if(title.isBlank()||rule.anchor !in DataBounds.earliest..DataBounds.latest)return null
        // Reject stacked instructions instead of guessing which schedule the user intended.
        if(scheduleWords.containsMatchIn(title)||extraWords.containsMatchIn(title))return null
        return QuickTaskSuggestion(title,rule,caption)
    }
}
