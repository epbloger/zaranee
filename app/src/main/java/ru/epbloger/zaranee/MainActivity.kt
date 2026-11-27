package ru.epbloger.zaranee
import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.room.Room
import ru.epbloger.zaranee.notifications.Reminders
import ru.epbloger.zaranee.data.ZaraneeDb
import ru.epbloger.zaranee.ui.ZaraneeApp
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val db=DatabaseHolder.get(application)
        Reminders.schedule(this)
        setContent { ZaraneeApp(db.tasks()) }
    }
}
object DatabaseHolder {
    @Volatile private var db: ZaraneeDb? = null
    fun get(app:Application):ZaraneeDb = db ?: synchronized(this) {
        db ?: Room.databaseBuilder(app,ZaraneeDb::class.java,"zaranee.db").build().also { db=it }
    }
}
