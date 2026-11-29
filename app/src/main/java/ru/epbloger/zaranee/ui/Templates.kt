package ru.epbloger.zaranee.ui

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import ru.epbloger.zaranee.data.*
import ru.epbloger.zaranee.domain.*
import java.time.LocalDate

@Serializable internal data class TaskTemplate(val id:String,val title:String,val category:String,val days:Int?,val minutes:Int,val review:Boolean){
    fun toTask(today:LocalDate):Task=Task(title=title,mode=if(days==null)Mode.UNSCHEDULED.name else Mode.RELATIVE.name,anchor=today.toString(),interval=days?:1,unit=UnitOfTime.DAY.name,due=if(days==null)null else today.toString(),category=category,minutes=minutes)
}
internal object TemplateCatalog{
    fun load(context:Context):List<TaskTemplate> = context.assets.open("templates.json").bufferedReader(Charsets.UTF_8).use{Json.decodeFromString<List<TaskTemplate>>(it.readText())}
}
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun TemplatePanel(templates:List<TaskTemplate>,onPick:(TaskTemplate)->Unit,onBulk:(List<TaskTemplate>)->Unit,personalContent:@Composable ()->Unit={}){
    var query by rememberSaveable{mutableStateOf("")}
    var category by rememberSaveable{mutableStateOf("Все")}
    var limit by rememberSaveable{mutableIntStateOf(24)}
    var picked by rememberSaveable{mutableStateOf("")}
    var confirm by rememberSaveable{mutableStateOf(false)}
    var seasonalOpen by rememberSaveable{mutableStateOf(false)}
    val seasonal=remember(templates,LocalDate.now().monthValue){val ids=SeasonalIdeas.ids(LocalDate.now().monthValue);templates.filter{it.id in ids}}
    val selected=picked.split(",").filter{it.isNotBlank()}.toSet()
    val filtered=templates.filter{(category=="Все"||it.category==category)&&it.title.lowercase().replace('ё','е').contains(query.lowercase().replace('ё','е'))}
    Column(verticalArrangement=Arrangement.spacedBy(UiSpacing.normal)){
        Text("Шаблоны",style=MaterialTheme.typography.headlineMedium)
        personalContent()
        Text("${templates.size} готовых идей. Сроки можно изменить перед сохранением.")
        if(seasonal.isNotEmpty()){
            TextButton(onClick={seasonalOpen=!seasonalOpen},modifier=Modifier.fillMaxWidth()){Text(if(seasonalOpen)"Скрыть идеи на сезон" else "Идеи на сезон")}
            if(seasonalOpen){
                Text("Подойдут не всем: проверь местный климат и свои вещи.",style=MaterialTheme.typography.bodySmall)
                seasonal.forEach{idea->OutlinedButton(onClick={onPick(idea)},modifier=(Modifier.fillMaxWidth()).heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text(idea.title)}}
            }
        }
        OutlinedTextField(query,{query=it.take(200);limit=24},label={Text("Найти шаблон")},singleLine=true,modifier=Modifier.fillMaxWidth())
        FlowRow(horizontalArrangement=Arrangement.spacedBy(UiSpacing.tiny)){(listOf("Все")+templates.map{it.category}.distinct()).forEach{c->FilterChip(selected=category==c,onClick={category=c;limit=24},label={Text(c)})}}
        if(selected.isNotEmpty())Button(onClick={confirm=true},modifier=(Modifier.fillMaxWidth()).heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Добавить выбранные · ${selected.size}")}
        filtered.take(limit).forEach{t->Card{Row(Modifier.fillMaxWidth().padding(UiSpacing.card),verticalAlignment=Alignment.CenterVertically){
            Checkbox(checked=t.id in selected,onCheckedChange={on->picked=(if(on)selected+t.id else selected-t.id).joinToString(",")})
            Column(Modifier.weight(1f)){Text(t.title,style=MaterialTheme.typography.titleMedium);Text(if(t.days==null)"Без срока · настрой сам" else "Примерно каждые ${t.days} дн. · ${t.minutes} мин",style=MaterialTheme.typography.bodySmall);if(t.review)Text("Уточни подходящий срок",style=MaterialTheme.typography.labelSmall)}
            TextButton(onClick={onPick(t)}){Text("Открыть")}
        }}}
        if(filtered.size>limit)OutlinedButton(onClick={limit+=24},modifier=(Modifier.fillMaxWidth()).heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Показать ещё")}
        if(filtered.isEmpty())Text("Ничего не найдено. Попробуй другой запрос.")
    }
    if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text("Добавить ${selected.size} дел?")},text={Text("Дела со сроком начнутся сегодня. Периодичность примерная: проверь регламент техники, рекомендации специалиста и реальные даты платежей. Шаблоны без срока можно настроить позже.")},confirmButton={Button(onClick={confirm=false;onBulk(templates.filter{it.id in selected})},modifier=Modifier.heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Добавить")}},dismissButton={TextButton(onClick={confirm=false}){Text("Отмена")}})
}
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun FreeTimeDialog(tasks:List<Task>,assets:List<Asset>,today:LocalDate,onClose:()->Unit,onTask:(String)->Unit){
    var minutes by rememberSaveable{mutableIntStateOf(15)}
    val eligible=tasks.filter{!it.deleted&&!it.closed&&!it.paused&&(isDue(it,today,assets)||it.due==null&&it.counterStep==null)}
    val selected=selectTasks(minutes,eligible.map{t->Candidate(t.id,t.minutes,when{t.due!=null&&t.due<today.toString()->3;isDue(t,today,assets)->2;else->1})})
    AlertDialog(onDismissRequest=onClose,title={Text("Есть свободное время?")},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(UiSpacing.small)){
        Text("Выбери, сколько минут у тебя есть. Подберём актуальные дела.")
        FlowRow(horizontalArrangement=Arrangement.spacedBy(UiSpacing.tiny)){listOf(5,15,30,60).forEach{m->FilterChip(selected=minutes==m,onClick={minutes=m},label={Text(m.toString())})}}
        Text("Подходящие дела · ${selected.sumOf{it.minutes}} мин")
        if(selected.isEmpty())Text("Нет подходящих дел на это время.")
        selected.take(20).forEach{c->val task=eligible.first{it.id==c.id};OutlinedCard(onClick={onTask(c.id)}){Row(Modifier.fillMaxWidth().padding(UiSpacing.card)){Text(task.title,Modifier.weight(1f));Text("${task.minutes} мин")}}}
    }},confirmButton={TextButton(onClick=onClose){Text("Готово")}})
}
