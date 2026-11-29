package ru.epbloger.zaranee.widgets

import android.app.PendingIntent
import android.app.Application
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import ru.epbloger.zaranee.DatabaseHolder
import ru.epbloger.zaranee.MainActivity
import ru.epbloger.zaranee.R
import ru.epbloger.zaranee.domain.TaskProgress
import ru.epbloger.zaranee.data.goalProgress
import ru.epbloger.zaranee.domain.TaskWidgetText
import ru.epbloger.zaranee.notifications.Reminders
import ru.epbloger.zaranee.security.LockStore
import java.time.LocalDate

internal object TaskWidgetController {
    private fun prefs(c:Context)=c.getSharedPreferences("selected_task_widgets",Context.MODE_PRIVATE)
    private fun ids(c:Context)=AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c,TaskWidget::class.java))
    fun valid(c:Context,id:Int):Boolean=id!=AppWidgetManager.INVALID_APPWIDGET_ID&&
        AppWidgetManager.getInstance(c).getAppWidgetInfo(id)?.provider==ComponentName(c,TaskWidget::class.java)
    fun select(c:Context,id:Int,taskId:String):Boolean=valid(c,id)&&!LockStore.enabled(c)&&prefs(c).edit().putString(id.toString(),taskId).commit()
    fun remove(c:Context,ids:IntArray){val edit=prefs(c).edit();ids.forEach{edit.remove(it.toString())};edit.apply()}
    internal fun view(c:Context,id:Int,display:TaskWidgetText.Display)=RemoteViews(c.packageName,R.layout.task_widget).apply{
        val open=PendingIntent.getActivity(c,0,Intent(c,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        setOnClickPendingIntent(R.id.selected_widget_open,open)
        setTextViewText(R.id.selected_widget_title,display.title)
        setTextViewText(R.id.selected_widget_detail,display.detail)
        setViewVisibility(R.id.selected_widget_choose,if(display.choose)View.VISIBLE else View.GONE)
        val configure=Intent(c,TaskWidgetConfiguration::class.java).setData(Uri.Builder().scheme("zaranee").authority("task-widget").appendPath(id.toString()).build()).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id)
        setOnClickPendingIntent(R.id.selected_widget_choose,PendingIntent.getActivity(c,id,configure,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
    }
    fun redact(c:Context){
        val manager=AppWidgetManager.getInstance(c)
        val locked=LockStore.enabled(c)
        val display=if(locked)TaskWidgetText.render(true,null,LocalDate.now())else TaskWidgetText.Display("ЗАРАНЕЕ.","Обновляем срок",false)
        ids(c).forEach{id->manager.updateAppWidget(id,view(c,id,display))}
    }
    /** Called under the same data lock as the summary widget and protection changes. */
    suspend fun updateLocked(c:Context){
        val widgets=ids(c)
        if(widgets.isEmpty())return
        if(LockStore.enabled(c)){redact(c);return}
        val dao=DatabaseHolder.get(c.applicationContext as Application).tasks()
        val manager=AppWidgetManager.getInstance(c)
        val today=LocalDate.now()
        for(id in widgets){
            val t=prefs(c).getString(id.toString(),null)?.let{dao.get(it)}
            if(t!=null&&!t.deleted&&!t.paused&&t.goalTarget!=null){
                val period=t.goalPeriod(today)
                val value=t.goalProgress(today,dao.goalMarks(t.id,period.end.toString()))
                val detail="$value из "+t.goalTarget+" "+t.goalLabel+" · до "+period.end
                manager.updateAppWidget(id,view(c,id,if(LockStore.enabled(c))TaskWidgetText.render(true,null,today) else TaskWidgetText.Display(t.title,detail,true)))
                continue
            }
            if(t!=null&&!t.deleted&&!t.paused&&t.intradayTimes!=null){
                val day=t.dailyDate(today)?:ru.epbloger.zaranee.domain.DataBounds.latest
                val slots=t.dailySlots()
                val marks=dao.intradayMarksForTask(t.id,day.toString())
                val done=marks.count{!it.skipped&&it.scheduledMinute in slots}
                val pending=slots.filter{minute->marks.none{it.scheduledMinute==minute}}
                val next=pending.firstOrNull()?.let{String.format(java.util.Locale.ROOT,"%02d:%02d",it/60,it%60)}
                val detail=if(day>today)"Следующий день: "+day else if(next==null)"Сегодня: $done из "+slots.size+" · все события отмечены" else "$done из "+slots.size+" · далее "+next
                manager.updateAppWidget(id,view(c,id,if(LockStore.enabled(c))TaskWidgetText.render(true,null,today) else TaskWidgetText.Display(t.title,detail,true)))
                continue
            }
            val item=t?.takeUnless{it.deleted}?.let{task->
                val asset=task.assetId?.let{dao.getAsset(it)}
                TaskWidgetText.Item(task.title,task.due?.let(LocalDate::parse),task.deleted,task.closed,task.paused,TaskProgress.counterRemaining(task.counterBase,task.counterStep,asset?.reading),asset?.counterUnit.orEmpty())
            }
            manager.updateAppWidget(id,view(c,id,TaskWidgetText.render(LockStore.enabled(c),item,today)))
        }
    }
}
class TaskWidget:AppWidgetProvider(){
    override fun onUpdate(context:Context,manager:AppWidgetManager,ids:IntArray){
        TaskWidgetController.redact(context)
        Reminders.refresh(context)
    }
    override fun onDeleted(context:Context,ids:IntArray){TaskWidgetController.remove(context,ids)}
    override fun onAppWidgetOptionsChanged(context:Context,manager:AppWidgetManager,id:Int,options:android.os.Bundle){Reminders.refresh(context)}
}
