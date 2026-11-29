package ru.epbloger.zaranee.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import ru.epbloger.zaranee.domain.Money
import ru.epbloger.zaranee.domain.AssetDraft
import ru.epbloger.zaranee.domain.GoalPeriod
import ru.epbloger.zaranee.domain.TaskProgress
import ru.epbloger.zaranee.domain.CounterForecast
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.epbloger.zaranee.data.*
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun isDue(task:Task,today:LocalDate,assets:List<Asset>):Boolean{
    if(task.deleted||task.closed||task.paused)return false
    return (if(task.intradayTimes!=null)task.dailyDate(today)==today else task.due?.let{it<=today.toString()}==true) || counterDue(task,assets.firstOrNull{it.id==task.assetId})
}
internal fun counterDue(task:Task,asset:Asset?):Boolean{
    val reading=asset?.reading?:return false
    val base=task.counterBase?:return false
    val step=task.counterStep?:return false
    return reading>=base&&reading-base>=step
}
internal fun counterLabel(t:Task,a:Asset):String?{
    val reading=a.reading?:return null
    val base=t.counterBase?:return null
    val step=t.counterStep?:return null
    val remaining=TaskProgress.counterRemaining(base,step,reading)?:return null
    return if(remaining==0L)"Пора обслужить · по счётчику" else "Осталось $remaining ${a.counterUnit}"
}
@Composable internal fun CalendarPanel(tasks:List<Task>,assets:List<Asset>,today:LocalDate,dao:TaskDao,onTask:(String)->Unit){
    var monthKey by rememberSaveable{mutableStateOf(YearMonth.from(today).toString())}
    var selected by rememberSaveable{mutableStateOf(today.toString())}
    val month=YearMonth.parse(monthKey)
    val title=month.format(DateTimeFormatter.ofPattern("LLLL yyyy",Locale.forLanguageTag("ru")))
    val active=remember(tasks){tasks.filterNot{it.closed||it.deleted||it.paused}}
    var dayLimit by rememberSaveable(selected){mutableIntStateOf(30)}
    val assetsById=remember(assets){assets.associateBy{it.id}}
    val projections=remember(active,month,today){active.flatMap{task->if(task.goalTarget!=null)(1..month.lengthOfMonth()).map{month.atDay(it)}.filter{it>=maxOf(today,LocalDate.parse(task.anchor))&&it<=today.plusDays(366)&&task.goalPeriod(it).end==it}.map{task to ru.epbloger.zaranee.domain.CalendarOccurrence(it,it>today)}else if(task.intradayTimes!=null)(1..month.lengthOfMonth()).map{month.atDay(it)}.filter{it>=maxOf(today,LocalDate.parse(task.anchor))&&it<=today.plusDays(366)&&task.dailyDate(it)==it}.map{task to ru.epbloger.zaranee.domain.CalendarOccurrence(it,it>today)}else ru.epbloger.zaranee.domain.CalendarProjection.dates(task.rule(),task.due?.let(LocalDate::parse),task.originalDue?.let(LocalDate::parse),today,month.atDay(1),month.atEndOfMonth()).map{occurrence->task to occurrence}}}
    val byDate=remember(projections){projections.groupBy{it.second.date.toString()}}
    val counts=remember(byDate){byDate.mapValues{it.value.size}}
    Column(verticalArrangement=Arrangement.spacedBy(UiSpacing.normal)){
        Text("Календарь",style=MaterialTheme.typography.headlineMedium)
        Card{Column(Modifier.fillMaxWidth().padding(UiSpacing.card),verticalArrangement=Arrangement.spacedBy(UiSpacing.tiny)){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
                IconButton(enabled=month>YearMonth.of(1900,1),onClick={monthKey=month.minusMonths(1).toString();selected=month.minusMonths(1).atDay(1).toString()}){Icon(Icons.Default.ChevronLeft,"Предыдущий месяц")}
                Text(title.replaceFirstChar{it.titlecase()},modifier=Modifier.weight(1f),style=MaterialTheme.typography.titleMedium,textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                IconButton(enabled=month<YearMonth.of(9999,12),onClick={monthKey=month.plusMonths(1).toString();selected=month.plusMonths(1).atDay(1).toString()}){Icon(Icons.Default.ChevronRight,"Следующий месяц")}
            }
            Row(Modifier.fillMaxWidth()){listOf("Пн","Вт","Ср","Чт","Пт","Сб","Вс").forEach{day->Box(Modifier.weight(1f),contentAlignment=Alignment.Center){Text(day,style=MaterialTheme.typography.labelSmall)}}}
            val offset=month.atDay(1).dayOfWeek.value-1
            val rows=(offset+month.lengthOfMonth()+6)/7
            repeat(rows){week->
                Row(Modifier.fillMaxWidth()){
                    repeat(7){col->
                        val day=week*7+col-offset+1
                        if(day !in 1..month.lengthOfMonth())Spacer(Modifier.weight(1f).height(UiSpacing.touch))else{
                            val date=month.atDay(day).toString()
                            val count=counts[date]?:0
                            val chosen=selected==date
                            val isToday=date==today.toString()
                            Surface(onClick={selected=date},modifier=Modifier.weight(1f).heightIn(min=UiSpacing.touch).semantics{
                                contentDescription=LocalDate.parse(date).format(DateTimeFormatter.ofPattern("d MMMM yyyy",Locale.forLanguageTag("ru")))+", дел: "+count
                            }.testTag("calendar-day-"+date),shape=MaterialTheme.shapes.small,color=MaterialTheme.colorScheme.surface){
                                Column(Modifier.fillMaxWidth().padding(vertical=UiSpacing.tiny),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(UiSpacing.tiny,Alignment.CenterVertically)){
                                    Surface(shape=CircleShape,color=if(chosen)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                                        border=if(isToday&&!chosen)BorderStroke(1.dp,MaterialTheme.colorScheme.primary)else null){
                                        Box(Modifier.sizeIn(minWidth=32.dp,minHeight=32.dp).padding(horizontal=UiSpacing.tiny,vertical=UiSpacing.hairline),contentAlignment=Alignment.Center){
                                            Text(day.toString(),maxLines=1,color=if(chosen)MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,style=MaterialTheme.typography.labelLarge)
                                        }
                                    }
                                    Box(Modifier.size(UiSpacing.marker).background(if(count>0)MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent,CircleShape))
                                }
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(UiSpacing.tiny)){Box(Modifier.size(UiSpacing.marker).background(MaterialTheme.colorScheme.primary,CircleShape));Text("Есть дела",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)};TextButton(onClick={monthKey=YearMonth.from(today).toString();selected=today.toString()}){Text("Сегодня")}}
        }}
        Text(LocalDate.parse(selected).format(DateTimeFormatter.ofPattern("d MMMM",Locale.forLanguageTag("ru"))),style=MaterialTheme.typography.titleLarge)
        val dayTasks=byDate[selected].orEmpty()
        if(dayTasks.isNotEmpty())Text("Дел: "+dayTasks.size,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        if(dayTasks.isEmpty())Text("На этот день нет назначенных дел.")
        dayTasks.take(dayLimit).forEach{(t,occurrence)->OutlinedCard(onClick={onTask(t.id)}){Column(Modifier.fillMaxWidth().padding(UiSpacing.card)){Text(t.title,style=MaterialTheme.typography.titleMedium);if(t.intradayTimes!=null)Text(t.dailySlots().joinToString(" · ",transform=::intradayTime),style=MaterialTheme.typography.bodySmall);if(occurrence.projected)Text("Ориентировочно",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.tertiary);Text("${t.minutes} мин · ${t.category}");t.assetId?.let{assetsById[it]}?.let{Text(it.title)}}}}
        if(dayTasks.size>dayLimit)OutlinedButton(onClick={dayLimit+=30},modifier=(Modifier.fillMaxWidth()).heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Показать ещё · "+(dayTasks.size-dayLimit))}
        Text("Ближайший срок — назначенный. Последующие повторения на год вперёд — ориентировочные; они могут измениться после выполнения или переноса.",style=MaterialTheme.typography.bodySmall)
        CalendarExportPanel(dao,active.any{it.due!=null})
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun AssetsPanel(assets:List<Asset>,tasks:List<Task>,dao:TaskDao,today:LocalDate,onNewTask:(String)->Unit,onTask:(String)->Unit){
    var add by rememberSaveable{mutableStateOf(false)}
    var editId by rememberSaveable{mutableStateOf<String?>(null)}
    var readingId by rememberSaveable{mutableStateOf<String?>(null)}
    var draftEpoch by rememberSaveable{mutableLongStateOf(-1L)}
    var expandedId by rememberSaveable{mutableStateOf<String?>(null)}
    var showArchived by rememberSaveable{mutableStateOf(false)}
    var assetQuery by rememberSaveable{mutableStateOf("")}
    var assetLimit by rememberSaveable{mutableIntStateOf(25)}
    var linkedLimit by rememberSaveable(expandedId){mutableIntStateOf(25)}
    val linkedByAsset=remember(tasks){tasks.groupBy{it.assetId}}
    val visibleAssets=remember(assets,showArchived,assetQuery){val q=ru.epbloger.zaranee.domain.TaskSearchIndex.normalize(assetQuery).trim();assets.filter{a->(!a.archived||showArchived)&&ru.epbloger.zaranee.domain.TaskSearchIndex.normalize(a.title+" "+a.model+" "+a.serial+" "+a.storagePlace.orEmpty()+" "+a.consumables.orEmpty()+" "+a.partNumber.orEmpty()).contains(q)}}
    var error by rememberSaveable{mutableStateOf<String?>(null)}
    var notice by rememberSaveable{mutableStateOf<String?>(null)}
    val scope=rememberCoroutineScope()
    val reminderContext=androidx.compose.ui.platform.LocalContext.current
    var busy by remember{mutableStateOf(false)}
    fun action(expectedEpoch:Long=ru.epbloger.zaranee.notifications.Reminders.epoch(reminderContext),block:suspend ()->Unit){if(busy)return;busy=true;scope.launch{try{ru.epbloger.zaranee.notifications.Reminders.withDataLock{if(ru.epbloger.zaranee.notifications.Reminders.epoch(reminderContext)==expectedEpoch)block()else error="Данные изменились. Открой вещь заново."}}catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){error="Не удалось сохранить. Проверь введённые данные."}finally{busy=false}}}
    Column(verticalArrangement=Arrangement.spacedBy(UiSpacing.normal)){
        Text("Мои вещи",style=MaterialTheme.typography.headlineMedium)
        Button(enabled=!busy,onClick={draftEpoch=ru.epbloger.zaranee.notifications.Reminders.epoch(reminderContext);add=true},modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch).testTag("asset-add"),shape=UiSpacing.buttonShape){Icon(Icons.Default.Add,null);Spacer(Modifier.width(UiSpacing.small));Text("Добавить вещь")}
        if(assets.isEmpty())Text("Добавь автомобиль, технику или другую вещь, чтобы вести историю обслуживания.")
        if(assets.size>5||assetQuery.isNotBlank())OutlinedTextField(assetQuery,{assetQuery=it.take(200);assetLimit=25},label={Text("Найти вещь")},singleLine=true,modifier=Modifier.fillMaxWidth())
        if(assets.any{it.archived})FilterChip(selected=showArchived,onClick={showArchived=!showArchived;assetLimit=25},label={Text("Показать архивные")})
        if(assets.isNotEmpty()&&visibleAssets.isEmpty())Text("Нет подходящих вещей.")
        visibleAssets.take(assetLimit).forEach{a->
            val linked=linkedByAsset[a.id].orEmpty()
            Card{Column(Modifier.fillMaxWidth().padding(UiSpacing.card),verticalArrangement=Arrangement.spacedBy(UiSpacing.small)){
                Row(verticalAlignment=Alignment.CenterVertically){Icon(Icons.Default.Inventory2,null);Spacer(Modifier.width(UiSpacing.small));Text(a.title,Modifier.weight(1f),style=MaterialTheme.typography.titleLarge);IconButton(onClick={expandedId=if(expandedId==a.id)null else a.id}){Icon(if(expandedId==a.id)Icons.Default.ExpandLess else Icons.Default.ExpandMore,"Подробнее")}}
                if(a.model.isNotBlank())Text(a.model)
                if(a.archived)Text("В архиве")
                a.warrantyUntil?.let{Text("Гарантия до: $it",color=if(it<=LocalDate.now().toString())MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)}
                a.reading?.let{Text("$it ${a.counterUnit}",style=MaterialTheme.typography.headlineSmall)}
                Text("Дел обслуживания: ${linked.size}")
                if(!a.archived){
                    if(a.counterUnit.isNotBlank())OutlinedButton(enabled=!busy,onClick={draftEpoch=ru.epbloger.zaranee.notifications.Reminders.epoch(reminderContext);readingId=a.id},modifier=(Modifier.fillMaxWidth()).heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Добавить показание")}
                    Button(enabled=!busy,onClick={onNewTask(a.id)},modifier=(Modifier.fillMaxWidth()).heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Добавить обслуживание")}
                }
                if(expandedId==a.id){
                    AttachmentPanel(a,dao)
                    OutlinedButton(enabled=!busy,onClick={draftEpoch=ru.epbloger.zaranee.notifications.Reminders.epoch(reminderContext);editId=a.id},modifier=(Modifier.fillMaxWidth()).heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Редактировать вещь")}
                    if(!a.archived&&a.warrantyUntil!=null)OutlinedButton(enabled=!busy,onClick={action{if(dao.warrantyReminder(a.id,a.revision))notice="Напоминание о гарантии настроено за 14 дней до окончания." else error="Не удалось настроить напоминание."}},modifier=(Modifier.fillMaxWidth()).heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Напомнить об окончании гарантии")}
                    if(a.serial.isNotBlank())Text("Серийный номер: "+a.serial)
                    a.storagePlace?.takeIf{it.isNotBlank()}?.let{Text("Место хранения: "+it)}
                    a.consumables?.takeIf{it.isNotBlank()}?.let{Text("Расходники: "+it)}
                    a.partNumber?.takeIf{it.isNotBlank()}?.let{Text("Артикул: "+it)}
                    a.purchaseCostMinor?.let{Text("Стоимость покупки: "+Money.rubles(it))}
                    if(a.notes.isNotBlank())Text(a.notes)
                    a.purchaseDate?.let{Text("Дата покупки: $it")}
                    val readings by remember(dao,a.id){dao.readings(a.id)}.collectAsState(initial=emptyList())
                    val zone=java.time.ZoneId.systemDefault()
                    val rate=remember(readings,a.reading,today,zone){
                        a.reading?.let{current->CounterForecast.rate(readings.map{r->CounterForecast.Sample(java.time.Instant.ofEpochMilli(r.recordedAt).atZone(zone).toLocalDate(),r.value)},current,today)}
                    }
                    linked.take(linkedLimit).forEach{t->OutlinedCard(onClick={onTask(t.id)}){Column(Modifier.fillMaxWidth().padding(UiSpacing.card)){
                        Text(t.title)
                        TaskDeadline(t,today,a)
                        counterLabel(t,a)?.let{Text(it,style=MaterialTheme.typography.bodySmall)}
                        if(!a.archived&&!t.closed&&!t.paused){
                            val estimate=CounterForecast.date(rate,t.counterBase,t.counterStep,today)
                            if(estimate!=null&&(t.due==null||estimate.toString()<t.due))Text("По счётчику ориентировочно: "+estimate.format(DateTimeFormatter.ofPattern("d MMMM yyyy",Locale.forLanguageTag("ru"))),modifier=Modifier.testTag("counter-forecast-"+t.id),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }}}
                    if(linked.size>linkedLimit)TextButton(onClick={linkedLimit+=25}){Text("Показать ещё дела")}
                    if(rate!=null&&linked.any{!it.closed&&!it.paused&&it.counterStep!=null})Text("Прогноз по недавним показаниям. Он не меняет назначенные сроки и напоминания.",style=MaterialTheme.typography.bodySmall)
                    if(readings.isNotEmpty()){Text("История показаний",style=MaterialTheme.typography.titleMedium);readings.take(10).forEach{r->Text("${r.value} ${a.counterUnit} · "+java.time.Instant.ofEpochMilli(r.recordedAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate())}}
                    TextButton(enabled=!busy,onClick={action{if(!dao.archiveAsset(a.id,a.revision,!a.archived))error="Вещь уже изменена. Попробуй снова."}}){Text(if(a.archived)"Вернуть из архива" else "В архив")}
                }
            }}
        }
        if(visibleAssets.size>assetLimit)OutlinedButton(onClick={assetLimit+=25},modifier=(Modifier.fillMaxWidth()).heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Показать ещё · "+(visibleAssets.size-assetLimit))}
    }
    if(add)AssetEditor(saving=busy,onClose={add=false},onSave={a->action(draftEpoch){dao.insertAsset(a);add=false}})
    val editing=assets.firstOrNull{it.id==editId}
    if(editing!=null)key(editing.id){AssetEditor(initial=editing,saving=busy,onClose={editId=null},onSave={a->action(draftEpoch){if(dao.editAsset(a,a.revision))editId=null else error="Вещь уже изменена. Открой её заново."}})}
    val a=assets.firstOrNull{it.id==readingId}
    if(a!=null)key(a.id){
        val readingRevision=rememberSaveable{a.revision}
        var value by rememberSaveable{mutableStateOf(a.reading?.toString().orEmpty())}
        val parsed=value.toLongOrNull()
        val valid=parsed!=null&&parsed>=0&&(a.reading==null||parsed>=a.reading)
        AlertDialog(onDismissRequest={if(!busy)readingId=null},title={Text("Новое показание")},text={OutlinedTextField(value,{value=it.take(24)},label={Text(a.counterUnit)},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),isError=!valid,supportingText={if(!valid)Text(if(value.isBlank())"Укажи новое показание." else "Введи число не меньше предыдущего.")})},confirmButton={Button(enabled=valid&&!busy,onClick={action(draftEpoch){if(dao.addReading(a.id,readingRevision,parsed!!)){readingId=null;ru.epbloger.zaranee.notifications.Reminders.refresh(reminderContext)} else error="Вещь уже изменена. Попробуй снова."}},modifier=Modifier.heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Сохранить")}},dismissButton={TextButton(enabled=!busy,onClick={readingId=null}){Text("Отмена")}})
    }
    notice?.let{message->AlertDialog(onDismissRequest={notice=null},title={Text("Готово")},text={Text(message)},confirmButton={TextButton(onClick={notice=null}){Text("Понятно")}})}
    error?.let{message->AlertDialog(onDismissRequest={error=null},title={Text("Не удалось выполнить действие")},text={Text(message)},confirmButton={TextButton(onClick={error=null}){Text("Понятно")}})}
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun AssetEditor(initial:Asset?=null,saving:Boolean=false,onClose:()->Unit,onSave:(Asset)->Unit){
    val draftId=rememberSaveable{initial?.id?:java.util.UUID.randomUUID().toString()}
    val revision=rememberSaveable{initial?.revision?:0L}
    var title by rememberSaveable{mutableStateOf(initial?.title.orEmpty())}
    var model by rememberSaveable{mutableStateOf(initial?.model.orEmpty())}
    var serial by rememberSaveable{mutableStateOf(initial?.serial.orEmpty())}
    var place by rememberSaveable{mutableStateOf(initial?.storagePlace.orEmpty())}
    var consumables by rememberSaveable{mutableStateOf(initial?.consumables.orEmpty())}
    var partNumber by rememberSaveable{mutableStateOf(initial?.partNumber.orEmpty())}
    var cost by rememberSaveable{mutableStateOf(initial?.purchaseCostMinor?.let{java.math.BigDecimal.valueOf(it,2).toPlainString()}.orEmpty())}
    var notes by rememberSaveable{mutableStateOf(initial?.notes.orEmpty())}
    var unit by rememberSaveable{mutableStateOf(initial?.counterUnit.orEmpty())}
    var reading by rememberSaveable{mutableStateOf(initial?.reading?.toString().orEmpty())}
    var bought by rememberSaveable{mutableStateOf(initial?.purchaseDate)}
    var warranty by rememberSaveable{mutableStateOf(initial?.warrantyUntil)}
    var picker by rememberSaveable{mutableIntStateOf(0)}
    val parsed=reading.toLongOrNull()
    val amount=Money.parse(cost)
    val detailsValid=AssetDraft.detailsValid(model,serial,notes,cost,bought,warranty)&&listOf(place,consumables,partNumber).all{it.length<=200}
    val counterValid=AssetDraft.counterValid(unit,reading)
    val valid=AssetDraft.titleValid(title)&&detailsValid&&counterValid
    var detailsOpen by rememberSaveable{mutableStateOf(initial!=null&&(model.isNotBlank()||serial.isNotBlank()||place.isNotBlank()||consumables.isNotBlank()||partNumber.isNotBlank()||cost.isNotBlank()||notes.isNotBlank()||bought!=null||warranty!=null))}
    var counterOpen by rememberSaveable{mutableStateOf(false)}
    val showDetails=detailsOpen||!detailsValid
    val showCounter=counterOpen||!counterValid||unit.isNotBlank()
    val draft=draftFingerprint(title,model,serial,cost,notes,unit,reading,bought,warranty,place,consumables,partNumber)
    val initialDraft=rememberSaveable{draft}
    var discard by rememberSaveable{mutableStateOf(false)}
    val dismiss={if(!saving){if(draft!=initialDraft)discard=true else onClose()}}
    AlertDialog(onDismissRequest=dismiss,title={Text(if(initial==null)"Новая вещь" else "Редактировать вещь")},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(UiSpacing.small)){
        OutlinedTextField(title,{title=it.take(201)},label={Text("Название")},modifier=Modifier.fillMaxWidth().testTag("asset-title"),singleLine=true,isError=title.isBlank()||title.length>200,supportingText={Text(if(title.isBlank())"Укажи название вещи." else if(title.length>200)"Не более 200 символов." else "Обязательное поле")})
        if(initial==null)Text("Например, автомобиль, кофемашина или фильтр воды.",style=MaterialTheme.typography.bodySmall)
        TextButton(onClick={detailsOpen=!showDetails},enabled=detailsValid,modifier=Modifier.testTag("asset-details")){Text(if(!detailsValid)"Исправь данные о вещи" else if(showDetails)"Скрыть детали" else "Добавить данные о вещи")}
        if(showDetails){
        OutlinedTextField(model,{model=it.take(201)},label={Text("Модель (необязательно)")},singleLine=true,isError=model.length>200,supportingText={if(model.length>200)Text("Не более 200 символов")})
        OutlinedTextField(serial,{serial=it.take(201)},label={Text("Серийный номер")},singleLine=true,isError=serial.length>200,supportingText={if(serial.length>200)Text("Не более 200 символов")})
        OutlinedTextField(place,{place=it.take(201)},label={Text("Место хранения")},modifier=Modifier.fillMaxWidth(),singleLine=true,isError=place.length>200,supportingText={if(place.length>200)Text("Не более 200 символов.")})
        OutlinedTextField(consumables,{consumables=it.take(201)},label={Text("Расходники")},modifier=Modifier.fillMaxWidth(),singleLine=true,isError=consumables.length>200,supportingText={if(consumables.length>200)Text("Не более 200 символов.")})
        OutlinedTextField(partNumber,{partNumber=it.take(201)},label={Text("Артикул запчасти")},modifier=Modifier.fillMaxWidth(),singleLine=true,isError=partNumber.length>200,supportingText={if(partNumber.length>200)Text("Не более 200 символов.")})
        OutlinedTextField(cost,{cost=it.take(24)},label={Text("Стоимость покупки, ₽")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true,isError=cost.isNotBlank()&&amount==null,supportingText={if(cost.isNotBlank()&&amount==null)Text("Укажи корректную сумму, например 250,50.")})
        OutlinedTextField(notes,{notes=it.take(2001)},label={Text("Заметки")},minLines=2,maxLines=4,isError=notes.length>2000,supportingText={if(notes.length>2000)Text("Не более 2000 символов")})
        OutlinedButton(onClick={picker=1},modifier=Modifier.heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Куплена: "+(bought?:"не указано"))}
        OutlinedButton(onClick={picker=2},modifier=Modifier.heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Гарантия до: "+(warranty?:"не указано"))}
        if(bought!=null&&warranty!=null&&warranty!!<bought!!)Text("Гарантия не может закончиться до покупки.",color=MaterialTheme.colorScheme.error)
        }
        if(initial==null){
            TextButton(onClick={counterOpen=!showCounter},enabled=counterValid&&unit.isBlank(),modifier=Modifier.testTag("asset-counter")){Text(if(showCounter)"Счётчик" else "Добавить счётчик")}
            if(showCounter){Text("Для обслуживания по пробегу, часам или другим показаниям.",style=MaterialTheme.typography.bodySmall)
            OutlinedTextField(unit,{unit=it.take(41);if(it.isBlank())reading=""},label={Text("Единица, например км")},modifier=Modifier.fillMaxWidth().testTag("asset-unit"),singleLine=true,isError=unit.length>40,supportingText={if(unit.length>40)Text("Не более 40 символов")})
            if(unit.isNotBlank())OutlinedTextField(reading,{reading=it.take(24)},label={Text("Текущее показание")},modifier=Modifier.fillMaxWidth().testTag("asset-reading"),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true,isError=parsed==null||parsed<0,supportingText={if(parsed==null||parsed<0)Text("Введи целое число от 0")})
            }
        }else if(unit.isNotBlank())Text("Счётчик: "+reading+" "+unit+". Показания меняются в карточке вещи.",style=MaterialTheme.typography.bodySmall)
    }},confirmButton={Button(modifier=(Modifier.testTag("asset-save")).heightIn(min=UiSpacing.touch),enabled=valid&&!saving,onClick={onSave(Asset(id=draftId,title=title.trim(),model=model.trim(),purchaseDate=bought,warrantyUntil=warranty,counterUnit=unit.trim(),reading=parsed,revision=revision,serial=serial.trim(),purchaseCostMinor=amount,notes=notes.trim(),storagePlace=place.trim().ifBlank{null},consumables=consumables.trim().ifBlank{null},partNumber=partNumber.trim().ifBlank{null}))},shape=UiSpacing.buttonShape){Text("Сохранить")}},dismissButton={TextButton(enabled=!saving,onClick=dismiss){Text("Отмена")}})
    if(discard)DiscardDraftDialog(onKeep={discard=false},onDiscard={discard=false;onClose()})
    if(picker!=0){
        val existing=(if(picker==1)bought else warranty)?.let(LocalDate::parse)
        val state=rememberDatePickerState(initialSelectedDateMillis=existing?.atStartOfDay(java.time.ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),yearRange=1900..9999)
        DatePickerDialog(onDismissRequest={picker=0},confirmButton={TextButton(enabled=state.selectedDateMillis!=null,onClick={val d=java.time.Instant.ofEpochMilli(state.selectedDateMillis!!).atZone(java.time.ZoneOffset.UTC).toLocalDate().toString();if(picker==1)bought=d else warranty=d;picker=0}){Text("Выбрать")}},dismissButton={TextButton(onClick={if(picker==1)bought=null else warranty=null;picker=0}){Text("Очистить")}}){DatePicker(state)}
    }
}
