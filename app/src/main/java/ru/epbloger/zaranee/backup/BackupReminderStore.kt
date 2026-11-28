package ru.epbloger.zaranee.backup

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.*
import ru.epbloger.zaranee.domain.BackupReminder
import ru.epbloger.zaranee.domain.DataBounds
import java.time.LocalDate

internal object BackupReminderStore {
    fun prefs(context:Context):SharedPreferences=context.applicationContext.getSharedPreferences("backup_reminder",Context.MODE_PRIVATE)
    fun read(prefs:SharedPreferences):BackupReminder {
        fun date(key:String)=runCatching{prefs.getString(key,null)?.let(DataBounds::parse)}.getOrNull()
        return BackupReminder(date("first_seen"),date("last_verified"),date("postponed_on"))
    }
    private fun write(prefs:SharedPreferences,state:BackupReminder){
        prefs.edit().putString("first_seen",state.firstSeen?.toString())
            .putString("last_verified",state.lastVerified?.toString())
            .putString("postponed_on",state.postponedOn?.toString()).apply()
    }
    fun observeData(context:Context,today:LocalDate){
        val p=prefs(context);val state=read(p);val next=state.observeData(today)
        if(next!=state)write(p,next)
    }
    fun verified(context:Context,today:LocalDate){val p=prefs(context);write(p,read(p).verified(today))}
    fun postpone(context:Context,today:LocalDate){val p=prefs(context);write(p,read(p).postpone(today))}
    // Remove individual keys: clear() does not notify listeners on older Android versions.
    fun reset(context:Context){write(prefs(context),BackupReminder())}
}

@Composable internal fun rememberBackupReminder(context:Context):BackupReminder{
    val prefs=remember(context.applicationContext){BackupReminderStore.prefs(context)}
    var state by remember(prefs){mutableStateOf(BackupReminderStore.read(prefs))}
    DisposableEffect(prefs){
        val listener=SharedPreferences.OnSharedPreferenceChangeListener{p,_->state=BackupReminderStore.read(p)}
        prefs.registerOnSharedPreferenceChangeListener(listener)
        state=BackupReminderStore.read(prefs)
        onDispose{prefs.unregisterOnSharedPreferenceChangeListener(listener)}
    }
    return state
}
