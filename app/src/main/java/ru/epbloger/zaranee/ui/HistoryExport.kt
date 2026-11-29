package ru.epbloger.zaranee.ui

import androidx.compose.foundation.layout.heightIn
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
import ru.epbloger.zaranee.notifications.Reminders
import java.time.LocalDate

@Composable internal fun HistoryExport(dao:TaskDao,taskId:String?,hasRows:Boolean){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var busy by remember{mutableStateOf(false)}
    var confirm by rememberSaveable{mutableStateOf(false)}
    var message by rememberSaveable{mutableStateOf<String?>(null)}
    val epoch=Reminders.epoch(context)
    val request=rememberDocumentRequest("history-csv:"+(taskId?:"all")+":"+epoch,ActivityResultContracts.CreateDocument("text/csv"),onFailure={message="Не удалось открыть выбор файла."}){uri->
        if(uri!=null&&!busy){
            busy=true
            scope.launch{
                try{
                    val snapshot=Reminders.withDataLock{require(Reminders.epoch(context)==epoch);dao.exportHistory(taskId)}
                    val rows=snapshot.completions
                    val names=snapshot.assets.associate{it.id to it.title}
                    withContext(Dispatchers.IO){
                        val expected=java.security.MessageDigest.getInstance("SHA-256")
                        val output=requireNotNull(context.contentResolver.openOutputStream(uri,"wt"))
                        java.security.DigestOutputStream(output,expected).bufferedWriter(Charsets.UTF_8).use{writer->
                            HistoryCsv.write(writer,rows.asSequence().map{c->HistoryCsvRow(c.title,c.completed,c.scheduled?.let{d->d+(c.scheduledMinute?.let{" "+intradayTime(it)}?:"")},if(c.goalAmount!=null)"Прогресс +"+c.goalAmount+" "+c.goalLabel else if(c.skipped)"Пропущено" else "Выполнено",c.category,c.assetId?.let{names[it]},if(c.skipped||c.goalAmount!=null)null else c.actualMinutes?:c.minutes,c.actualMinutes==null,c.costMinor,c.counterReading,listOfNotNull(c.note.takeIf{it.isNotBlank()},c.markedMinute?.let{"Отмечено в "+intradayTime(it)}).joinToString("\n"))})
                        }
                        val actual=java.security.MessageDigest.getInstance("SHA-256")
                        requireNotNull(context.contentResolver.openInputStream(uri)).use{input->
                            val buffer=ByteArray(8192)
                            while(true){val n=input.read(buffer);if(n<0)break;if(n==0){val b=input.read();if(b<0)break;actual.update(b.toByte())}else actual.update(buffer,0,n)}
                        }
                        require(java.security.MessageDigest.isEqual(expected.digest(),actual.digest()))
                    }
                    message="История сохранена. CSV можно открыть в Excel."
                }catch(e:CancellationException){throw e}catch(_:Exception){message="Не удалось сохранить CSV. Проверь свободное место и доступ к файлу."}finally{busy=false}
            }
        }
    }
    OutlinedButton(enabled=hasRows&&!busy,onClick={confirm=true},modifier=(Modifier.fillMaxWidth()).heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text(if(busy)"Сохраняем…" else "Экспорт истории в CSV")}
    if(!hasRows&&!busy)Text("Нет записей для экспорта.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text("Экспорт истории")},text={Text("Сохраним "+(if(taskId==null)"всю историю" else "историю выбранного дела")+" в открытый CSV-файл. В нём могут быть личные заметки и расходы.")},confirmButton={Button(onClick={confirm=false;request("zaranee-history-"+LocalDate.now()+".csv")},modifier=Modifier.heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Сохранить")}},dismissButton={TextButton(onClick={confirm=false}){Text("Отмена")}})
    message?.let{AlertDialog(onDismissRequest={message=null},title={Text("Экспорт")},text={Text(it)},confirmButton={TextButton(onClick={message=null}){Text("Понятно")}})}
}
