package ru.epbloger.zaranee.notifications

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.*
import ru.epbloger.zaranee.DatabaseHolder
import ru.epbloger.zaranee.MainActivity
import java.time.LocalDate
import java.time.ZonedDateTime

object Reminders {
    private const val CHANNEL="daily"
    private const val ID=901
    private fun prefs(c:Context)=c.getSharedPreferences("reminders",Context.MODE_PRIVATE)
    fun enabled(c:Context)=prefs(c).getBoolean("enabled",true)
    fun allowed(c:Context):Boolean {
        val manager=c.getSystemService(NotificationManager::class.java)
        return (Build.VERSION.SDK_INT<33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(c).areNotificationsEnabled() &&
            manager.getNotificationChannel(CHANNEL)?.importance!=NotificationManager.IMPORTANCE_NONE
    }
    private fun alarm(c:Context)=PendingIntent.getBroadcast(c,ID,Intent(c,DailyReceiver::class.java),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    fun schedule(c:Context) {
        val nm=c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL,"Ежедневные напоминания",NotificationManager.IMPORTANCE_DEFAULT))
        val am=c.getSystemService(AlarmManager::class.java)
        if(!enabled(c)){am.cancel(alarm(c));nm.cancel(ID);return}
        val now=ZonedDateTime.now()
        var next=now.toLocalDate().atTime(9,0).atZone(now.zone)
        if(!next.isAfter(now))next=now.toLocalDate().plusDays(1).atTime(9,0).atZone(now.zone)
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next.toInstant().toEpochMilli(),alarm(c))
    }
    fun setEnabled(c:Context,value:Boolean){prefs(c).edit().putBoolean("enabled",value).apply();schedule(c)}
    fun openSettings(c:Context){c.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,c.packageName))}
    private fun notify(c:Context,id:Int,title:String,body:String):Boolean {
        if(!allowed(c))return false
        val open=PendingIntent.getActivity(c,0,Intent(c,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n=NotificationCompat.Builder(c,CHANNEL).setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title).setContentText(body).setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open).setAutoCancel(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).build()
        return try { c.getSystemService(NotificationManager::class.java).notify(id,n);true } catch(_:SecurityException){false}
    }
    fun test(c:Context){notify(c,ID+1,"Напоминания работают","Это проверочное уведомление ЗАРАНЕЕ.")}
    suspend fun deliver(c:Context) {
        if(!enabled(c)||!allowed(c))return
        val today=LocalDate.now().toString()
        if(prefs(c).getString("last",null)==today)return
        val tasks=DatabaseHolder.get(c.applicationContext as Application).tasks().dueTasks(today)
        if(tasks.isEmpty())return
        if(notify(c,ID,"Дела на сегодня: "+tasks.size,tasks.take(5).joinToString("\n"){it.title}+(if(tasks.size>5)"\nИ ещё "+(tasks.size-5) else "")))
            prefs(c).edit().putString("last",today).apply()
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
    override fun onReceive(context:Context,intent:Intent){Reminders.schedule(context)}
}
