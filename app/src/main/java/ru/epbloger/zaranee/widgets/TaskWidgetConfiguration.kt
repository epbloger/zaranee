package ru.epbloger.zaranee.widgets

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import ru.epbloger.zaranee.DatabaseHolder
import ru.epbloger.zaranee.data.Task
import ru.epbloger.zaranee.domain.TaskSearchIndex
import ru.epbloger.zaranee.notifications.Reminders
import ru.epbloger.zaranee.security.LockStore
import ru.epbloger.zaranee.ui.ZaraneeTheme
import ru.epbloger.zaranee.ui.UiSpacing

class TaskWidgetConfiguration:ComponentActivity(){
    private var protected by mutableStateOf(true)
    private var epoch:Long=-1
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        val id=intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,AppWidgetManager.INVALID_APPWIDGET_ID)
        val result=Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id)
        setResult(Activity.RESULT_CANCELED,result)
        if(!TaskWidgetController.valid(this,id)){finish();return}
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        protected=LockStore.enabled(this)
        epoch=Reminders.epoch(this)
        setContent{
            ZaraneeTheme{
                Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background){
                    val scope=rememberCoroutineScope()
                    var busy by remember{mutableStateOf(false)}
                    var error by remember{mutableStateOf(false)}
                    val preferences=remember{getSharedPreferences(LockStore.PREFS,MODE_PRIVATE)}
                    DisposableEffect(preferences){
                        val listener=SharedPreferences.OnSharedPreferenceChangeListener{_,_->protected=LockStore.enabled(this@TaskWidgetConfiguration)}
                        preferences.registerOnSharedPreferenceChangeListener(listener)
                        onDispose{preferences.unregisterOnSharedPreferenceChangeListener(listener)}
                    }
                    val dao=remember{DatabaseHolder.get(application).tasks()}
                    val tasks=if(protected)emptyList()else dao.observe().collectAsStateWithLifecycle(initialValue=emptyList()).value
                    TaskWidgetPicker(tasks,protected,busy,error,onCancel={finish()},onPick={t->
                        if(!busy){
                            busy=true
                            scope.launch{
                                try{
                                    val ok=Reminders.withDataLock{
                                        val current=dao.get(t.id)
                                        Reminders.epoch(this@TaskWidgetConfiguration)==epoch&&current!=null&&!current.deleted&&!current.closed&&!current.paused&&current.revision==t.revision&&TaskWidgetController.select(this@TaskWidgetConfiguration,id,t.id)
                                    }
                                    if(ok){setResult(Activity.RESULT_OK,result);Reminders.refresh(this@TaskWidgetConfiguration);finish()}else error=true
                                }catch(e:CancellationException){throw e}catch(_:Exception){error=true}finally{busy=false}
                            }
                        }
                    })
                }
            }
        }
    }
    override fun onResume(){super.onResume();protected=LockStore.enabled(this)}
}

@Composable internal fun TaskWidgetPicker(tasks:List<Task>,protected:Boolean,busy:Boolean,error:Boolean,onCancel:()->Unit,onPick:(Task)->Unit){
    var query by rememberSaveable{mutableStateOf("")}
    val visible=remember(tasks,query,protected){
        if(protected)emptyList()else tasks.filter{!it.deleted&&!it.closed&&!it.paused&&TaskSearchIndex.normalize(it.title+" "+it.category).contains(TaskSearchIndex.normalize(query.trim()))}
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(UiSpacing.screen),verticalArrangement=Arrangement.spacedBy(UiSpacing.normal)){
        Text("Дело на рабочем столе",style=MaterialTheme.typography.headlineMedium)
        if(protected)Text("PIN-защита включена. Названия дел скрыты. Настройка отдельного виджета доступна без PIN-защиты.")
        else{
            Text("Выбери дело, чтобы видеть его ближайший срок или остаток по счётчику.")
            OutlinedTextField(query,{query=it.take(200)},label={Text("Поиск дел")},singleLine=true,modifier=Modifier.fillMaxWidth().testTag("widget-task-search"))
            if(visible.isEmpty())Text(if(tasks.isEmpty())"Сначала добавь дело в приложении." else "Нет подходящих активных дел.")
            LazyColumn(Modifier.weight(1f).fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(UiSpacing.small)){
                items(visible,key={it.id}){t->
                    OutlinedButton(enabled=!busy,onClick={onPick(t)},modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch).testTag("widget-pick-"+t.id),shape=UiSpacing.buttonShape){Text(t.title)}
                }
            }
            if(error)Text("Данные изменились. Открой настройку виджета заново.",color=MaterialTheme.colorScheme.error)
            if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        OutlinedButton(enabled=!busy,onClick=onCancel,modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Отмена")}
    }
}
