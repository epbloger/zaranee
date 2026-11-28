package ru.epbloger.zaranee.domain

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Presentation only: never expose a task when the app is protected. */
object TaskWidgetText {
    data class Item(val title:String,val due:LocalDate?,val deleted:Boolean,val closed:Boolean,val paused:Boolean,val remaining:Long?,val unit:String)
    data class Display(val title:String,val detail:String,val choose:Boolean)
    fun render(protected:Boolean,item:Item?,today:LocalDate):Display {
        if(protected)return Display("Дело скрыто","Открой приложение",false)
        if(item==null||item.deleted)return Display("Выбери дело","Покажем ближайший срок",true)
        val title=item.title
        if(item.closed)return Display(title,"Выполнено",true)
        if(item.paused)return Display(title,"На паузе",true)
        val date=item.due?.let{TaskTiming.dueText(it,today){d->d.format(DateTimeFormatter.ofPattern("dd.MM.uuuu",Locale.ROOT))}}
        val counter=item.remaining?.takeIf{it>=0}?.let{if(it==0L)"Пора обслужить" else "Осталось $it "+item.unit}
        return Display(title,listOfNotNull(date,counter).joinToString("\n").ifBlank{"Без срока"},true)
    }
}
