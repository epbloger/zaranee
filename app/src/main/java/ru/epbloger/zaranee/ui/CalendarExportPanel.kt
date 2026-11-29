package ru.epbloger.zaranee.ui

import androidx.compose.foundation.layout.heightIn

import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import ru.epbloger.zaranee.data.TaskDao
import ru.epbloger.zaranee.data.goalProgress
import ru.epbloger.zaranee.domain.DataBounds
import ru.epbloger.zaranee.domain.CalendarExport
import ru.epbloger.zaranee.domain.CalendarExportRow
import ru.epbloger.zaranee.notifications.Reminders
import java.time.Instant
import java.time.LocalDate

@Composable internal fun CalendarExportPanel(dao:TaskDao,hasDates:Boolean){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val epoch=Reminders.epoch(context)
    var busy by remember{mutableStateOf(false)}
    var confirm by rememberSaveable{mutableStateOf(false)}
    var message by rememberSaveable{mutableStateOf<String?>(null)}
    val request=rememberDocumentRequest("calendar-ics:"+epoch,ActivityResultContracts.CreateDocument("text/calendar"),onFailure={message="Не удалось открыть выбор файла."}){uri->
        if(uri!=null&&!busy){
            busy=true
            scope.launch{
                try{
                    val rows=Reminders.withDataLock{
                        require(Reminders.epoch(context)==epoch)
                        val today=LocalDate.now()
                        val marks=dao.intradayMarks(today.toString()).groupBy{it.taskId}
                        val goals=dao.activeGoalMarks(today.toString()).groupBy{it.taskId}
                        dao.observe().first().asSequence().filter{!it.deleted&&!it.closed&&!it.paused&&it.due!=null}
                            .flatMap{t->if(t.goalTarget!=null){val period=t.goalPeriod(today);val done=t.goalProgress(today,goals[t.id].orEmpty())>=t.goalTarget;val end=if(!done)period.end else if(period.end<DataBounds.latest)t.goalPeriod(period.end.plusDays(1)).end else null;if(end==null)emptySequence()else sequenceOf(CalendarExportRow(t.id,t.title,end))} else if(t.intradayTimes==null)sequenceOf(CalendarExportRow(t.id,t.title,LocalDate.parse(requireNotNull(t.due)))) else {val day=t.dailyDate(today)?:ru.epbloger.zaranee.domain.DataBounds.latest;val pending=t.dailySlots().filter{minute->day!=today||marks[t.id].orEmpty().none{it.scheduledMinute==minute}};if(pending.isEmpty()&&day<ru.epbloger.zaranee.domain.DataBounds.latest)t.dailySlots().asSequence().map{minute->CalendarExportRow(t.id,t.title,t.dailyDate(day.plusDays(1))?:ru.epbloger.zaranee.domain.DataBounds.latest,minute)}else pending.asSequence().map{minute->CalendarExportRow(t.id,t.title,day,minute)}}}.sortedWith(compareBy<CalendarExportRow>{it.due}.thenBy{it.id}).toList()
                    }
                    val count=withContext(Dispatchers.IO){
                        require(rows.isNotEmpty())
                        val digest=java.security.MessageDigest.getInstance("SHA-256")
                        val written=requireNotNull(context.contentResolver.openOutputStream(uri,"wt")).let{stream->
                            java.security.DigestOutputStream(stream,digest).bufferedWriter(Charsets.UTF_8).use{CalendarExport.write(it,rows,Instant.now())}
                        }
                        val expected=digest.digest()
                        val actual=java.security.MessageDigest.getInstance("SHA-256")
                        requireNotNull(context.contentResolver.openInputStream(uri)).use{input->
                            val buffer=ByteArray(8192)
                            while(true){val n=input.read(buffer);if(n<0)break;if(n==0){val b=input.read();if(b<0)break;actual.update(b.toByte())}else actual.update(buffer,0,n)}
                        }
                        require(java.security.MessageDigest.isEqual(expected,actual.digest()))
                        written
                    }
                    message="Сохранено дел: "+count+". Открой файл .ics в календаре, который поддерживает импорт. Изменения в ЗАРАНЕЕ. автоматически не синхронизируются."
                }catch(e:CancellationException){throw e}catch(_:Exception){message="Не удалось сохранить календарь. Проверь наличие дел, доступ к файлу и свободное место."}finally{busy=false}
            }
        }
    }
    OutlinedButton(enabled=hasDates&&!busy,onClick={confirm=true},modifier=(Modifier.fillMaxWidth().testTag("calendar-export")).heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text(if(busy)"Сохраняем…" else "Экспорт в календарь")}
    if(!hasDates&&!busy)Text("Нет дел с назначенным сроком для экспорта.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text("Экспорт в календарь")},text={Text("Сохраним ближайшие назначенные сроки активных дел как события на весь день, а внутридневные дела — со временем. В файл попадут только названия, даты и время. Будущие повторы, заметки и расходы не экспортируются. Это снимок расписания, а не синхронизация.")},confirmButton={Button(onClick={confirm=false;request("zaranee-calendar-"+LocalDate.now()+".ics")},modifier=Modifier.heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Сохранить файл")}},dismissButton={TextButton(onClick={confirm=false}){Text("Отмена")}})
    message?.let{AlertDialog(onDismissRequest={message=null},title={Text("Экспорт календаря")},text={Text(it)},confirmButton={TextButton(onClick={message=null}){Text("Понятно")}})}
}
