package ru.epbloger.zaranee

import android.app.Application
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import ru.epbloger.zaranee.domain.SharedTaskInput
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
import ru.epbloger.zaranee.data.MIGRATION_2_3
import ru.epbloger.zaranee.ui.ZaraneeApp
import ru.epbloger.zaranee.ui.ZaraneeTheme
import ru.epbloger.zaranee.ui.LocalDocumentGateway
import ru.epbloger.zaranee.ui.rememberDocumentGateway
import ru.epbloger.zaranee.security.LockStore
import ru.epbloger.zaranee.security.PinScreen

class MainActivity : FragmentActivity() {
    private var unlocked by mutableStateOf(false)
    private var pendingText by mutableStateOf<String?>(null)
    private val voiceInput=registerForActivityResult(ActivityResultContracts.StartActivityForResult()){result->
        if(result.resultCode==RESULT_OK)acceptText(result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull())
    }
    private fun acceptText(value:CharSequence?){
        val text=SharedTaskInput.bounded(value)?:return
        if(pendingText!=null){Toast.makeText(this,"Сначала открой уже полученное дело",Toast.LENGTH_SHORT).show();return}
        pendingText=text
    }
    private fun acceptShare(intent:Intent?){
        if(intent?.action==Intent.ACTION_SEND&&intent.type?.startsWith("text/")==true){
            val value=runCatching{intent.getCharSequenceExtra(Intent.EXTRA_TEXT)}.getOrNull()
            acceptText(value)
        }
    }
    private fun launchVoice(){
        val request=Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_PROMPT,"Назови дело").putExtra(RecognizerIntent.EXTRA_LANGUAGE,"ru-RU")
        try{voiceInput.launch(request)}catch(_:Exception){Toast.makeText(this,"Распознавание речи недоступно. Можно использовать микрофон клавиатуры.",Toast.LENGTH_LONG).show()}
    }
    override fun onNewIntent(intent:Intent){super.onNewIntent(intent);acceptShare(intent)}
    override fun onSaveInstanceState(outState:Bundle){outState.putString("pending_task_text",pendingText);super.onSaveInstanceState(outState)}
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if(savedInstanceState==null)acceptShare(intent) else pendingText=savedInstanceState.getString("pending_task_text")
        setIntent(Intent(this,MainActivity::class.java))
        unlocked=!LockStore.enabled(this)
        updateProtection()
        val db=DatabaseHolder.get(application)
        setContent {
            val holder=rememberSaveableStateHolder()
            val gateway=rememberDocumentGateway()
            CompositionLocalProvider(LocalDocumentGateway provides gateway){
                if(unlocked)holder.SaveableStateProvider("main"){ZaraneeApp(db.tasks(),onLockChanged={updateProtection()},onDataChanged={Reminders.refresh(this)},showAds=true,incomingText=pendingText,onIncomingConsumed={pendingText=null},onVoice={launchVoice()})}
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
        db ?: Room.databaseBuilder(app,ZaraneeDb::class.java,"zaranee.db").addMigrations(MIGRATION_1_2,MIGRATION_2_3).build().also { db=it }
    }
}
