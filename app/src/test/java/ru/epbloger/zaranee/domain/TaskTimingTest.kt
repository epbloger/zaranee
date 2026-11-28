package ru.epbloger.zaranee.domain

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class TaskTimingTest {
    private val today=LocalDate.of(2024,2,29)
    private val fmt:(LocalDate)->String={it.toString()}
    @Test fun dateTextHandlesLeapDayAndRussianPlural() {
        assertEquals("Сегодня",TaskTiming.dueText(today,today,fmt))
        assertEquals("Завтра",TaskTiming.dueText(today.plusDays(1),today,fmt))
        assertEquals("Просрочено на 1 день",TaskTiming.dueText(today.minusDays(1),today,fmt))
        assertEquals("Через 2 дня · 2024-03-02",TaskTiming.dueText(today.plusDays(2),today,fmt))
        assertEquals("Просрочено на 11 дней",TaskTiming.dueText(today.minusDays(11),today,fmt))
        assertEquals("21 день",TaskTiming.days(21))
        assertEquals("22 дня",TaskTiming.days(22))
        assertEquals("114 дней",TaskTiming.days(114))
        assertEquals("Последний раз: вчера",TaskTiming.lastText(today.minusDays(1),today,fmt))
        assertEquals("Последний раз: сегодня",TaskTiming.lastText(today,today,fmt))
        assertEquals("Последний раз: 2024-03-01",TaskTiming.lastText(today.plusDays(1),today,fmt))
        assertEquals("9999-12-31",TaskTiming.dueText(LocalDate.of(9999,12,31),today,fmt))
        assertEquals("Последний раз: 1900-01-01",TaskTiming.lastText(LocalDate.of(1900,1,1),today,fmt))
    }
    @Test fun latestRealCompletionIgnoresSkipsAndOrder() {
        data class Row(val id:String,val date:String,val skipped:Boolean=false)
        val rows=listOf(Row("a","2024-02-29",true),Row("a","2024-02-27"),Row("b","2024-02-25"),Row("a","2024-02-28"),Row("c","2024-02-29",true))
        val expected=mapOf("a" to "2024-02-28","b" to "2024-02-25")
        assertEquals(expected,TaskTiming.latestByTask(rows,Row::id,Row::date,Row::skipped))
        assertEquals(expected,TaskTiming.latestByTask(rows.reversed(),Row::id,Row::date,Row::skipped))
        assertTrue(TaskTiming.latestByTask(emptyList<Row>(),Row::id,Row::date,Row::skipped).isEmpty())
    }
}
