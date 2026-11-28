package ru.epbloger.zaranee.domain

import java.time.LocalDate

/** Recognize explicit suffixes only. The editor never applies a suggestion automatically. */
data class QuickTaskSuggestion(val title:String,val rule:Rule,val caption:String)
object QuickTaskInput {
    private val interval=Regex("^(.+?)\\s+(?:каждые|каждый|каждую)\\s+([0-9]{1,4})\\s+(день|дня|дней|неделю|недели|недель|месяц|месяца|месяцев|год|года|лет)$",RegexOption.IGNORE_CASE)
    private val simple=Regex("^(.+?)\\s+(каждый день|каждую неделю|каждый месяц|каждый год|раз в неделю|раз в месяц|раз в год|сегодня|завтра)$",RegexOption.IGNORE_CASE)
    private val scheduleWords=Regex("(?:^|\\s)(?:каждые|каждый|каждую|сегодня|завтра|раз в)(?:\\s|$)",RegexOption.IGNORE_CASE)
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
            val match=simple.matchEntire(text)?:return null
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
        if(scheduleWords.containsMatchIn(title))return null
        return QuickTaskSuggestion(title,rule,caption)
    }
}
