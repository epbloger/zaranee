package ru.epbloger.zaranee.domain
import org.junit.Assert.*
import org.junit.Test
import java.io.StringWriter
class DocumentAndCsvTest{
    @Test fun resultRetainedUntilCorrectOwnerConsumes(){
        val queue=DocumentHandoff<String>()
        assertTrue(queue.begin("backup"));assertFalse(queue.begin("attachment"))
        queue.finish("file")
        assertNull(queue.consume("attachment"))
        assertEquals("file",queue.consume("backup")!!.value)
        assertNull(queue.consume("backup"))
        assertTrue(queue.begin("attachment"));queue.finish(null)
        assertNotNull(queue.consume("attachment"))
    }
    @Test fun csvEscapesQuotesSemicolonsNewlinesAndFormulas(){
        val out=StringWriter()
        HistoryCsv.write(out,sequenceOf(HistoryCsvRow(" =1+1","2026-11-28",null,"Выполнено","Дом; кухня","\"Фильтр\"",17,false,12345,1000,"строка\n@текст"),HistoryCsvRow("@SUM(1)","2026-11-29",null,"Пропущено","Дом",null,null,false,null,null,"\t=опасно")))
        val csv=out.toString()
        assertTrue(csv.startsWith("\uFEFF"))
        assertTrue(csv.contains("\"' =1+1\""))
        assertTrue(csv.contains("\"Дом; кухня\""))
        assertTrue(csv.contains("\"\"\"Фильтр\"\"\""))
        assertTrue(csv.contains("\"123,45\""))
        assertTrue(csv.contains("\"'@SUM(1)\""))
        assertTrue(csv.contains("\"'\t=опасно\""))
        assertTrue(csv.endsWith("\r\n"))
    }
}
