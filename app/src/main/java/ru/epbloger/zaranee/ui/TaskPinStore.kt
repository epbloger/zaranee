package ru.epbloger.zaranee.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.*

/** Device-local presentation preference, independent of task history and priority. */
internal object TaskPinStore {
    private const val KEY="ids"
    private fun prefs(context:Context)=context.applicationContext.getSharedPreferences("task_pins",Context.MODE_PRIVATE)
    fun read(context:Context):Set<String> = prefs(context).getStringSet(KEY,emptySet()).orEmpty().toSet()
    fun toggle(context:Context,id:String){
        val current=read(context)
        val next=if(id in current)current-id else current+id
        prefs(context).edit().putStringSet(KEY,next).apply()
    }
    fun retain(context:Context,ids:Set<String>){
        val current=read(context)
        val next=current.intersect(ids)
        if(next!=current)prefs(context).edit().putStringSet(KEY,next).apply()
    }
    @Composable fun rememberPins(context:Context):Set<String>{
        val preferences=remember(context.applicationContext){prefs(context)}
        var pins by remember(preferences){mutableStateOf(read(context))}
        DisposableEffect(preferences){
            val listener=SharedPreferences.OnSharedPreferenceChangeListener{_,_->pins=read(context)}
            preferences.registerOnSharedPreferenceChangeListener(listener)
            pins=read(context)
            onDispose{preferences.unregisterOnSharedPreferenceChangeListener(listener)}
        }
        return pins
    }
}
