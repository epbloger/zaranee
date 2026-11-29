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
import ru.epbloger.zaranee.domain.DataBounds
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun draftFingerprint(vararg values:Any?):String=values.joinToString(""){value->val s=value?.toString();if(s==null)"-1:" else s.length.toString()+":"+s}
@Composable internal fun DiscardDraftDialog(onKeep:()->Unit,onDiscard:()->Unit){
    AlertDialog(onDismissRequest=onKeep,title={Text("Выйти без сохранения?")},text={Text("Изменения пока не сохранены.")},confirmButton={TextButton(onClick=onDiscard,colors=ButtonDefaults.textButtonColors(contentColor=MaterialTheme.colorScheme.error)){Text("Не сохранять")}},dismissButton={Button(onClick=onKeep,modifier=Modifier.heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Продолжить редактирование")}})
}
@OptIn(ExperimentalMaterial3Api::class,ExperimentalLayoutApi::class)
@Composable internal fun MoveDateDialog(task:Task,today:LocalDate,onClose:()->Unit,onSave:(LocalDate)->Unit){
    val due=task.due?.let(DataBounds::parse)?:return
    var selection by rememberSaveable{mutableStateOf(due.toString())}
    var picker by rememberSaveable{mutableStateOf(false)}
    val selected=DataBounds.parse(selection)
    val format=DateTimeFormatter.ofPattern("d MMMM yyyy",Locale.forLanguageTag("ru"))
    AlertDialog(onDismissRequest=onClose,title={Text("Перенести дело")},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(UiSpacing.normal)){
        Text(task.title,style=MaterialTheme.typography.titleMedium)
        Text("Текущий срок: "+due.format(format))
        FlowRow(horizontalArrangement=Arrangement.spacedBy(UiSpacing.small)){
            val choices=listOf("Сегодня" to today,"Завтра" to today.plusDays(1),"Через неделю" to today.plusWeeks(1))
            choices.filter{it.second in DataBounds.earliest..DataBounds.latest}.forEach{(label,date)->FilterChip(selected=selected==date,onClick={selection=date.toString()},label={Text(label)})}
        }
        OutlinedButton(onClick={picker=true},modifier=(Modifier.fillMaxWidth()).heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Выбрать дату")}
        Text("Новый срок: "+selected.format(format),style=MaterialTheme.typography.titleMedium)
        if(selected==due)Text("Выбери дату, отличную от текущего срока.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error)
        if(selected<today)Text("Эта дата уже прошла. Дело будет просроченным.",color=MaterialTheme.colorScheme.error)
        Text("Поменяется только ближайший срок. Правило повторения сохранится.",style=MaterialTheme.typography.bodySmall)
    }},confirmButton={Button(enabled=selected!=due,onClick={onSave(selected)},modifier=Modifier.heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape,colors=ButtonDefaults.buttonColors(containerColor=MaterialTheme.colorScheme.tertiary,contentColor=MaterialTheme.colorScheme.onTertiary)){Text("Перенести")}},dismissButton={TextButton(onClick=onClose){Text("Отмена")}})
    if(picker){
        val state=rememberDatePickerState(initialSelectedDateMillis=selected.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),yearRange=1900..9999)
        DatePickerDialog(onDismissRequest={picker=false},confirmButton={TextButton(enabled=state.selectedDateMillis!=null,onClick={state.selectedDateMillis?.let{selection=Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()};picker=false}){Text("Выбрать")}},dismissButton={TextButton(onClick={picker=false}){Text("Отмена")}}){DatePicker(state)}
    }
}
