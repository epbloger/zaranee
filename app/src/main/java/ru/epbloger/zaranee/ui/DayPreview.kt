package ru.epbloger.zaranee.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import ru.epbloger.zaranee.data.*
import ru.epbloger.zaranee.domain.*
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun DaySwitch(day:Int,onChange:(Int)->Unit){
    FlowRow(horizontalArrangement=Arrangement.spacedBy(UiSpacing.tiny)){
        listOf(-1 to "Вчера",0 to "Сегодня",1 to "Завтра").forEach{(i,title)->FilterChip(selected=day==i,onClick={onChange(i)},label={Text(title)},modifier=Modifier.testTag("day-view-"+i))}
    }
}
@Composable internal fun DayPreview(tasks:List<Task>,history:List<Completion>,today:LocalDate,day:LocalDate){
    var limit by rememberSaveable(day.toString()){mutableIntStateOf(30)}
    val past=day<today
    val rows=remember(tasks,history,day,today){if(past)history.filter{it.completed==day.toString()} else emptyList()}
    val goalMarks=remember(history,day){history.filter{it.goalAmount!=null&&it.scheduled?.let{d->d>=day.toString()}==true}.groupBy{it.taskId}}
    val planned=remember(tasks,day,today,goalMarks){if(past)emptyList()else tasks.filter{t->!t.deleted&&!t.closed&&!t.paused&&when{
        t.goalTarget!=null->t.anchor<=day.toString()&&t.goalProgress(day,goalMarks[t.id].orEmpty())<t.goalTarget
        t.intradayTimes!=null->t.dailyDate(day)==day
        else->CalendarProjection.dates(t.rule(),t.due?.let(LocalDate::parse),t.originalDue?.let(LocalDate::parse),today,day,day).isNotEmpty()
    }}}
    Column(verticalArrangement=Arrangement.spacedBy(UiSpacing.small)){
        Text(if(past)"Записи за день" else "План на завтра",style=MaterialTheme.typography.titleLarge)
        if(past){
            if(rows.isEmpty())Text("Нет сохранённых записей за этот день.")
            rows.take(limit).forEach{c->HistoryCard(c,null)}
            if(rows.size>limit)TextButton(onClick={limit+=30}){Text("Показать ещё")}
        }else{
            Text("Будущие повторы показаны предварительно. Срок может измениться после выполнения.",style=MaterialTheme.typography.bodySmall)
            if(planned.isEmpty())Text("На завтра ничего не запланировано.")
            planned.take(limit).forEach{t->OutlinedCard{Column(Modifier.fillMaxWidth().padding(UiSpacing.normal)){Text(t.title,style=MaterialTheme.typography.titleMedium);if(t.intradayTimes!=null)Text(t.dailySlots().joinToString(" · ",transform=::intradayTime));if(t.goalTarget!=null)Text("Цель: "+t.goalTarget+" "+t.goalLabel)}}}
            if(planned.size>limit)TextButton(onClick={limit+=30}){Text("Показать ещё")}
        }
    }
}
