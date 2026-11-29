package ru.epbloger.zaranee.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import ru.epbloger.zaranee.data.*
import ru.epbloger.zaranee.domain.*
import java.time.LocalDate

internal fun goalDisplayDate(t:Task,today:LocalDate,marks:List<Completion>):String {
    val period=t.goalPeriod(today)
    return if(today.toString()<t.anchor)t.anchor else if(t.goalProgress(today,marks)<requireNotNull(t.goalTarget))today.toString() else if(period.end<DataBounds.latest)period.end.plusDays(1).toString() else period.end.toString()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun GoalEditorFields(target:String,onTarget:(String)->Unit,label:String,onLabel:(String)->Unit,unit:String,onUnit:(String)->Unit){
    Column(verticalArrangement=Arrangement.spacedBy(UiSpacing.small)){
        Text("Сколько нужно выполнить?",style=MaterialTheme.typography.titleMedium)
        OutlinedTextField(target,{onTarget(it.take(7))},label={Text("Количество")},modifier=Modifier.fillMaxWidth().testTag("goal-target"),singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),isError=target.toIntOrNull() !in 1..GoalPeriod.MAX_TARGET,supportingText={if(target.toIntOrNull() !in 1..GoalPeriod.MAX_TARGET)Text("Укажи количество от 1 до "+GoalPeriod.MAX_TARGET+".")})
        OutlinedTextField(label,{onLabel(it.take(41))},label={Text("Единица: раз, страниц, стаканов")},modifier=Modifier.fillMaxWidth().testTag("goal-label"),singleLine=true,isError=label.isBlank()||label.length>40,supportingText={if(label.isBlank())Text("Укажи единицу измерения.") else if(label.length>40)Text("Не более 40 символов.")})
        FlowRow(horizontalArrangement=Arrangement.spacedBy(UiSpacing.tiny)){
            listOf("DAY" to "За день","WEEK" to "За неделю","MONTH" to "За месяц").forEach{(key,title)->FilterChip(selected=unit==key,onClick={onUnit(key)},label={Text(title)},modifier=Modifier.testTag("goal-period-"+key))}
        }
        Text("Отмечай любое количество в удобные дни. Прогресс автоматически начнётся заново в следующий период. Незавершённые цели входят в ежедневную сводку.",style=MaterialTheme.typography.bodySmall)
    }
}

@Composable internal fun GoalCard(t:Task,today:LocalDate,marks:List<Completion>,onAdd:((Int)->Unit)?){
    val target=requireNotNull(t.goalTarget)
    val amount=t.goalProgress(today,marks)
    val remaining=target-amount
    val period=t.goalPeriod(today)
    var entry by rememberSaveable(t.id,t.revision){mutableStateOf("")}
    var dialog by rememberSaveable(t.id,t.revision){mutableStateOf(false)}
    Text("$amount из $target "+t.goalLabel,style=MaterialTheme.typography.titleLarge,modifier=Modifier.testTag("goal-progress"))
    LinearProgressIndicator(progress={amount.toFloat()/target},modifier=Modifier.fillMaxWidth())
    Text("Период: "+period.start+" — "+period.end,style=MaterialTheme.typography.bodySmall)
    if(remaining==0)Text("Цель достигнута",color=MaterialTheme.colorScheme.primary)
    else if(t.paused)Text("На паузе")
    else if(today.toString()>=t.anchor&&onAdd!=null){
        Button(onClick={onAdd(1)},modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch).testTag("goal-add-one"),shape=UiSpacing.buttonShape){Text("+1")}
        if(remaining>1)OutlinedButton(onClick={entry="";dialog=true},modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch).testTag("goal-add-amount"),shape=UiSpacing.buttonShape){Text("Добавить количество")}
    }
    if(dialog&&onAdd!=null){
        val n=entry.toIntOrNull()
        AlertDialog(onDismissRequest={dialog=false},title={Text("Добавить прогресс")},text={OutlinedTextField(entry,{entry=it.take(7)},label={Text("Количество")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),isError=n !in 1..remaining,supportingText={Text("Можно добавить от 1 до $remaining")})},confirmButton={Button(enabled=n in 1..remaining,onClick={dialog=false;onAdd(requireNotNull(n))},modifier=Modifier.heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Добавить")}},dismissButton={TextButton(onClick={dialog=false}){Text("Отмена")}})
    }
}
