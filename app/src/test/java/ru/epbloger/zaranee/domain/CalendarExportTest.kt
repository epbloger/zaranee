package ru.epbloger.zaranee.domain

import org.junit.Test
import org.junit.Assert.*
import java.io.StringWriter
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

class CalendarExportTest {
    private val now=Instant.parse("2026-11-28T12:30:00Z")
    private fun write(rows:List<CalendarExportRow>)=StringWriter().also{assertEquals(rows.size,CalendarExport.write(it,rows,now))}.toString()
    @Test fun foldsUtf8AndEscapesTextWithoutCreatingExtraEvents(){
        for(year in 1900..2100)for(month in 1..12){
            val day=YearMonth.of(year,month).atEndOfMonth()
            val title="Проверка, тест; \\\r\nEND:VEVENT "+"😀Ё".repeat(40)
            val raw=write(listOf(CalendarExportRow("id",title,day)))
            assertTrue(raw.split("\r\n").all{it.toByteArray(Charsets.UTF_8).size<=75})
            val plain=raw.replace("\r\n ","")
            assertTrue(plain.contains("SUMMARY:Проверка\\, тест\\; \\\\\\nEND:VEVENT "+"😀Ё".repeat(40)))
            assertTrue(plain.contains("DTSTART;VALUE=DATE:"+day.toString().replace("-","")))
            assertTrue(plain.contains("DTSTAMP:20261128T123000Z"))
            assertEquals(1,plain.split("\r\n").count{it=="END:VEVENT"})
        }
    }
    @Test fun stableIdentifiersAndInvalidInput(){
        val a=CalendarExportRow("a","A",LocalDate.of(9999,12,31))
        val b=a.copy(id="b")
        fun uid(raw:String)=raw.replace("\r\n ","").lines().filter{it.startsWith("UID:")}
        assertEquals(uid(write(listOf(a))),uid(write(listOf(a.copy(title="B")))))
        assertEquals(2,uid(write(listOf(a,b))).distinct().size)
        assertTrue(runCatching{write(listOf(a,a))}.isFailure)
        assertTrue(runCatching{write(listOf(a.copy(title="")))}.isFailure)
        assertTrue(runCatching{write(listOf(a.copy(due=LocalDate.of(1899,12,31))))}.isFailure)
        val rows=(0 until 10000).map{a.copy(id="id-"+it)}
        assertEquals(10000,write(rows).split("\r\n").count{it=="BEGIN:VEVENT"})
    }
    @Test fun sameTaskExportsIndependentTimesWithoutDuplicateEventIds(){
        val d=LocalDate.of(2026,11,29)
        val a=CalendarExportRow("task","Проверка",d,480)
        val b=a.copy(minute=840)
        val raw=write(listOf(a,b)).replace("\r\n ","")
        assertTrue(raw.contains("DTSTART:20261129T080000"))
        assertTrue(raw.contains("DTSTART:20261129T140000"))
        assertEquals(2,raw.lines().filter{it.startsWith("UID:")}.distinct().size)
        assertTrue(runCatching{write(listOf(a,a))}.isFailure)
        assertTrue(runCatching{write(listOf(a.copy(minute=1440)))}.isFailure)
    }

}
