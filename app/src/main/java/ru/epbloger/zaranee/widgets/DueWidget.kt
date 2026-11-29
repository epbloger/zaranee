package ru.epbloger.zaranee.widgets

import android.app.*
import android.appwidget.*
import android.content.*
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import kotlinx.coroutines.*
import ru.epbloger.zaranee.DatabaseHolder
import ru.epbloger.zaranee.MainActivity
import ru.epbloger.zaranee.R
import ru.epbloger.zaranee.notifications.Reminders
import ru.epbloger.zaranee.security.LockStore
import java.time.LocalDate

object WidgetController{
    const val COMPLETE="ru.epbloger.zaranee.WIDGET_COMPLETE"
    private fun ids(c:Context)=AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c,DueWidget::class.java))
    private fun view(c:Context):RemoteViews=RemoteViews(c.packageName,R.layout.due_widget).apply{
        val open=PendingIntent.getActivity(c,0,Intent(c,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        setOnClickPendingIntent(R.id.widget_open,open)
        setViewVisibility(R.id.widget_complete,View.GONE)
    }
    fun redact(c:Context){
        val rv=view(c)
        rv.setTextViewText(R.id.widget_count,"Открой приложение")
        rv.setTextViewText(R.id.widget_tasks,if(LockStore.enabled(c))"Дела скрыты PIN-кодом" else "Обновляем список дел")
        AppWidgetManager.getInstance(c).updateAppWidget(ids(c),rv)
        TaskWidgetController.redact(c)
    }
    suspend fun update(c:Context)=Reminders.withDataLock{
        TaskWidgetController.updateLocked(c)
        val widgets=ids(c);if(widgets.isEmpty())return@withDataLock
        if(LockStore.enabled(c)){redact(c);return@withDataLock}
        val dao=DatabaseHolder.get(c.applicationContext as Application).tasks()
        val rows=dao.dueTasks(LocalDate.now().toString())
        val rv=view(c)
        rv.setTextViewText(R.id.widget_count,if(rows.isEmpty())"На сегодня всё" else "Требуют внимания: "+rows.size)
        rv.setTextViewText(R.id.widget_tasks,rows.take(3).joinToString("\n"){it.title}.ifBlank{"Все актуальные дела выполнены"})
        rows.firstOrNull()?.takeIf{it.intradayTimes==null&&it.checklistComplete()}?.let{task->
            val epoch=Reminders.epoch(c)
            val intent=Intent(c,DueWidget::class.java).setAction(COMPLETE).setData(Uri.Builder().scheme("zaranee").authority("widget").appendPath(task.id).appendPath(task.revision.toString()).appendPath(epoch.toString()).build()).putExtra("id",task.id).putExtra("revision",task.revision).putExtra("epoch",epoch)
            rv.setTextViewText(R.id.widget_complete,"Выполнено: "+task.title.take(60))
            rv.setViewVisibility(R.id.widget_complete,View.VISIBLE)
            rv.setOnClickPendingIntent(R.id.widget_complete,PendingIntent.getBroadcast(c,0,intent,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        }
        if(LockStore.enabled(c))redact(c)else AppWidgetManager.getInstance(c).updateAppWidget(widgets,rv)
    }
}
class DueWidget:AppWidgetProvider(){
    override fun onUpdate(context:Context,manager:AppWidgetManager,ids:IntArray){
        WidgetController.redact(context)
        Reminders.schedule(context)
    }
    override fun onReceive(context:Context,intent:Intent){
        if(intent.action!=WidgetController.COMPLETE){super.onReceive(context,intent);return}
        val id=intent.getStringExtra("id")?:return
        val revision=intent.getLongExtra("revision",-1)
        val epoch=intent.getLongExtra("epoch",-1)
        val pending=goAsync()
        CoroutineScope(Dispatchers.IO).launch{
            try{
                Reminders.guardedAction(context,epoch){
                    val dao=DatabaseHolder.get(context.applicationContext as Application).tasks()
                    if(dao.dueTasks(LocalDate.now().toString()).any{it.id==id&&it.revision==revision&&it.intradayTimes==null})dao.complete(id,revision,LocalDate.now())
                }
                WidgetController.update(context);Reminders.refresh(context)
            }catch(e:CancellationException){throw e}catch(_:Exception){}finally{pending.finish()}
        }
    }
}
