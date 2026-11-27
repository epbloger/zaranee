package ru.epbloger.zaranee.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.Instant
import java.time.ZoneId

object ReminderPolicy {
    fun parseTime(text:String):Int? {
        if(!Regex("[0-9]{1,2}:[0-9]{2}").matches(text.trim()))return null
        val parts=text.trim().split(":")
        val hour=parts[0].toInt();val minute=parts[1].toInt()
        return if(hour in 0..23&&minute in 0..59)hour*60+minute else null
    }
    fun target(due:LocalDate,minute:Int,leadDays:Int):LocalDateTime{
        require(minute in 0..1439&&leadDays in 0..365)
        return due.minusDays(leadDays.toLong()).atTime(LocalTime.of(minute/60,minute%60))
    }
    fun ready(due:LocalDate,minute:Int,leadDays:Int,now:LocalDateTime,snoozeUntil:LocalDateTime?=null):Boolean =
        now>=target(due,minute,leadDays)&&(snoozeUntil==null||now>=snoozeUntil)

    fun readyAt(due:LocalDate,minute:Int,leadDays:Int,now:Instant,zone:ZoneId,snoozeUntil:Instant?=null):Boolean =
        now>=target(due,minute,leadDays).atZone(zone).toInstant()&&(snoozeUntil==null||now>=snoozeUntil)
    fun identity(occurrence:Long,due:LocalDate,minute:Int,leadDays:Int):String{
        require(occurrence>=0&&minute in 0..1439&&leadDays in 0..365)
        return "$occurrence:$due:$minute:$leadDays"
    }
    fun deliveryKey(identity:String,snoozeUntil:Instant?):String=identity+"|"+(snoozeUntil?.toEpochMilli()?.toString()?:"")
    fun canAct(expected:String?,sent:String?,current:String):Boolean=expected!=null&&expected==sent&&expected==current
    fun snooze(now:Instant):Instant=now.plusSeconds(3600)
}
