package ru.epbloger.zaranee.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import ru.epbloger.zaranee.data.Completion
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable internal fun TaskActivitySummary(title:String?,history:List<Completion>,today:LocalDate){
    var details by remember{mutableStateOf(false)}
    val ordinary=history.filter{it.goalAmount==null}
    val completed=ordinary.count{!it.skipped}
    val skipped=ordinary.count{it.skipped}
    val rate=if(ordinary.isEmpty())null else completed*100/ordinary.size
    val timed=ordinary.filter{!it.skipped&&it.scheduledMinute!=null&&it.markedMinute!=null}
    val onTime=timed.count{requireNotNull(it.markedMinute)<=requireNotNull(it.scheduledMinute)}
    Card{Column(Modifier.fillMaxWidth().padding(UiSpacing.card),verticalArrangement=Arrangement.spacedBy(UiSpacing.small)){
        Text(title?:"Статистика дела",style=MaterialTheme.typography.titleLarge)
        Text("Выполнено: $completed · Пропущено: $skipped",modifier=Modifier.testTag("task-activity-counts"))
        if(rate!=null){Text("Выполнено $rate% сохранённых событий");LinearProgressIndicator(progress={rate/100f},modifier=Modifier.fillMaxWidth())}
        if(timed.isNotEmpty())Text("Отметки не позже назначенного времени: $onTime из "+timed.size)
        val progress=history.filter{it.goalAmount!=null}.groupBy{it.goalLabel}
        progress.forEach{(unit,rows)->Text("Добавлено: "+rows.sumOf{requireNotNull(it.goalAmount).toLong()}+" "+unit)}
        TextButton(onClick={details=!details},modifier=Modifier.heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text(if(details)"Скрыть активность" else "Активность за 14 дней")}
        if(details){
            val counts=history.groupingBy{it.completed}.eachCount()
            (13 downTo 0).toList().chunked(7).forEach{week->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(UiSpacing.tiny)){
                    week.forEach{offset->
                        val day=today.minusDays(offset.toLong())
                        val n=counts[day.toString()]?:0
                        Surface(modifier=Modifier.weight(1f).heightIn(min=44.dp).semantics{contentDescription=day.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))+", записей: "+n},shape=MaterialTheme.shapes.small,color=if(n>0)MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant){
                            Column(Modifier.padding(vertical=UiSpacing.tiny),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(UiSpacing.tiny)){
                                Text(day.dayOfMonth.toString(),style=MaterialTheme.typography.labelMedium)
                                Text(if(n>99)"99+" else n.toString(),style=MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
            Text("Учитываются только сохранённые записи; отсутствие записи не считается пропуском. Время — момент отметки, а не подтверждённое время фактического действия.",style=MaterialTheme.typography.bodySmall)
        }
    }}
}
