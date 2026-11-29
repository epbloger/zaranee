package ru.epbloger.zaranee.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import ru.epbloger.zaranee.data.Task
import ru.epbloger.zaranee.data.batchCandidate
import ru.epbloger.zaranee.domain.*
import java.time.LocalDate
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class,ExperimentalLayoutApi::class)
@Composable internal fun BatchTaskDialog(tasks:List<Task>,today:LocalDate,busy:Boolean,onClose:()->Unit,onApply:(List<BatchRef>,BatchAction,LocalDate)->Unit){
    var action by remember{mutableStateOf(BatchAction.COMPLETE)}
    var date by remember{mutableStateOf(minOf(today.plusDays(1),DataBounds.latest))}
    var picker by remember{mutableStateOf(false)}
    var selected by remember{mutableStateOf<Map<String,BatchRef>>(emptyMap())}
    val target=if(action==BatchAction.COMPLETE)today else date
    val candidates=remember(tasks,action,target){tasks.filter{BatchPolicy.eligible(it.batchCandidate(),action,target)}}
    val valid=selected.isNotEmpty()&&remember(selected,candidates,action,target){BatchPolicy.matches(selected.values.toList(),candidates.map{it.batchCandidate()},action,target)}
    AlertDialog(onDismissRequest={if(!busy)onClose()},title={Text("Несколько дел")},text={
        LazyColumn(Modifier.fillMaxWidth().testTag("batch-list"),verticalArrangement=Arrangement.spacedBy(UiSpacing.small)){
            item{FlowRow(horizontalArrangement=Arrangement.spacedBy(UiSpacing.small)){
                FilterChip(selected=action==BatchAction.COMPLETE,enabled=!busy,onClick={if(action!=BatchAction.COMPLETE){action=BatchAction.COMPLETE;selected=emptyMap()}},label={Text("Выполнить")})
                FilterChip(selected=action==BatchAction.MOVE,enabled=!busy,onClick={if(action!=BatchAction.MOVE){action=BatchAction.MOVE;selected=emptyMap()}},label={Text("Перенести")})
            }}
            if(action==BatchAction.MOVE)item{OutlinedButton(enabled=!busy,onClick={picker=true},modifier=(Modifier.fillMaxWidth()).heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Новый срок: "+date.format(DateTimeFormatter.ofPattern("dd.MM.uuuu")))}}
            item{Text(if(action==BatchAction.COMPLETE)"Отметим выбранные дела выполненными сегодня. Дела со счётчиком или незавершённым чек-листом выполняются отдельно." else "Перенесём ближайшие сроки на выбранную дату. Строгие сроки и дела со счётчиком не изменятся.",style=MaterialTheme.typography.bodySmall)}
            item{Text("Выбрано: "+selected.size+" из "+BatchPolicy.MAX,style=MaterialTheme.typography.titleSmall)}
            if(candidates.isEmpty())item{Text("Нет подходящих дел.")}
            if(candidates.isNotEmpty()&&selected.isEmpty())item{Text("Выбери хотя бы одно дело.",color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)}
            if(candidates.isNotEmpty())items(candidates,key={it.id}){t->
                    val checked=t.id in selected
                    val enabled=!busy&&(checked||selected.size<BatchPolicy.MAX)
                    Row(Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch).testTag("batch-row-"+t.id).toggleable(value=checked,enabled=enabled,role=Role.Checkbox,onValueChange={value->selected=if(value)selected+(t.id to BatchRef(t.id,t.revision))else selected-t.id}),verticalAlignment=Alignment.CenterVertically){
                        Checkbox(checked=checked,onCheckedChange=null,enabled=enabled)
                        Column(Modifier.weight(1f).padding(start=UiSpacing.small)){Text(t.title);Text(t.due?:"Без срока",style=MaterialTheme.typography.bodySmall)}
                    }
            }
            if(selected.isNotEmpty()&&!valid)item{Text("Некоторые дела изменились. Сбрось выбор и выбери их заново.",color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)}
            if(selected.isNotEmpty())item{TextButton(enabled=!busy,onClick={selected=emptyMap()}){Text("Сбросить выбор")}}
            if(busy)item{LinearProgressIndicator(Modifier.fillMaxWidth())}
        }
    },confirmButton={Button(enabled=valid&&!busy,modifier=(Modifier.testTag("batch-confirm")).heightIn(min=UiSpacing.touch),onClick={onApply(selected.values.toList(),action,target)},shape=UiSpacing.buttonShape,colors=ButtonDefaults.buttonColors(containerColor=if(action==BatchAction.MOVE)MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,contentColor=if(action==BatchAction.MOVE)MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onPrimary)){Text(if(action==BatchAction.COMPLETE)"Выполнить ("+selected.size+")" else "Перенести ("+selected.size+")")}},dismissButton={TextButton(enabled=!busy,onClick=onClose){Text("Отмена")}})
    if(picker){
        val state=rememberDatePickerState(initialSelectedDateMillis=date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),yearRange=1900..9999)
        DatePickerDialog(onDismissRequest={picker=false},confirmButton={TextButton(enabled=state.selectedDateMillis!=null,onClick={state.selectedDateMillis?.let{date=Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate();selected=emptyMap()};picker=false}){Text("Выбрать")}},dismissButton={TextButton(onClick={picker=false}){Text("Отмена")}}){DatePicker(state)}
    }
}
