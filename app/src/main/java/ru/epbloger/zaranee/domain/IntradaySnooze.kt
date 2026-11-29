package ru.epbloger.zaranee.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Local occurrence keys are unambiguous even for imported IDs containing delimiters. */
object IntradaySnooze {
    data class Event(val taskId:String,val day:LocalDate,val minute:Int)
    fun key(event:Event):String=event.taskId.length.toString()+":"+event.taskId+":"+event.day+":"+event.minute
    fun parseKey(value:String):Event?=runCatching{
        val split=value.indexOf(':')
        val size=value.substring(0,split).toInt()
        require(size in 1..128)
        val start=split+1
        val id=value.substring(start,start+size)
        require(value[start+size]==':')
        val rest=value.substring(start+size+1).split(':')
        require(rest.size==2)
        val e=Event(id,DataBounds.parse(rest[0]),rest[1].toInt())
        require(e.minute in 0..1439&&key(e)==value)
        e
    }.getOrNull()
    fun delivery(event:Event,target:Instant?):String=event.day.toString()+":"+event.minute+(target?.let{"|"+it.toEpochMilli()}?:"")
    fun eventFromDelivery(id:String,value:String):Event?=runCatching{
        val parts=value.substringBefore('|').split(':')
        require(parts.size==2&&id.isNotBlank()&&id.length<=128)
        Event(id,DataBounds.parse(parts[0]),parts[1].toInt().also{require(it in 0..1439)})
    }.getOrNull()
    fun target(event:Event,now:Instant,zone:ZoneId,minutes:Int):Instant?{
        if(minutes !in listOf(10,30,60)||event.day!=now.atZone(zone).toLocalDate())return null
        return now.plusSeconds(minutes*60L).takeIf{it.atZone(zone).toLocalDate()==event.day}
    }
}
