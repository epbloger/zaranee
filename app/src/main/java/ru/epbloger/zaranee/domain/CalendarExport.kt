package ru.epbloger.zaranee.domain

import java.io.Writer
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

data class CalendarExportRow(val id:String,val title:String,val due:LocalDate,val minute:Int?=null)

/** A snapshot of assigned deadlines, never speculative future completions. */
object CalendarExport {
    private val timestamp=DateTimeFormatter.ofPattern("uuuuMMdd'T'HHmmss'Z'",Locale.ROOT).withZone(ZoneOffset.UTC)
    private fun text(value:String):String=buildString{
        var i=0
        while(i<value.length){
            val c=value[i++]
            when(c){
                '\r'->{if(i<value.length&&value[i]=='\n')i++;append("\\n")}
                '\n'->append("\\n")
                '\\',',',';'->{append('\\');append(c)}
                else->if(c.code>=32&&c.code!=127)append(c)else append(' ')
            }
        }
    }
    private fun uid(id:String):String=MessageDigest.getInstance("SHA-256").digest(id.toByteArray(Charsets.UTF_8)).joinToString(""){"%02x".format(Locale.ROOT,it.toInt() and 255)}+"@zaranee.local"
    /** Fold at UTF-8 octet boundaries, including the continuation space. */
    private fun line(out:Writer,value:String){
        var bytes=0
        var offset=0
        while(offset<value.length){
            val cp=value.codePointAt(offset)
            val n=when{cp<=0x7f->1;cp<=0x7ff->2;cp<=0xffff->3;else->4}
            if(bytes+n>75){out.write("\r\n ");bytes=1}
            val end=offset+Character.charCount(cp)
            out.write(value,offset,end-offset)
            bytes+=n
            offset=end
        }
        out.write("\r\n")
    }
    fun write(out:Writer,rows:Iterable<CalendarExportRow>,created:Instant):Int{
        val seen=HashSet<String>()
        val stamp=timestamp.format(created)
        line(out,"BEGIN:VCALENDAR")
        line(out,"VERSION:2.0")
        line(out,"PRODID:-//ZARANEE//Calendar Export//RU")
        line(out,"CALSCALE:GREGORIAN")
        for(row in rows){
            require(row.id.isNotBlank()&&row.id.length<=128&&row.title.isNotBlank()&&row.title.length<=200)
            require(row.due.year in 1900..9999&&(row.minute==null||row.minute in 0..1439))
            val key=if(row.minute==null)row.id else "intraday:"+row.id.length+":"+row.id+":"+row.minute
            require(seen.add(key))
            line(out,"BEGIN:VEVENT")
            line(out,"UID:"+uid(key))
            line(out,"DTSTAMP:"+stamp)
            if(row.minute==null)line(out,"DTSTART;VALUE=DATE:"+row.due.format(DateTimeFormatter.BASIC_ISO_DATE))
            else line(out,"DTSTART:"+row.due.format(DateTimeFormatter.BASIC_ISO_DATE)+String.format(Locale.ROOT,"T%02d%02d00",row.minute/60,row.minute%60))
            line(out,"SUMMARY:"+text(row.title))
            line(out,"END:VEVENT")
        }
        line(out,"END:VCALENDAR")
        return seen.size
    }
}
