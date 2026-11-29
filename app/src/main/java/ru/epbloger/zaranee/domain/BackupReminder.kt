package ru.epbloger.zaranee.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** A passive reminder, based on a verified external export, never an internal recovery file. */
data class BackupReminder(
    val firstSeen:LocalDate?=null,
    val lastVerified:LocalDate?=null,
    val postponedOn:LocalDate?=null
){
    fun observeData(today:LocalDate):BackupReminder = if(firstSeen==null)copy(firstSeen=today)else this
    fun verified(today:LocalDate):BackupReminder = copy(firstSeen=firstSeen?:today,lastVerified=today,postponedOn=null)
    fun postpone(today:LocalDate):BackupReminder = copy(postponedOn=today)
    fun due(today:LocalDate,hasData:Boolean):Boolean {
        if(!hasData)return false
        val anchor=lastVerified?:firstSeen?:return false
        val elapsed=ChronoUnit.DAYS.between(anchor,today)
        if(elapsed in 0L..29L)return false
        val postponedDays=postponedOn?.let{ChronoUnit.DAYS.between(it,today)}
        return postponedDays==null||postponedDays !in 0L..6L
    }
}
