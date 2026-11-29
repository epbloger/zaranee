package ru.epbloger.zaranee.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import ru.epbloger.zaranee.data.Completion
import ru.epbloger.zaranee.data.Task
import ru.epbloger.zaranee.domain.IntradaySchedule
import ru.epbloger.zaranee.domain.DataBounds
import java.time.LocalDate
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

internal fun intradayTime(minute:Int):String=String.format(Locale.ROOT,"%02d:%02d",minute/60,minute%60)

internal fun intradayDisplayDate(task:Task,today:LocalDate,marks:List<Completion>):String {
    val day=task.dailyDate(today)?:DataBounds.latest
    val allMarked=day==today&&task.dailySlots().all{minute->marks.any{it.scheduledMinute==minute&&it.scheduled==day.toString()}}
    return (if(allMarked&&day<DataBounds.latest)task.dailyDate(day.plusDays(1))?:DataBounds.latest else day).toString()
}

@Composable internal fun IntradayCard(task:Task,today:LocalDate,marks:List<Completion>,onMark:((Int,Boolean)->Unit)?){
    val day=task.dailyDate(today)?:DataBounds.latest
    var now by remember{mutableStateOf(Instant.now())}
    LaunchedEffect(day){while(true){now=Instant.now();kotlinx.coroutines.delay(30_000)}}
    val slots=task.dailySlots()
    val saved=marks.mapNotNull{c->val minute=c.scheduledMinute;val date=c.scheduled;if(minute==null||date==null)null else IntradaySchedule.Mark(IntradaySchedule.Slot(LocalDate.parse(date),minute),c.skipped)}
    val events=IntradaySchedule.events(slots,LocalDate.parse(task.anchor),day,now,ZoneId.systemDefault(),saved,task.selectedDays())
    val done=events.count{it.status==IntradaySchedule.Status.COMPLETED}
    Text(if(day==today)"Сегодня · $done из "+slots.size+" выполнено" else "Следующий день: "+day.toString(),style=MaterialTheme.typography.titleMedium,modifier=Modifier.testTag("intraday-progress"))
    LinearProgressIndicator(progress={done.toFloat()/slots.size},modifier=Modifier.fillMaxWidth())
    if(day==today&&!task.paused){
        val pending=events.filter{it.status==IntradaySchedule.Status.DUE||it.status==IntradaySchedule.Status.UPCOMING}
        val due=pending.count{it.status==IntradaySchedule.Status.DUE}
        val next=pending.filter{it.status==IntradaySchedule.Status.UPCOMING}.minByOrNull{it.slot.target(ZoneId.systemDefault())}
        if(due>0)Text("Пора выполнить: "+due,color=MaterialTheme.colorScheme.tertiary,style=MaterialTheme.typography.bodySmall)
        if(next!=null){val minutes=java.time.Duration.between(now,next.slot.target(ZoneId.systemDefault())).toMinutes().coerceAtLeast(0);Text("Следующее в "+intradayTime(next.slot.minute)+" · "+if(minutes==0L)"меньше минуты" else if(minutes<60)"через $minutes мин" else "через "+(minutes/60)+" ч "+(minutes%60)+" мин",style=MaterialTheme.typography.bodySmall)}
        if(pending.isEmpty())Text("Все события на сегодня отмечены",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.primary)
    }
    for(event in events){
        val minute=event.slot.minute
        val completed=event.status==IntradaySchedule.Status.COMPLETED
        val skipped=event.status==IntradaySchedule.Status.SKIPPED
        val enabled=!completed&&!skipped&&!task.paused&&day==today&&onMark!=null
        Row(Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(UiSpacing.tiny)){
            // A null callback makes Material3 Checkbox a passive decoration and removes its
            // toggle state semantics. Keep the state exposed to accessibility, including
            // completed/read-only rows; disabled controls cannot submit another mark.
            Checkbox(checked=completed,onCheckedChange={checked->if(enabled&&checked)onMark?.invoke(minute,false)},enabled=enabled,modifier=Modifier.testTag("intraday-check-"+minute))
            Column(Modifier.weight(1f)){
                Text(intradayTime(minute),style=MaterialTheme.typography.titleMedium)
                Text(when(event.status){IntradaySchedule.Status.COMPLETED->"Выполнено";IntradaySchedule.Status.SKIPPED->"Пропущено";IntradaySchedule.Status.DUE->"Пора выполнить";IntradaySchedule.Status.MISSED->"Не выполнено";else->"Ожидает"},style=MaterialTheme.typography.bodySmall,color=if(event.status==IntradaySchedule.Status.DUE)MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if(enabled)TextButton(onClick={onMark?.invoke(minute,true)},modifier=Modifier.heightIn(min=UiSpacing.touch).testTag("intraday-skip-"+minute),shape=UiSpacing.buttonShape,colors=ButtonDefaults.textButtonColors(contentColor=MaterialTheme.colorScheme.tertiary)){Text("Пропустить")}
        }
    }
    if(task.paused)Text("На паузе",style=MaterialTheme.typography.bodySmall)
}
