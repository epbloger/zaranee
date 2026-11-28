package ru.epbloger.zaranee.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

object AlarmTiming {
    fun dailyTarget(date:LocalDate,minute:Int,zone:ZoneId):Instant {
        require(minute in 0..1439)
        return date.atTime(minute/60,minute%60).atZone(zone).toInstant()
    }
    fun dailyReady(now:ZonedDateTime,minute:Int):Boolean = !now.toInstant().isBefore(dailyTarget(now.toLocalDate(),minute,now.zone))
    fun nextDaily(now:ZonedDateTime,minute:Int):Instant {
        val target=dailyTarget(now.toLocalDate(),minute,now.zone)
        return if(target>now.toInstant())target else dailyTarget(now.toLocalDate().plusDays(1),minute,now.zone)
    }
    fun personalTarget(due:LocalDate,minute:Int,lead:Int,zone:ZoneId,snooze:Instant?):Instant {
        require(minute in 0..1439&&lead in 0..365)
        val base=dailyTarget(due.minusDays(lead.toLong()),minute,zone)
        return if(snooze==null)base else maxOf(base,snooze)
    }
    fun earlierFuture(previous:Instant?,candidate:Instant,now:Instant):Instant? =
        if(candidate<=now)previous else if(previous==null)candidate else minOf(previous,candidate)
}
