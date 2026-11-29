package ru.epbloger.zaranee.notifications

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import androidx.activity.ComponentActivity
import kotlinx.coroutines.launch
import ru.epbloger.zaranee.domain.IntradaySnooze
import ru.epbloger.zaranee.security.LockStore
import java.time.Instant
import java.time.ZoneId

/** No task details on this screen. Every choice is revalidated under the delivery lock. */
class ReminderSnoozeActivity:ComponentActivity(){
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val id=intent.getStringExtra("id")
        val delivery=intent.getStringExtra("delivery")
        val revision=intent.getLongExtra("revision",-1L)
        val epoch=intent.getLongExtra("epoch",-1L)
        val slot=if(id!=null&&delivery!=null)IntradaySnooze.eventFromDelivery(id,delivery)else null
        if(id==null||delivery==null||slot==null||LockStore.enabled(this)||Reminders.hideDetails(this)||epoch!=Reminders.epoch(this)){finish();return}
        val choices=listOf(10,30,60).filter{IntradaySnooze.target(slot,Instant.now(),ZoneId.systemDefault(),it)!=null}
        if(choices.isEmpty()){Toast.makeText(this,"До конца дня осталось меньше 10 минут.",Toast.LENGTH_SHORT).show();finish();return}
        val dialog=AlertDialog.Builder(this).setTitle("Отложить напоминание").setItems(choices.map{"Через $it мин"}.toTypedArray()){_,which->
            lifecycleScope.launch{try{if(!Reminders.action(this@ReminderSnoozeActivity,id,revision,"intraday-snooze:"+choices[which],epoch,delivery))Toast.makeText(this@ReminderSnoozeActivity,"Событие изменилось. Открой приложение.",Toast.LENGTH_SHORT).show()}catch(e:kotlinx.coroutines.CancellationException){throw e}catch(_:Exception){Toast.makeText(this@ReminderSnoozeActivity,"Не удалось отложить напоминание.",Toast.LENGTH_SHORT).show()}finally{finish()}}
        }.setNegativeButton("Отмена"){_,_->finish()}.create()
        dialog.setOnCancelListener{finish()};dialog.show()
    }
}
