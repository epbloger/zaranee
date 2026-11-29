package ru.epbloger.zaranee.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** One task, independent occurrences identified by local date and minute of day. */
object IntradaySchedule {
    const val MAX_SLOTS = 24
    private val timePattern = Regex("[0-9]{1,2}:[0-9]{2}")
    data class Slot(val date: LocalDate, val minute: Int) {
        init { require(minute in 0..1439) }
        fun target(zone: ZoneId): Instant = date.atTime(LocalTime.of(minute / 60, minute % 60)).atZone(zone).toInstant()
    }
    enum class Status { UPCOMING, DUE, MISSED, COMPLETED, SKIPPED }
    data class Mark(val slot: Slot, val skipped: Boolean)
    data class Event(val slot: Slot, val status: Status)

    /** Store explicit, sorted, unique minutes. Reject duplicates instead of silently dropping them. */
    fun validate(minutes: List<Int>): List<Int> {
        require(minutes.size in 2..MAX_SLOTS)
        require(minutes.all { it in 0..1439 })
        require(minutes.distinct().size == minutes.size)
        return minutes.sorted()
    }
    fun parseTime(value: String): Int? {
        val text = value.trim()
        if (!timePattern.matches(text)) return null
        val (hour, minute) = text.split(':').map(String::toInt)
        return if (hour in 0..23 && minute in 0..59) hour * 60 + minute else null
    }
    fun parseTimes(values: List<String>): List<Int>? = runCatching {
        validate(values.map { requireNotNull(parseTime(it)) })
    }.getOrNull()
    fun encode(minutes: List<Int>): String = validate(minutes).joinToString(",")
    fun decode(value: String): List<Int> {
        require(value.length in 3..119)
        val minutes = value.split(',').map { requireNotNull(it.toIntOrNull()) }
        require(encode(minutes) == value)
        return minutes
    }
    /** A repeated interval inside a calendar day. The next day starts at the same local time. */
    fun everyHours(firstMinute: Int, hours: Int): List<Int> {
        require(firstMinute in 0..1439 && hours in 1..23)
        return validate(generateSequence(firstMinute) { it + hours * 60 }.takeWhile { it < 1440 }.toList())
    }
    fun nextDay(start:LocalDate,from:LocalDate,weekdays:Set<Int> = emptySet()):LocalDate? {
        require(weekdays.all{it in 1..7})
        val day=maxOf(start,from)
        return (0L..6L).asSequence().map{day.plusDays(it)}.firstOrNull{it<=DataBounds.latest&&(weekdays.isEmpty()||it.dayOfWeek.value in weekdays)}
    }
    /** A checked slot never consumes any of the other slots on the same day. */
    fun events(minutes: List<Int>, start: LocalDate, day: LocalDate, now: Instant, zone: ZoneId, marks: Collection<Mark>, weekdays:Set<Int> = emptySet()): List<Event> {
        val times = validate(minutes)
        if (nextDay(start,day,weekdays)!=day) return emptyList()
        val dayMarks = marks.filter { it.slot.date == day }.associateBy { it.slot.minute }
        require(dayMarks.size == marks.count { it.slot.date == day })
        val today = now.atZone(zone).toLocalDate()
        return times.map { minute ->
            val slot = Slot(day, minute)
            val mark = dayMarks[minute]
            Event(slot, when {
                mark != null -> if (mark.skipped) Status.SKIPPED else Status.COMPLETED
                day < today -> Status.MISSED
                slot.target(zone) <= now -> Status.DUE
                else -> Status.UPCOMING
            })
        }
    }
    /** Schedule the next unmarked occurrence; past days never produce a burst of notifications. */
    fun nextFuture(minutes: List<Int>, start: LocalDate, now: Instant, zone: ZoneId, marks: Collection<Mark>, weekdays:Set<Int> = emptySet()): Slot? {
        val today = now.atZone(zone).toLocalDate()
        val day = nextDay(start,today,weekdays)?:return null
        if (day.year !in 1900..9999) return null
        val pending = events(minutes, start, day, now, zone, marks,weekdays).filter { it.status == Status.UPCOMING }.minByOrNull { it.slot.target(zone) }
        if (pending != null) return pending.slot
        if (day == LocalDate.of(9999, 12, 31)) return null
        val next=nextDay(start,day.plusDays(1),weekdays)?:return null
        return events(minutes, start, next, now, zone, marks,weekdays).filter { it.status == Status.UPCOMING }.minByOrNull { it.slot.target(zone) }?.slot
    }
}
