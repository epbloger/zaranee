package ru.epbloger.zaranee.domain
import java.io.Writer
import java.math.BigDecimal

data class HistoryCsvRow(val title:String,val date:String,val scheduled:String?,val status:String,val category:String,val asset:String?,val minutes:Int?,val estimated:Boolean,val costMinor:Long?,val counter:Long?,val note:String)
object HistoryCsv{
    private fun cell(value:String):String{
        val first=value.trimStart{it.isWhitespace()||it.isISOControl()||it=='\uFEFF'}.firstOrNull()
        val safe=if(first in listOf('=','+','-','@')||value.firstOrNull() in listOf('\t','\r','\n')) "'"+value else value
        return "\""+safe.replace("\"","\"\"")+"\""
    }
    fun write(writer:Writer,rows:Sequence<HistoryCsvRow>){
        writer.write("\uFEFF")
        fun line(values:List<String>){writer.write(values.joinToString(";"){cell(it)});writer.write("\r\n")}
        line(listOf("Дело","Дата","Назначенный срок","Статус","Категория","Вещь","Минуты","Тип времени","Расходы, ₽","Показание","Заметка"))
        for(r in rows)line(listOf(r.title,r.date,r.scheduled.orEmpty(),r.status,r.category,r.asset.orEmpty(),r.minutes?.toString().orEmpty(),if(r.minutes==null)"" else if(r.estimated)"Оценка" else "Факт",r.costMinor?.let{BigDecimal.valueOf(it,2).toPlainString().replace('.',',')}.orEmpty(),r.counter?.toString().orEmpty(),r.note))
    }
}
