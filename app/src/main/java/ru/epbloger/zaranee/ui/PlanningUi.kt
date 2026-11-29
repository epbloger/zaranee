package ru.epbloger.zaranee.ui
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ru.epbloger.zaranee.data.Task
import ru.epbloger.zaranee.domain.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun PlanningDialog(tasks:List<Task>,today:LocalDate,onClose:()->Unit,onApply:(List<PlannedMove>)->Unit){
    var capacity by rememberSaveable{mutableIntStateOf(60)}
    val active=tasks.filter{!it.specialSchedule()&&!it.deleted&&!it.closed&&!it.paused&&it.due!=null}
    val inputs=active.map{t->val d=LocalDate.parse(t.due);PlanningItem(t.id,t.revision,d,LocalDate.parse(t.originalDue?:t.due),t.minutes,t.priority,t.flexDays,t.strictDeadline||t.counterStep!=null)}
    val result=remember(inputs,today,capacity){LoadPlanner.plan(today,capacity,inputs)}
    val titles=active.associate{it.id to it.title}
    val fmt=DateTimeFormatter.ofPattern("EEE dd.MM",Locale.forLanguageTag("ru"))
    AlertDialog(onDismissRequest=onClose,title={Text("Распределить нагрузку")},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(UiSpacing.small)){
        Text("Сколько времени есть на дела в день?")
        FlowRow(horizontalArrangement=Arrangement.spacedBy(UiSpacing.tiny)){listOf(30,60,120).forEach{m->FilterChip(selected=capacity==m,onClick={capacity=m},label={Text("$m мин")})}}
        Text("Строгие сроки, дела по счётчику и дела без разрешённого переноса остаются на месте. Внутридневные события имеют собственное расписание.",style=MaterialTheme.typography.bodySmall)
        for((date,before) in result.before){
            val after=result.after.getValue(date)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(date.format(fmt));Text(if(before==after)"$after мин" else "$before → $after мин",color=if(after>capacity)MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)}
        }
        HorizontalDivider()
        if(result.moves.isEmpty())Text("Подходящих переносов нет. Можно изменить допустимый перенос в настройках дела.")
        else result.moves.forEach{m->Text((titles[m.id]?:m.id)+": "+m.from.format(fmt)+" → "+m.to.format(fmt))}
        Text("Это предварительный план. Ничего не изменится без твоего подтверждения.",style=MaterialTheme.typography.bodySmall)
    }},confirmButton={Button(enabled=result.moves.isNotEmpty(),onClick={onApply(result.moves)},modifier=Modifier.heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape,colors=ButtonDefaults.buttonColors(containerColor=MaterialTheme.colorScheme.tertiary,contentColor=MaterialTheme.colorScheme.onTertiary)){Text("Применить")}},dismissButton={TextButton(onClick=onClose){Text("Закрыть")}})
}
