package ru.epbloger.zaranee

import android.app.Application
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.room.Room
import ru.epbloger.zaranee.notifications.Reminders
import ru.epbloger.zaranee.data.ZaraneeDb
import ru.epbloger.zaranee.data.MIGRATION_1_2
import ru.epbloger.zaranee.ui.ZaraneeApp
import ru.epbloger.zaranee.ui.ZaraneeTheme
import ru.epbloger.zaranee.ui.LocalDocumentGateway
import ru.epbloger.zaranee.ui.rememberDocumentGateway
import ru.epbloger.zaranee.security.LockStore
import ru.epbloger.zaranee.security.PinScreen

class MainActivity : FragmentActivity() {
    private var unlocked by mutableStateOf(false)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        unlocked=!LockStore.enabled(this)
        updateProtection()
        val db=DatabaseHolder.get(application)
        setContent {
            val holder=rememberSaveableStateHolder()
            val gateway=rememberDocumentGateway()
            CompositionLocalProvider(LocalDocumentGateway provides gateway){
                if(unlocked)holder.SaveableStateProvider("main"){ZaraneeApp(db.tasks(),onLockChanged={updateProtection()},onDataChanged={Reminders.refresh(this)},showAds=true)}
                else ZaraneeTheme{PinScreen(this,onUnlock={unlocked=true})}
            }
        }
    }
    private fun updateProtection(){
        if(LockStore.enabled(this))window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
    override fun onResume(){
        super.onResume()
        Reminders.schedule(this)
    }
    override fun onStop(){
        super.onStop()
        if(!isChangingConfigurations&&LockStore.enabled(this))unlocked=false
    }
}
object DatabaseHolder {
    @Volatile private var db: ZaraneeDb? = null
    fun get(app:Application):ZaraneeDb = db ?: synchronized(this) {
        db ?: Room.databaseBuilder(app,ZaraneeDb::class.java,"zaranee.db").addMigrations(MIGRATION_1_2).build().also { db=it }
    }
}
