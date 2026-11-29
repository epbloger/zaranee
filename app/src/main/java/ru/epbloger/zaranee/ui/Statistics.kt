package ru.epbloger.zaranee.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ru.epbloger.zaranee.data.*
import ru.epbloger.zaranee.domain.Money
import ru.epbloger.zaranee.domain.DeadlineStats
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

private val readableDate=DateTimeFormatter.ofPattern("d MMM yyyy",Locale.forLanguageTag("ru"))
private fun dateLabel(value:String)=LocalDate.parse(value).format(readableDate)
@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun CompletionEditor(task:Task,today:LocalDate,last:String?,onClose:()->Unit,onSave:(LocalDate,Long?,Int?,String)->Unit){
    var date by rememberSaveable{mutableStateOf(today.toString())}
    var cost by rememberSaveable{mutableStateOf("")}
    var duration by rememberSaveable{mutableStateOf("")}
    var note by rememberSaveable{mutableStateOf("")}
    var picker by rememberSaveable{mutableStateOf(false)}
    val parsed=LocalDate.parse(date)
    val amount=Money.parse(cost)
    val minutes=duration.toIntOrNull()
    val dateValid=parsed<=today&&(last==null||date>=last)&&(task.counterStep==null||parsed==today)
    val valid=dateValid&&(cost.isBlank()||amount!=null)&&(duration.isBlank()||minutes!=null&&minutes in 1..1440)&&note.length<=2000
    val draft=draftFingerprint(date,cost,duration,note)
    val initialDraft=rememberSaveable{draft}
    var discard by rememberSaveable{mutableStateOf(false)}
    val dismiss={if(draft!=initialDraft)discard=true else onClose()}
    AlertDialog(onDismissRequest=dismiss,title={Text("Выполнение дела")},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(UiSpacing.small)){
        Text(task.title,style=MaterialTheme.typography.titleMedium)
        if(!task.checklistComplete())Text("При сохранении дело будет полностью выполнено, включая оставшиеся пункты чек-листа.")
        OutlinedButton(enabled=task.counterStep==null,onClick={picker=true},modifier=(Modifier.fillMaxWidth()).heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Дата: "+dateLabel(date))}
        if(task.counterStep!=null)Text("Для обслуживания по счётчику используется сегодняшнее показание.",style=MaterialTheme.typography.bodySmall)
        if(!dateValid)Text("Выбери дату не позже сегодня и не раньше последнего выполнения.",color=MaterialTheme.colorScheme.error)
        OutlinedTextField(cost,{cost=it.take(24)},label={Text("Расходы, ₽ (необязательно)")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true,isError=cost.isNotBlank()&&amount==null,supportingText={if(cost.isNotBlank()&&amount==null)Text("Укажи сумму, например 250,50")})
        OutlinedTextField(duration,{duration=it.take(12)},label={Text("Потрачено минут (необязательно)")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true,isError=duration.isNotBlank()&&(minutes==null||minutes !in 1..1440),supportingText={Text(if(duration.isNotBlank()&&(minutes==null||minutes !in 1..1440))"Укажи от 1 до 1440 минут." else "Без значения используем оценку: ${task.minutes} мин")})
        OutlinedTextField(note,{note=it.take(2001)},label={Text("Заметка")},minLines=2,maxLines=4,isError=note.length>2000,supportingText={if(note.length>2000)Text("Не более 2000 символов")})
    }},confirmButton={Button(enabled=valid,onClick={onSave(parsed,amount,minutes,note)},modifier=Modifier.heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Выполнено")}},dismissButton={TextButton(onClick=dismiss){Text("Отмена")}})
    if(discard)DiscardDraftDialog(onKeep={discard=false},onDiscard={discard=false;onClose()})
    if(picker){
        val state=rememberDatePickerState(initialSelectedDateMillis=parsed.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),yearRange=1900..9999)
        DatePickerDialog(onDismissRequest={picker=false},confirmButton={TextButton(enabled=state.selectedDateMillis!=null,onClick={state.selectedDateMillis?.let{date=Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()};picker=false}){Text("Выбрать")}},dismissButton={TextButton(onClick={picker=false}){Text("Отмена")}}){DatePicker(state)}
    }
}
@Composable internal fun HistoryCard(c:Completion,asset:Asset?,onUndo:(()->Unit)?=null){
    Card{Column(Modifier.fillMaxWidth().padding(UiSpacing.card),verticalArrangement=Arrangement.spacedBy(UiSpacing.tiny)){
        Text(c.title,style=MaterialTheme.typography.titleMedium)
        Text((if(c.goalAmount!=null)"Прогресс: +"+c.goalAmount+" "+c.goalLabel+" · " else if(c.skipped)"Пропущено " else "Выполнено ")+dateLabel(c.completed)+(c.scheduledMinute?.let{" · "+intradayTime(it)}?:""))
        c.markedMinute?.let{Text("Отмечено в "+intradayTime(it),style=MaterialTheme.typography.bodySmall)}
        Text(c.category,style=MaterialTheme.typography.bodySmall)
        asset?.let{Text(it.title,style=MaterialTheme.typography.bodySmall)}
        if(!c.skipped&&c.goalAmount==null){
            Text(if(c.actualMinutes!=null)"Затрачено: ${c.actualMinutes} мин" else "По оценке: ${c.minutes} мин")
            c.costMinor?.let{Text(Money.rubles(it),style=MaterialTheme.typography.titleMedium)}
            c.counterReading?.let{Text("Показание: $it "+asset?.counterUnit.orEmpty())}
            if(c.note.isNotBlank())Text(c.note)
            if(c.checklist.isNotBlank())Text("Чек-лист: "+c.checklist.lines().filter{it.isNotBlank()}.size+" пунктов",style=MaterialTheme.typography.bodySmall)
        }
        if(onUndo!=null)TextButton(onClick=onUndo,modifier=Modifier.testTag("history-undo")){Text(if(c.skipped)"Отменить пропуск" else "Отменить выполнение")}
    }}
}
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun StatisticsPanel(history:List<Completion>,assets:List<Asset>,today:LocalDate,tasks:List<Task> = emptyList()){
    var period by rememberSaveable{mutableStateOf("Месяц")}
    var category by rememberSaveable{mutableStateOf<String?>(null)}
    var assetId by rememberSaveable{mutableStateOf<String?>(null)}
    var categoriesExpanded by remember{mutableStateOf(false)}
    var assetsExpanded by remember{mutableStateOf(false)}
    val from=when(period){"Неделя"->today.minusDays((today.dayOfWeek.value-1).toLong());"Месяц"->today.withDayOfMonth(1);"Год"->today.withDayOfYear(1);else->null}
    val filtered=history.filter{(from==null||it.completed>=from.toString())&&it.completed<=today.toString()&&(category==null||it.category==category)&&(assetId==null||it.assetId==assetId)}
    val done=filtered.filter{!it.skipped&&it.goalAmount==null}
    val goals=filtered.filter{it.goalAmount!=null}
    val scheduled=done.filter{it.scheduled!=null&&it.scheduledMinute==null}
    val timing=remember(scheduled){DeadlineStats.calculate(scheduled.map{DeadlineStats.Sample(LocalDate.parse(requireNotNull(it.scheduled)),LocalDate.parse(it.completed))})}
    val overdue=tasks.count{!it.specialSchedule()&&!it.closed&&!it.paused&&!it.deleted&&it.due!=null&&it.due<today.toString()&&(category==null||it.category==category)&&(assetId==null||it.assetId==assetId)}
    var showTiming by rememberSaveable{mutableStateOf(false)}
    val costs=done.filter{it.costMinor!=null}
    val total=costs.sumOf{it.costMinor!!}
    val actual=done.filter{it.actualMinutes!=null}.sumOf{it.actualMinutes!!.toLong()}
    val estimated=done.filter{it.actualMinutes==null}.sumOf{it.minutes.toLong()}
    Column(verticalArrangement=Arrangement.spacedBy(UiSpacing.normal)){
        Text("Статистика",style=MaterialTheme.typography.headlineMedium)
        FlowRow(horizontalArrangement=Arrangement.spacedBy(UiSpacing.tiny)){listOf("Неделя","Месяц","Год","Всё").forEach{p->FilterChip(selected=period==p,onClick={period=p},label={Text(p)})}}
        Box{OutlinedButton(onClick={categoriesExpanded=true},modifier=(Modifier.fillMaxWidth()).heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text(category?:"Все категории")};DropdownMenu(expanded=categoriesExpanded,onDismissRequest={categoriesExpanded=false}){DropdownMenuItem(text={Text("Все категории")},onClick={category=null;categoriesExpanded=false});(history.map{it.category}+tasks.map{it.category}).distinct().sorted().forEach{c->DropdownMenuItem(text={Text(if(c=="Все категории")"Категория: "+c else c)},onClick={category=c;categoriesExpanded=false})}}}
        if(assets.isNotEmpty())Box{OutlinedButton(onClick={assetsExpanded=true},modifier=(Modifier.fillMaxWidth()).heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text(assets.firstOrNull{it.id==assetId}?.title?:"Все вещи")};DropdownMenu(expanded=assetsExpanded,onDismissRequest={assetsExpanded=false}){DropdownMenuItem(text={Text("Все вещи")},onClick={assetId=null;assetsExpanded=false});assets.forEach{a->DropdownMenuItem(text={Text(a.title)},onClick={assetId=a.id;assetsExpanded=false})}}}
        Row(horizontalArrangement=Arrangement.spacedBy(UiSpacing.small)){Metric("Выполнено",done.size.toString(),Modifier.weight(1f));Metric("Вовремя",if(scheduled.isEmpty())"—" else "${scheduled.count{it.completed<=it.scheduled!!}*100/scheduled.size}%",Modifier.weight(1f))}
        Row(horizontalArrangement=Arrangement.spacedBy(UiSpacing.small)){Metric("Расходы",if(costs.isEmpty())"—" else Money.rubles(total),Modifier.weight(1f));Metric("Пропущено",filtered.count{it.skipped}.toString(),Modifier.weight(1f))}
        if(goals.isNotEmpty())Text("Записей прогресса целей: "+goals.size,style=MaterialTheme.typography.bodyMedium)
        TextButton(onClick={showTiming=!showTiming},modifier=Modifier.testTag("deadline-statistics")){Text(if(showTiming)"Скрыть соблюдение сроков" else "Подробнее о сроках")}
        if(showTiming)OutlinedCard{Column(Modifier.fillMaxWidth().padding(UiSpacing.card),verticalArrangement=Arrangement.spacedBy(UiSpacing.tiny)){
            Text("Вовремя: "+timing.onTime+" · с опозданием: "+timing.late)
            Text("Просрочено сейчас: "+overdue)
            if(timing.late>0)Text("Среднее опоздание: "+String.format(Locale.forLanguageTag("ru"),"%.1f",timing.averageLateDays)+" дн.")
            Text("По назначенным датам выполненных дел. Внутридневные события учитываются в общем числе выполнений, но не в статистике опозданий по дням. Дела без срока и пропуски не учитываются. Текущая просрочка не зависит от периода.",style=MaterialTheme.typography.bodySmall)
        }}
        Card{Column(Modifier.fillMaxWidth().padding(UiSpacing.card),verticalArrangement=Arrangement.spacedBy(UiSpacing.small)){Text("Время",style=MaterialTheme.typography.titleMedium);Text("Фактическое: ${actual/60} ч ${actual%60} мин");Text("По оценке: ${estimated/60} ч ${estimated%60} мин");Text("Расходы указаны в ${costs.size} из ${done.size} выполнений.",style=MaterialTheme.typography.bodySmall)}}
        if(done.isEmpty())Text("За выбранный период пока нет выполненных дел. Попробуй изменить фильтры.")
        else{
            Text("Выполнения по категориям",style=MaterialTheme.typography.titleLarge)
            done.groupingBy{it.category}.eachCount().entries.sortedByDescending{it.value}.forEach{(name,n)->Text("$name · $n");LinearProgressIndicator(progress={n.toFloat()/done.size},modifier=Modifier.fillMaxWidth().height(UiSpacing.graph))}
            if(total>0){Text("Расходы по категориям",style=MaterialTheme.typography.titleLarge);costs.groupBy{it.category}.mapValues{(_,rows)->rows.sumOf{it.costMinor!!}}.entries.sortedByDescending{it.value}.forEach{(name,n)->Text("$name · "+Money.rubles(n));LinearProgressIndicator(progress={n.toFloat()/total.toFloat()},modifier=Modifier.fillMaxWidth().height(UiSpacing.graph),color=MaterialTheme.colorScheme.tertiary)}}
            Text("Выполнено по дням · последние 7 дней",style=MaterialTheme.typography.titleMedium)
            val dates=(6 downTo 0).map{today.minusDays(it.toLong())}
            val counts=dates.map{d->done.count{it.completed==d.toString()}}
            val max=(counts.maxOrNull()?:0).coerceAtLeast(1)
            dates.zip(counts).forEach{(date,n)->Row(horizontalArrangement=Arrangement.spacedBy(UiSpacing.small),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){Text(date.format(DateTimeFormatter.ofPattern("dd.MM")),Modifier.width(UiSpacing.touch));LinearProgressIndicator(progress={n.toFloat()/max},modifier=Modifier.weight(1f).height(UiSpacing.graph));Text(n.toString())}}
        }
    }
}
@Composable private fun Metric(label:String,value:String,modifier:Modifier=Modifier){
    Card(modifier=modifier,colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.secondaryContainer)){Column(Modifier.fillMaxWidth().padding(UiSpacing.card)){Text(label,style=MaterialTheme.typography.labelMedium);Text(value,style=MaterialTheme.typography.titleLarge)}}
}
