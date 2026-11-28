package ru.epbloger.zaranee.notifications

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.*
import android.net.Uri
import java.util.concurrent.TimeUnit
import java.time.LocalDateTime
import java.time.Instant
import java.time.ZoneId
import ru.epbloger.zaranee.domain.ReminderPolicy
import ru.epbloger.zaranee.domain.NotificationAccess
import ru.epbloger.zaranee.domain.NotificationState
import ru.epbloger.zaranee.security.LockStore
import ru.epbloger.zaranee.widgets.WidgetController
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ru.epbloger.zaranee.DatabaseHolder
import ru.epbloger.zaranee.MainActivity
import java.time.LocalDate
import java.time.ZonedDateTime

object Reminders {
    private const val CHANNEL="daily"
    private const val ID=901
    private const val PERSONAL="personal"
    private const val PERSONAL_ID=903
    private val deliveryLock=Mutex()
    private val dailyLock=Mutex()
    private fun prefs(c:Context)=c.getSharedPreferences("reminders",Context.MODE_PRIVATE)
    fun enabled(c:Context)=prefs(c).getBoolean("enabled",true)
    fun hideDetails(c:Context)=LockStore.enabled(c)||prefs(c).getBoolean("private",false)
    fun epoch(c:Context)=prefs(c).getLong("epoch",0)
    fun protectionChanged(c:Context){val nm=c.getSystemService(NotificationManager::class.java);nm.cancel(ID);nm.activeNotifications.filter{it.id==PERSONAL_ID}.forEach{nm.cancel(it.tag,PERSONAL_ID)};WidgetController.redact(c);refresh(c)}
    suspend fun <T> replaceData(c:Context,block:suspend ()->T):T=deliveryLock.withLock{dailyLock.withLock{
        val p=prefs(c);val edit=p.edit().putLong("epoch",epoch(c)+1).remove("last");p.all.keys.filter{it.startsWith("sent:")||it.startsWith("snooze:")}.forEach{edit.remove(it)};require(edit.commit());protectionChanged(c);block()
    }}
    suspend fun <T> withDataLock(block:suspend ()->T):T=deliveryLock.withLock{block()}
    suspend fun changeProtection(c:Context,block:suspend ()->Boolean):Boolean=deliveryLock.withLock{dailyLock.withLock{val result=block();if(result){val p=prefs(c);p.edit().putLong("epoch",epoch(c)+1).remove("last").commit();protectionChanged(c)};result}}
    suspend fun guardedAction(c:Context,expectedEpoch:Long,block:suspend ()->Unit)=deliveryLock.withLock{if(epoch(c)==expectedEpoch&&!LockStore.enabled(c))block()}
    suspend fun setHideDetails(c:Context,value:Boolean){changeProtection(c){prefs(c).edit().putBoolean("private",value).commit()}}
    fun refresh(c:Context){WorkManager.getInstance(c.applicationContext).enqueueUniqueWork("reminder-refresh",ExistingWorkPolicy.REPLACE,OneTimeWorkRequestBuilder<ReminderWorker>().build())}
    fun access(c:Context):NotificationAccess {
        val manager=c.getSystemService(NotificationManager::class.java)
        val enabled=(Build.VERSION.SDK_INT<33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(c).areNotificationsEnabled()
        fun state(channel:String)=when(manager.getNotificationChannel(channel)?.importance){
            null->NotificationState.NOT_READY
            NotificationManager.IMPORTANCE_NONE->NotificationState.BLOCKED
            else->NotificationState.ENABLED
        }
        return NotificationAccess(enabled,state(CHANNEL),state(PERSONAL))
    }
    fun allowed(c:Context):Boolean=access(c).dailyAllowed
    private fun alarm(c:Context)=PendingIntent.getBroadcast(c,ID,Intent(c,DailyReceiver::class.java),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    fun schedule(c:Context) {
        val nm=c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL,"Ежедневные напоминания",NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(PERSONAL,"Личные напоминания",NotificationManager.IMPORTANCE_DEFAULT))
        WorkManager.getInstance(c.applicationContext).enqueueUniquePeriodicWork("reminder-periodic",ExistingPeriodicWorkPolicy.KEEP,PeriodicWorkRequestBuilder<ReminderWorker>(15,TimeUnit.MINUTES).build())
        refresh(c)
        val am=c.getSystemService(AlarmManager::class.java)
        if(!enabled(c)){am.cancel(alarm(c));nm.cancel(ID);return}
        val now=ZonedDateTime.now()
        var next=now.toLocalDate().atTime(9,0).atZone(now.zone)
        if(!next.isAfter(now))next=now.toLocalDate().plusDays(1).atTime(9,0).atZone(now.zone)
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next.toInstant().toEpochMilli(),alarm(c))
    }
    suspend fun setEnabled(c:Context,value:Boolean)=dailyLock.withLock{prefs(c).edit().putBoolean("enabled",value).apply();schedule(c)}
    fun openSettings(c:Context){c.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,c.packageName))}
    private fun notify(c:Context,id:Int,title:String,body:String,quiet:Boolean=false,channel:String=CHANNEL):Boolean {
        val access=access(c)
        if(!(if(channel==PERSONAL)access.personalAllowed else access.dailyAllowed))return false
        val open=PendingIntent.getActivity(c,0,Intent(c,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n=NotificationCompat.Builder(c,channel).setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title).setContentText(body).setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open).setAutoCancel(true).setOnlyAlertOnce(quiet).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).build()
        return try { c.getSystemService(NotificationManager::class.java).notify(id,n);true } catch(_:SecurityException){false}
    }
    fun test(c:Context,personal:Boolean):Boolean=notify(c,ID+1,"Проверка напоминаний","Это проверочное уведомление ЗАРАНЕЕ.",channel=if(personal)PERSONAL else CHANNEL)
    suspend fun deliver(c:Context)=dailyLock.withLock {
        if(!enabled(c)||!allowed(c))return@withLock
        val now=ZonedDateTime.now()
        if(now.hour<9)return@withLock
        val today=now.toLocalDate().toString()
        val manager=c.getSystemService(NotificationManager::class.java)
        val sent=prefs(c).getString("last",null)==today
        val active=manager.activeNotifications.firstOrNull{it.id==ID&&it.tag==null}
        val tasks=DatabaseHolder.get(c.applicationContext as Application).tasks().dueTasks(today)
        if(tasks.isEmpty()){manager.cancel(ID);return@withLock}
        if(sent&&active==null)return@withLock
        val private=hideDetails(c)
        val title=if(private)"Пора заняться делами" else "Дела на сегодня: "+tasks.size
        val body=if(private)"Открой приложение, чтобы посмотреть дела." else tasks.take(5).joinToString("\n"){it.title}+(if(tasks.size>5)"\nИ ещё "+(tasks.size-5) else "")
        if(sent&&active!=null&&active.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()==title&&active.notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()==body)return@withLock
        if(notify(c,ID,title,body,quiet=sent))prefs(c).edit().putString("last",today).apply()
    }
    private fun personalAction(c:Context,id:String,revision:Long,action:String,deliveryKey:String):PendingIntent{
        val intent=Intent(c,ReminderActionReceiver::class.java).setAction(action).setData(Uri.Builder().scheme("zaranee").authority("reminder").appendPath(id).appendPath(revision.toString()).appendPath(epoch(c).toString()).appendPath(action).appendPath(deliveryKey).build()).putExtra("delivery",deliveryKey).putExtra("id",id).putExtra("revision",revision).putExtra("epoch",epoch(c))
        return PendingIntent.getBroadcast(c,0,intent,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
    private fun readSnooze(p:SharedPreferences,id:String,token:String):Instant?=p.getString("snooze:"+id,null)?.split("|")?.takeIf{it.size==2&&it[0]==token}?.get(1)?.toLongOrNull()?.let{runCatching{Instant.ofEpochMilli(it)}.getOrNull()}
    internal suspend fun personal(c:Context)=deliveryLock.withLock{
        val manager=c.getSystemService(NotificationManager::class.java)
        val p=prefs(c)
        val dao=DatabaseHolder.get(c.applicationContext as Application).tasks()
        val tasks=dao.individualReminderTasks()
        val now=Instant.now()
        val zone=ZoneId.systemDefault()
        val keys=tasks.associateBy{it.id}
        val permitted=access(c).personalAllowed
        val visible=manager.activeNotifications.filter{it.id==PERSONAL_ID}.associateBy{it.tag}
        for((tag,_) in visible){if(tag !in keys||!permitted)manager.cancel(tag,PERSONAL_ID)}
        for(key in p.all.keys.filter{it.startsWith("sent:")||it.startsWith("snooze:")}){
            if(key.substringAfter(':') !in keys)p.edit().remove(key).apply()
        }
        if(!permitted)return@withLock
        for(t in tasks){
            val due=LocalDate.parse(requireNotNull(t.due))
            val minute=requireNotNull(t.reminderMinute)
            val token=ReminderPolicy.identity(t.occurrence,due,minute,t.reminderLeadDays)
            val snooze=readSnooze(p,t.id,token)
            if(!ReminderPolicy.readyAt(due,minute,t.reminderLeadDays,now,zone,snooze)){manager.cancel(t.id,PERSONAL_ID);continue}
            val private=hideDetails(c)
            val deliveryKey=ReminderPolicy.deliveryKey(token,snooze)
            val previouslySent=p.getString("sent:"+t.id,null)==deliveryKey
            val current=visible[t.id]
            if(previouslySent&&(current==null||current.notification.extras.getLong("zaranee_revision",-1)==t.revision))continue
            if(dao.get(t.id)?.revision!=t.revision)continue
            val open=PendingIntent.getActivity(c,0,Intent(c,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val extras=android.os.Bundle().apply{putLong("zaranee_revision",t.revision)}
            val notification=NotificationCompat.Builder(c,PERSONAL).setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle(if(private)"Пора заняться делом" else t.title)
                .setContentText(if(private)"Открой приложение" else "Срок: "+due.toString())
                .setContentIntent(open).setAutoCancel(true).setOnlyAlertOnce(previouslySent).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).addExtras(extras)
            if(!private){
                if(t.checklistComplete())notification.addAction(0,"Выполнено",personalAction(c,t.id,t.revision,"complete",deliveryKey))
                notification.addAction(0,"Через час",personalAction(c,t.id,t.revision,"snooze",deliveryKey))
            }
            try{manager.notify(t.id,PERSONAL_ID,notification.build());p.edit().putString("sent:"+t.id,deliveryKey).apply()}catch(_:SecurityException){}
        }
    }
    internal suspend fun action(c:Context,id:String,revision:Long,action:String?,expectedEpoch:Long,expectedDelivery:String?)=guardedAction(c,expectedEpoch){
        val dao=DatabaseHolder.get(c.applicationContext as Application).tasks()
        val task=dao.get(id)?:return@guardedAction
        if(task.revision!=revision||task.deleted||task.closed||task.paused||task.reminderMinute==null||hideDetails(c))return@guardedAction
        val due=task.due?.let(LocalDate::parse)?:return@guardedAction
        val token=ReminderPolicy.identity(task.occurrence,due,requireNotNull(task.reminderMinute),task.reminderLeadDays)
        val p=prefs(c)
        val current=ReminderPolicy.deliveryKey(token,readSnooze(p,id,token))
        if(!ReminderPolicy.canAct(expectedDelivery,p.getString("sent:"+id,null),current))return@guardedAction
        when(action){
            "complete"->{if(dao.complete(id,revision,LocalDate.now())==null)return@guardedAction}
            "snooze"->{p.edit().putString("snooze:"+id,ReminderPolicy.deliveryKey(token,ReminderPolicy.snooze(Instant.now()))).apply()}
            else->return@guardedAction
        }
        c.getSystemService(NotificationManager::class.java).cancel(id,PERSONAL_ID)
        refresh(c)
    }

}
class DailyReceiver:BroadcastReceiver(){
    override fun onReceive(context:Context,intent:Intent){
        Reminders.schedule(context)
        val pending=goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try{Reminders.deliver(context)}finally{pending.finish()}
        }
    }
}
class RescheduleReceiver:BroadcastReceiver(){
    override fun onReceive(context:Context,intent:Intent){
        when(intent.action){
            Intent.ACTION_BOOT_COMPLETED,Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,Intent.ACTION_TIMEZONE_CHANGED->Reminders.schedule(context)
            else->Unit
        }
    }
}

class ReminderWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params){
    override suspend fun doWork():Result=try{
        Reminders.personal(applicationContext)
        WidgetController.update(applicationContext)
        if(LocalDateTime.now().hour>=9)Reminders.deliver(applicationContext)
        Result.success()
    }catch(e:CancellationException){throw e}catch(e:Exception){Result.retry()}
}
class ReminderActionReceiver:BroadcastReceiver(){
    override fun onReceive(context:Context,intent:Intent){
        val id=intent.getStringExtra("id")?:return
        val revision=intent.getLongExtra("revision",-1)
        val pending=goAsync()
        CoroutineScope(Dispatchers.IO).launch{
            try{Reminders.action(context,id,revision,intent.action,intent.getLongExtra("epoch",-1),intent.getStringExtra("delivery"))}catch(e:CancellationException){throw e}catch(_:Exception){}finally{pending.finish()}
        }
    }
}
