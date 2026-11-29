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
import java.time.Instant
import java.time.ZoneId
import ru.epbloger.zaranee.domain.ReminderPolicy
import ru.epbloger.zaranee.domain.IntradaySchedule
import ru.epbloger.zaranee.domain.IntradaySnooze
import ru.epbloger.zaranee.data.Task
import ru.epbloger.zaranee.domain.CounterAlertPolicy
import ru.epbloger.zaranee.domain.AlarmTiming
import ru.epbloger.zaranee.domain.VacationPolicy
import ru.epbloger.zaranee.domain.ReminderStages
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
    private const val COUNTER_ID=904
    private const val INTRADAY_ID=905
    private const val SNOOZED_ID=906
    internal const val PERSONAL_ALARM="ru.epbloger.zaranee.PERSONAL_ALARM"
    private val deliveryLock=Mutex()
    private val dailyLock=Mutex()
    private fun prefs(c:Context)=c.getSharedPreferences("reminders",Context.MODE_PRIVATE)
    fun enabled(c:Context)=prefs(c).getBoolean("enabled",true)
    fun vacationUntil(c:Context):LocalDate?=prefs(c).getString("vacation_until",null)?.let{runCatching{LocalDate.parse(it)}.getOrNull()}
    suspend fun setVacationUntil(c:Context,until:LocalDate?)=deliveryLock.withLock{dailyLock.withLock{
        require(until==null||until>=LocalDate.now())
        val edit=prefs(c).edit()
        if(until==null)edit.remove("vacation_until") else edit.putString("vacation_until",until.toString())
        require(edit.commit())
        schedule(c)
    }}
    fun dailyMinute(c:Context)=prefs(c).getInt("daily_minute",540).takeIf{it in 0..1439}?:540
    suspend fun setDailyMinute(c:Context,minute:Int)=dailyLock.withLock{
        require(minute in 0..1439)
        require(prefs(c).edit().putInt("daily_minute",minute).commit())
        schedule(c)
    }
    fun exactAllowed(c:Context)=Build.VERSION.SDK_INT<31||c.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    fun requestExact(c:Context):Boolean{
        if(Build.VERSION.SDK_INT<31||exactAllowed(c))return true
        return runCatching{c.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+c.packageName)));true}.getOrDefault(false)
    }
    private fun setAlarm(c:Context,whenAt:Instant,operation:PendingIntent){
        val am=c.getSystemService(AlarmManager::class.java)
        if(exactAllowed(c)){
            try{am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,whenAt.toEpochMilli(),operation);return}
            catch(_:SecurityException){/* Permission may change between check and scheduling. */}
        }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,whenAt.toEpochMilli(),operation)
    }
    private fun personalAlarm(c:Context)=PendingIntent.getBroadcast(c,PERSONAL_ID,Intent(c,DailyReceiver::class.java).setAction(PERSONAL_ALARM),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    private fun schedulePersonal(c:Context,target:Instant?){
        val operation=personalAlarm(c)
        if(target==null)c.getSystemService(AlarmManager::class.java).cancel(operation)
        else setAlarm(c,target,operation)
    }
    fun hideDetails(c:Context)=LockStore.enabled(c)||prefs(c).getBoolean("private",false)
    fun epoch(c:Context)=prefs(c).getLong("epoch",0)
    fun protectionChanged(c:Context){val nm=c.getSystemService(NotificationManager::class.java);nm.cancel(ID);nm.activeNotifications.filter{it.id==PERSONAL_ID||it.id==COUNTER_ID||it.id==INTRADAY_ID||it.id==SNOOZED_ID}.forEach{nm.cancel(it.tag,it.id)};WidgetController.redact(c);refresh(c)}
    suspend fun <T> replaceData(c:Context,block:suspend ()->T):T=deliveryLock.withLock{dailyLock.withLock{
        val p=prefs(c);val edit=p.edit().putLong("epoch",epoch(c)+1).remove("last");p.all.keys.filter{it.startsWith("sent:")||it.startsWith("snooze:")||it.startsWith("counter_sent:")||it.startsWith("intraday_sent:")||it.startsWith("intraday_snooze:")||it.startsWith("intraday_snoozed:")}.forEach{edit.remove(it)};require(edit.commit());protectionChanged(c);block()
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
        setAlarm(c,AlarmTiming.nextDaily(ZonedDateTime.now(),dailyMinute(c)),alarm(c))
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
        if(!AlarmTiming.dailyReady(now,dailyMinute(c)))return@withLock
        val today=now.toLocalDate().toString()
        val manager=c.getSystemService(NotificationManager::class.java)
        val sent=prefs(c).getString("last",null)==today
        val active=manager.activeNotifications.firstOrNull{it.id==ID&&it.tag==null}
        val vacation=vacationUntil(c)
        val tasks=DatabaseHolder.get(c.applicationContext as Application).tasks().dueTasks(today).filter{VacationPolicy.allows(vacation,now.toLocalDate(),it.strictDeadline,it.priority)}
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
        dao.rolloverIntraday(LocalDate.now())
        val allTasks=dao.individualReminderTasks().filter{!it.specialSchedule()}
        val dailyTasks=dao.activeIntradayTasks().filter{it.reminderMinute!=null}
        val now=Instant.now()
        val zone=ZoneId.systemDefault()
        val vacation=vacationUntil(c)
        val tasks=allTasks.filter{VacationPolicy.allows(vacation,now.atZone(zone).toLocalDate(),it.strictDeadline,it.priority)}
        val keys=tasks.associateBy{it.id}
        val allKeys=allTasks.map{it.id}.toSet()
        val permitted=access(c).personalAllowed
        val visible=manager.activeNotifications.filter{it.id==PERSONAL_ID}.associateBy{it.tag}
        for((tag,_) in visible){if(tag !in keys||!permitted)manager.cancel(tag,PERSONAL_ID)}
        for(key in p.all.keys.filter{it.startsWith("sent:")||it.startsWith("snooze:")}){
            if(key.substringAfter(':') !in allKeys)p.edit().remove(key).apply()
        }
        val dailyKeys=dailyTasks.map{it.id}.toSet()
        val today=now.atZone(zone).toLocalDate()
        val permittedDaily=dailyTasks.filter{VacationPolicy.allows(vacation,today,it.strictDeadline,it.priority)}
        val dailyVisible=manager.activeNotifications.filter{it.id==INTRADAY_ID}.associateBy{it.tag}
        val allowedDailyIds=permittedDaily.map{it.id}.toSet()
        for(tag in dailyVisible.keys)if(tag !in allowedDailyIds||!permitted)manager.cancel(tag,INTRADAY_ID)
        for(key in p.all.keys.filter{it.startsWith("intraday_sent:")})if(key.substringAfter(':') !in dailyKeys)p.edit().remove(key).apply()
        val allDaily=dailyTasks.associateBy{it.id}
        val snoozes=p.all.entries.filter{it.key.startsWith("intraday_snooze:")}.mapNotNull{(key,value)->
            val slot=IntradaySnooze.parseKey(key.removePrefix("intraday_snooze:"))
            val target=(value as? Long)?.let{runCatching{Instant.ofEpochMilli(it)}.getOrNull()}
            val t=slot?.let{allDaily[it.taskId]}
            if(slot==null||target==null||slot.day!=today||t==null||t.dailyDate(today)!=today||slot.minute !in t.dailySlots()){
                p.edit().remove(key).remove(key.replaceFirst("intraday_snooze:","intraday_snoozed:")).apply();null
            }else slot to target
        }.toMap()
        val snoozesByTask=snoozes.entries.groupBy{it.key.taskId}
        val snoozeVisible=manager.activeNotifications.filter{it.id==SNOOZED_ID}.associateBy{it.tag}
        for(tag in snoozeVisible.keys){
            val slot=tag?.let(IntradaySnooze::parseKey)
            if(!permitted||slot==null||slot !in snoozes||slot.taskId !in allowedDailyIds)manager.cancel(tag,SNOOZED_ID)
        }
        if(!permitted){schedulePersonal(c,null);return@withLock}
        var next:Instant?=vacation?.takeIf{VacationPolicy.active(it,now.atZone(zone).toLocalDate())&&tasks.size<allTasks.size}?.plusDays(1)?.atStartOfDay(zone)?.toInstant()
        for(t in tasks){
            val due=LocalDate.parse(requireNotNull(t.due))
            val minute=requireNotNull(t.reminderMinute)
            val sent=p.getString("sent:"+t.id,null)
            val timeline=ReminderStages.timeline(t.occurrence,due,minute,t.reminderLeadDays,t.reminderExtraDays,now,zone,sent)
            timeline.next?.let{next=AlarmTiming.earlierFuture(next,it,now)}
            val stage=timeline.current
            if(stage==null||timeline.laterSent){manager.cancel(t.id,PERSONAL_ID);continue}
            val token=stage.token
            val snooze=readSnooze(p,t.id,token)
            val target=AlarmTiming.personalTarget(due,minute,stage.lead,zone,snooze)
            if(target>now){next=AlarmTiming.earlierFuture(next,target,now);manager.cancel(t.id,PERSONAL_ID);continue}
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
        // Each local time has its own identity. Late wake-ups deliver the newest pending
        // elapsed slot rather than flooding the notification shade with old reminders.
        val dayMarks=dao.intradayMarks(today.toString()).groupBy{it.taskId}
        if(vacation!=null&&VacationPolicy.active(vacation,today)&&permittedDaily.size<dailyTasks.size){
            next=AlarmTiming.earlierFuture(next,vacation.plusDays(1).atStartOfDay(zone).toInstant(),now)
        }
        for(t in permittedDaily){
            if(dao.get(t.id)?.revision!=t.revision)continue
            val start=LocalDate.parse(t.anchor)
            val marks=dayMarks[t.id].orEmpty().mapNotNull{c->c.scheduledMinute?.let{IntradaySchedule.Mark(IntradaySchedule.Slot(today,it),c.skipped)}}
            val slots=t.dailySlots()
            IntradaySchedule.nextFuture(slots,start,now,zone,marks,t.selectedDays())?.let{next=AlarmTiming.earlierFuture(next,it.target(zone),now)}
            val pendingSnoozes=snoozesByTask[t.id].orEmpty().associate{it.key to it.value}
            for((slot,target) in pendingSnoozes){
                val key=IntradaySnooze.key(slot)
                if(marks.any{it.slot.minute==slot.minute}){
                    p.edit().remove("intraday_snooze:"+key).remove("intraday_snoozed:"+key).apply()
                    manager.cancel(key,SNOOZED_ID)
                    continue
                }
                if(target>now){next=AlarmTiming.earlierFuture(next,target,now);manager.cancel(key,SNOOZED_ID);continue}
                val delivery=IntradaySnooze.delivery(slot,target)
                val previous=p.getString("intraday_snoozed:"+key,null)==delivery
                val visibleSlot=snoozeVisible[key]
                if(previous&&(visibleSlot==null||visibleSlot.notification.extras.getLong("zaranee_revision",-1L)==t.revision))continue
                if(postIntraday(c,t,slot.minute,delivery,key,SNOOZED_ID,previous))p.edit().putString("intraday_snoozed:"+key,delivery).apply()
            }
            val due=IntradaySchedule.events(slots,start,today,now,zone,marks,t.selectedDays()).filter{it.status==IntradaySchedule.Status.DUE&&IntradaySnooze.Event(t.id,today,it.slot.minute) !in pendingSnoozes}.maxWithOrNull(compareBy<IntradaySchedule.Event>{it.slot.target(zone)}.thenBy{it.slot.minute})
            val keyName="intraday_sent:"+t.id
            val sent=p.getString(keyName,null)
            if(due==null){manager.cancel(t.id,INTRADAY_ID);continue}
            val minute=due.slot.minute
            val token=today.toString()+":"+minute
            val sentDay=sent?.substringBefore(':')
            val sentMinute=sent?.substringAfter(':')?.toIntOrNull()
            val sentSlot=if(sentDay==today.toString()&&sentMinute!=null&&sentMinute in slots)IntradaySchedule.Slot(today,sentMinute)else null
            val previouslySent=sent==token
            if(sentSlot!=null&&sentSlot.minute!=minute&&(sentSlot.target(zone)>due.slot.target(zone)||sentSlot.target(zone)==due.slot.target(zone)&&sentSlot.minute>minute)){
                manager.cancel(t.id,INTRADAY_ID)
                continue
            }
            if(previouslySent&&(dailyVisible[t.id]==null||dailyVisible[t.id]?.notification?.extras?.getLong("zaranee_revision",-1L)==t.revision))continue
            if(postIntraday(c,t,minute,token,t.id,INTRADAY_ID,previouslySent))p.edit().putString(keyName,token).apply()
        }
        schedulePersonal(c,next)
    }
    private fun postIntraday(c:Context,t:Task,minute:Int,token:String,tag:String,id:Int,previous:Boolean):Boolean{
        val private=hideDetails(c)
        val open=PendingIntent.getActivity(c,0,Intent(c,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val time=String.format(java.util.Locale.ROOT,"%02d:%02d",minute/60,minute%60)
        val extras=android.os.Bundle().apply{putLong("zaranee_revision",t.revision)}
        val builder=NotificationCompat.Builder(c,PERSONAL).setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(if(private)"Пора заняться делом" else t.title)
            .setContentText(if(private)"Открой приложение" else "Время выполнения: "+time)
            .setContentIntent(open).setAutoCancel(true).setOnlyAlertOnce(previous).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).addExtras(extras)
        if(!private){
            builder.addAction(0,"Выполнено",personalAction(c,t.id,t.revision,"intraday-complete",token))
            val intent=Intent(c,ReminderSnoozeActivity::class.java).setData(Uri.Builder().scheme("zaranee").authority("snooze").appendPath(t.id).appendPath(t.revision.toString()).appendPath(epoch(c).toString()).appendPath(token).build()).putExtra("id",t.id).putExtra("revision",t.revision).putExtra("epoch",epoch(c)).putExtra("delivery",token)
            builder.addAction(0,"Отложить",PendingIntent.getActivity(c,0,intent,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        }
        return try{c.getSystemService(NotificationManager::class.java).notify(tag,id,builder.build());true}catch(_:SecurityException){false}
    }
    /** Separate read-only notification, one per reached service interval. */
    internal suspend fun counter(c:Context)=deliveryLock.withLock{
        val dao=DatabaseHolder.get(c.applicationContext as Application).tasks()
        val p=prefs(c);val manager=c.getSystemService(NotificationManager::class.java)
        val now=Instant.now();val zone=ZoneId.systemDefault();val today=now.atZone(zone).toLocalDate()
        val all=dao.counterReminderTasks()
        val eligible=all.filter{VacationPolicy.allows(vacationUntil(c),today,it.strictDeadline,it.priority)}
        val ids=eligible.map{it.id}.toSet()
        val allowed=access(c).personalAllowed
        manager.activeNotifications.filter{it.id==COUNTER_ID&&(it.tag !in ids||!allowed)}.forEach{manager.cancel(it.tag,COUNTER_ID)}
        // A completed/changed interval has a new key. Retain suppression for paused/vacation tasks.
        for(t in eligible){
            val base=t.counterBase?:continue;val step=t.counterStep?:continue
            val key=CounterAlertPolicy.key(t.occurrence,base,step)
            val date=t.due?.let(LocalDate::parse)
            val calendarReady=date!=null&&t.reminderMinute!=null&&ReminderStages.timeline(t.occurrence,date,t.reminderMinute,t.reminderLeadDays,t.reminderExtraDays,now,zone,p.getString("sent:"+t.id,null)).current!=null
            if(calendarReady){manager.cancel(t.id,COUNTER_ID);continue}
            if(!CounterAlertPolicy.shouldDeliver(key,p.getString("counter_sent:"+t.id,null),calendarReady,allowed))continue
            if(dao.get(t.id)?.revision!=t.revision)continue
            val private=hideDetails(c)
            val open=PendingIntent.getActivity(c,0,Intent(c,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val notification=NotificationCompat.Builder(c,PERSONAL).setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle(if(private)"Пора заняться делом" else t.title)
                .setContentText(if(private)"Открой приложение" else "Достигнут срок обслуживания по счётчику")
                .setContentIntent(open).setAutoCancel(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).build()
            try{manager.notify(t.id,COUNTER_ID,notification);p.edit().putString("counter_sent:"+t.id,key).apply()}catch(_:SecurityException){}
        }
    }
    internal suspend fun action(c:Context,id:String,revision:Long,action:String?,expectedEpoch:Long,expectedDelivery:String?):Boolean{
        var applied=false
        guardedAction(c,expectedEpoch){
        val dao=DatabaseHolder.get(c.applicationContext as Application).tasks()
        val task=dao.get(id)?:return@guardedAction
        if(task.revision!=revision||task.deleted||task.closed||task.paused||task.reminderMinute==null||hideDetails(c))return@guardedAction
        if(!VacationPolicy.allows(vacationUntil(c),LocalDate.now(),task.strictDeadline,task.priority))return@guardedAction
        val p=prefs(c)
        if(task.intradayTimes!=null){
            val delivery=expectedDelivery?:return@guardedAction
            val day=LocalDate.now()
            val slot=IntradaySnooze.eventFromDelivery(id,delivery)?:return@guardedAction
            if(slot.day!=day||task.dailyDate(day)!=day||slot.minute !in task.dailySlots()||IntradaySchedule.Slot(day,slot.minute).target(ZoneId.systemDefault())>Instant.now())return@guardedAction
            val key=IntradaySnooze.key(slot)
            val snoozeKey="intraday_snooze:"+key
            val sentKey="intraday_snoozed:"+key
            val isSnoozed=p.contains(snoozeKey)
            val valid=if(isSnoozed)delivery==p.getString(sentKey,null)&&Instant.ofEpochMilli(p.getLong(snoozeKey,0L))<=Instant.now()&&delivery==IntradaySnooze.delivery(slot,Instant.ofEpochMilli(p.getLong(snoozeKey,0L))) else delivery==p.getString("intraday_sent:"+id,null)&&delivery==IntradaySnooze.delivery(slot,null)
            if(!valid||dao.intradayMarksForTask(id,day.toString()).any{it.scheduledMinute==slot.minute})return@guardedAction
            when {
                action=="intraday-complete"->{
                    if(dao.markIntraday(id,revision,day,slot.minute)==null)return@guardedAction
                    p.edit().remove(snoozeKey).remove(sentKey).apply()
                }
                action?.startsWith("intraday-snooze:")==true->{
                    val minutes=action.substringAfter(':').toIntOrNull()?:return@guardedAction
                    val target=IntradaySnooze.target(slot,Instant.now(),ZoneId.systemDefault(),minutes)?:return@guardedAction
                    if(!p.edit().putLong(snoozeKey,target.toEpochMilli()).remove(sentKey).commit())return@guardedAction
                }
                else->return@guardedAction
            }
            val manager=c.getSystemService(NotificationManager::class.java)
            if(isSnoozed)manager.cancel(key,SNOOZED_ID)else manager.cancel(id,INTRADAY_ID)
            applied=true
            refresh(c)
            return@guardedAction
        }
        if(task.goalTarget!=null)return@guardedAction
        val due=task.due?.let(LocalDate::parse)?:return@guardedAction
        val now=Instant.now()
        val timeline=ReminderStages.timeline(task.occurrence,due,requireNotNull(task.reminderMinute),task.reminderLeadDays,task.reminderExtraDays,now,ZoneId.systemDefault(),p.getString("sent:"+id,null))
        val stage=timeline.current?:return@guardedAction
        if(timeline.laterSent)return@guardedAction
        val token=stage.token
        val snooze=readSnooze(p,id,token)
        if(snooze!=null&&snooze>now)return@guardedAction
        val current=ReminderPolicy.deliveryKey(token,snooze)
        if(!ReminderPolicy.canAct(expectedDelivery,p.getString("sent:"+id,null),current))return@guardedAction
        when(action){
            "complete"->{if(dao.complete(id,revision,LocalDate.now())==null)return@guardedAction}
            "snooze"->{p.edit().putString("snooze:"+id,ReminderPolicy.deliveryKey(token,ReminderPolicy.snooze(Instant.now()))).apply()}
            else->return@guardedAction
        }
        c.getSystemService(NotificationManager::class.java).cancel(id,PERSONAL_ID)
        applied=true
        refresh(c)
        }
        return applied
    }

}
class DailyReceiver:BroadcastReceiver(){
    override fun onReceive(context:Context,intent:Intent){
        val personal=intent.action==Reminders.PERSONAL_ALARM
        if(!personal)Reminders.schedule(context)
        val pending=goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try{
                if(personal){Reminders.personal(context);Reminders.refresh(context)}
                else Reminders.deliver(context)
            }catch(e:CancellationException){throw e}catch(_:Exception){Reminders.refresh(context)}finally{pending.finish()}
        }
    }
}
class RescheduleReceiver:BroadcastReceiver(){
    override fun onReceive(context:Context,intent:Intent){
        when(intent.action){
            Intent.ACTION_BOOT_COMPLETED,Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED->Reminders.schedule(context)
            else->Unit
        }
    }
}

class ReminderWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params){
    override suspend fun doWork():Result=try{
        Reminders.personal(applicationContext)
        Reminders.counter(applicationContext)
        WidgetController.update(applicationContext)
        Reminders.deliver(applicationContext)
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
