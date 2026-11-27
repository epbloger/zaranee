package ru.epbloger.zaranee.ui
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxWidth
import kotlinx.coroutines.*
import ru.epbloger.zaranee.data.TaskDao
import ru.epbloger.zaranee.domain.HistoryCsv
import ru.epbloger.zaranee.domain.HistoryCsvRow
import java.time.LocalDate

@Composable internal fun HistoryExport(dao:TaskDao,taskId:String?,hasRows:Boolean){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var busy by remember{mutableStateOf(false)}
    var confirm by rememberSaveable{mutableStateOf(false)}
    var message by rememberSaveable{mutableStateOf<String?>(null)}
    val request=rememberDocumentRequest("history-csv:"+(taskId?:"all")+":"+ru.epbloger.zaranee.notifications.Reminders.epoch(context),ActivityResultContracts.CreateDocument("text/csv"),onFailure={message="Не удалось открыть выбор файла."}){uri->
        if(uri!=null&&!busy){
            busy=true
            scope.launch{
                try{
                    val snapshot=dao.snapshot()
                    val rows=snapshot.completions.filter{taskId==null||it.taskId==taskId}.sortedWith(compareByDescending<ru.epbloger.zaranee.data.Completion>{it.completed}.thenByDescending{it.revision})
                    val names=snapshot.assets.associate{it.id to it.title}
                    withContext(Dispatchers.IO){
                        requireNotNull(context.contentResolver.openOutputStream(uri,"wt")).bufferedWriter(Charsets.UTF_8).use{writer->
                            HistoryCsv.write(writer,rows.asSequence().map{c->HistoryCsvRow(c.title,c.completed,c.scheduled,if(c.skipped)"Пропущено" else "Выполнено",c.category,c.assetId?.let{names[it]},if(c.skipped)null else c.actualMinutes?:c.minutes,c.actualMinutes==null,c.costMinor,c.counterReading,c.note)})
                        }
                    }
                    message="История сохранена. CSV можно открыть в Excel."
                }catch(e:CancellationException){throw e}catch(_:Exception){message="Не удалось сохранить CSV. Проверь свободное место и доступ к файлу."}finally{busy=false}
            }
        }
    }
    OutlinedButton(enabled=hasRows&&!busy,onClick={confirm=true},modifier=Modifier.fillMaxWidth()){Text(if(busy)"Сохраняем…" else "Экспорт истории в CSV")}
    if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text("Экспорт истории")},text={Text("Сохраним "+(if(taskId==null)"всю историю" else "историю выбранного дела")+" в открытый CSV-файл. В нём могут быть личные заметки и расходы.")},confirmButton={Button(onClick={confirm=false;request("zaranee-history-"+LocalDate.now()+".csv")}){Text("Сохранить")}},dismissButton={TextButton(onClick={confirm=false}){Text("Отмена")}})
    message?.let{AlertDialog(onDismissRequest={message=null},title={Text("Экспорт")},text={Text(it)},confirmButton={TextButton(onClick={message=null}){Text("Понятно")}})}
}
