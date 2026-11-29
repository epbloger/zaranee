package ru.epbloger.zaranee.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import ru.epbloger.zaranee.data.Task
import ru.epbloger.zaranee.data.Asset
import ru.epbloger.zaranee.domain.TaskTiming
import ru.epbloger.zaranee.domain.TaskProgress
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable internal fun DeadlineTile(title:String,count:Int,background:Color,foreground:Color,modifier:Modifier=Modifier,onClick:()->Unit){
    Surface(onClick=onClick,modifier=modifier.heightIn(min=84.dp),shape=MaterialTheme.shapes.medium,color=background,contentColor=foreground){
        Column(Modifier.fillMaxWidth().padding(UiSpacing.card),verticalArrangement=Arrangement.spacedBy(UiSpacing.tiny)){
            Text(count.toString(),style=MaterialTheme.typography.headlineMedium)
            Text(title,style=MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable internal fun TaskDeadline(task:Task,today:LocalDate,asset:Asset?){
    val due=(if(task.goalTarget!=null)task.goalPeriod(today).end.toString()else if(task.intradayTimes!=null)task.dailyDate(today)?.toString()else task.due)?.let(LocalDate::parse)
    val delta=due?.let{ChronoUnit.DAYS.between(today,it)}
    val reached=TaskProgress.counterRemaining(task.counterBase,task.counterStep,asset?.reading)==0L
    val active=!task.closed&&!task.paused
    val text=when{
        task.closed->"Завершено"
        task.paused->"На паузе"
        task.goalTarget!=null->"Цель: "+task.goalTarget+" "+task.goalLabel
        task.intradayTimes!=null->"По времени · "+task.dailySlots().size+" раза"
        delta!=null&&delta<0->"Просрочено на "+TaskTiming.days(-delta)
        delta==0L->"Срок сегодня"
        reached->"Пора обслужить"
        delta==null->if(task.counterStep!=null)"По счётчику" else "Без срока"
        delta==1L->"Остался 1 день · завтра"
        else->"Осталось "+TaskTiming.days(delta)
    }
    val colors=MaterialTheme.colorScheme
    val (background,foreground)=when{
        active&&delta!=null&&delta<0L->colors.errorContainer to colors.onErrorContainer
        active&&(reached||delta!=null&&delta<=7L)->colors.tertiaryContainer to colors.onTertiaryContainer
        else->colors.surfaceVariant to colors.onSurfaceVariant
    }
    Surface(color=background,contentColor=foreground,shape=MaterialTheme.shapes.small,modifier=Modifier.fillMaxWidth()){
        Column(Modifier.padding(UiSpacing.card),verticalArrangement=Arrangement.spacedBy(UiSpacing.hairline)){
            Text(text,style=MaterialTheme.typography.titleMedium,modifier=Modifier.testTag("deadline-"+task.id))
            if(task.intradayTimes==null&&due!=null&&!task.closed)Text("Срок: "+due.format(DateTimeFormatter.ofPattern("d MMMM yyyy",Locale.forLanguageTag("ru"))),style=MaterialTheme.typography.bodySmall)
            if(active&&reached&&delta!=null&&delta<=0L)Text("Достигнут порог счётчика",style=MaterialTheme.typography.bodySmall)
            if(active&&reached&&delta!=null&&delta>0L)Text("До календарного срока: "+TaskTiming.days(delta),style=MaterialTheme.typography.bodySmall)
        }
    }
}
