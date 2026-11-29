package ru.epbloger.zaranee.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.launch
import ru.epbloger.zaranee.data.Task
import ru.epbloger.zaranee.data.TaskDao
import ru.epbloger.zaranee.domain.TaskSearchIndex
import ru.epbloger.zaranee.notifications.Reminders

@Composable internal fun CategoryManagementRow(name:String,categories:List<String>,dao:TaskDao,onChanged:()->Unit){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var operation by remember(name){mutableIntStateOf(0)}
    var value by remember(name){mutableStateOf(name)}
    var epoch by remember(name){mutableLongStateOf(-1)}
    var busy by remember(name){mutableStateOf(false)}
    var error by remember(name){mutableStateOf<String?>(null)}
    val trimmed=value.trim()
    val target=if(operation==2)"Без категории" else categories.firstOrNull{it!=name&&TaskSearchIndex.normalize(it)==TaskSearchIndex.normalize(trimmed)}?:trimmed
    val valid=target.isNotBlank()&&target.length<=100&&target!=name
    fun apply(){
        if(busy||!valid)return
        busy=true;error=null
        scope.launch{
            try{
                val changed=Reminders.withDataLock{Reminders.epoch(context)==epoch&&dao.reclassifyCategory(name,target)}
                if(changed){operation=0;onChanged()}else error="Категория уже изменилась. Закрой окно и повтори."
            }catch(e:kotlinx.coroutines.CancellationException){throw e}catch(_:Exception){error="Не удалось изменить категорию. Данные сохранены."}finally{busy=false}
        }
    }
    OutlinedCard{Column(Modifier.fillMaxWidth().padding(UiSpacing.card),verticalArrangement=Arrangement.spacedBy(UiSpacing.small)){
        Text(name,style=MaterialTheme.typography.titleMedium)
        OutlinedButton(enabled=!busy,onClick={epoch=Reminders.epoch(context);value=name;error=null;operation=1},modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch).testTag("category-rename-"+name),shape=UiSpacing.buttonShape){Text("Переименовать")}
        OutlinedButton(enabled=!busy,onClick={epoch=Reminders.epoch(context);error=null;operation=2},modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch).testTag("category-delete-"+name),shape=UiSpacing.buttonShape,colors=ButtonDefaults.outlinedButtonColors(contentColor=MaterialTheme.colorScheme.error)){Text("Удалить категорию")}
    }}
    if(operation!=0)AlertDialog(onDismissRequest={if(!busy)operation=0},title={Text(if(operation==1)"Переименовать категорию" else "Удалить категорию?")},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(UiSpacing.small)){
        if(operation==1){
            OutlinedTextField(value,{value=it.take(101)},label={Text("Новое название")},singleLine=true,enabled=!busy,modifier=Modifier.fillMaxWidth().testTag("category-new-name"),isError=!valid,supportingText={if(!valid)Text(if(trimmed.isBlank())"Укажи название." else if(trimmed.length>100)"Не более 100 символов." else "Укажи другое название.")})
            if(valid&&target in categories)Text("Категории будут объединены: «"+target+"».")
        }else Text("Все дела, включая корзину, история и личные шаблоны с категорией «"+name+"» перейдут в «Без категории». Ничего из них не будет удалено.")
        if(operation==1)Text("Новое название применяется к делам, истории и личным шаблонам. Расписание и записи сохранятся.")
        Text("Отмена прежних действий для затронутых дел может стать недоступной.",style=MaterialTheme.typography.bodySmall)
        error?.let{Text(it,color=MaterialTheme.colorScheme.error)}
    }},confirmButton={Button(enabled=valid&&!busy,onClick=::apply,modifier=Modifier.heightIn(min=UiSpacing.touch).testTag("category-confirm"),shape=UiSpacing.buttonShape,colors=if(operation==2)ButtonDefaults.buttonColors(containerColor=MaterialTheme.colorScheme.error,contentColor=MaterialTheme.colorScheme.onError)else ButtonDefaults.buttonColors()){Text(if(operation==1)"Сохранить" else "Удалить")}},dismissButton={TextButton(enabled=!busy,onClick={operation=0}){Text("Отмена")}})
}

@Composable internal fun TrashTaskRow(task:Task,dao:TaskDao,onChanged:()->Unit){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var confirm by remember(task.id){mutableStateOf(false)}
    var busy by remember(task.id){mutableStateOf(false)}
    var error by remember(task.id){mutableStateOf<String?>(null)}
    var epoch by remember(task.id){mutableLongStateOf(-1)}
    var revision by remember(task.id){mutableLongStateOf(-1)}
    fun act(purge:Boolean){
        if(busy)return
        busy=true;error=null
        val e=if(purge)epoch else Reminders.epoch(context)
        val r=if(purge)revision else task.revision
        scope.launch{
            try{
                val ok=Reminders.withDataLock{
                    if(Reminders.epoch(context)!=e)false else if(purge)dao.purgeDeletedTask(task.id,r)else dao.setDeleted(task.id,r,false)
                }
                if(ok){confirm=false;if(purge)TaskPinStore.retain(context,TaskPinStore.read(context)-task.id);onChanged()}else error="Дело изменилось. Повтори действие."
            }catch(e:kotlinx.coroutines.CancellationException){throw e}catch(_:Exception){error="Не удалось сохранить изменения."}finally{busy=false}
        }
    }
    Card{Column(Modifier.fillMaxWidth().padding(UiSpacing.card),verticalArrangement=Arrangement.spacedBy(UiSpacing.small)){
        Text(task.title,style=MaterialTheme.typography.titleMedium)
        Button(enabled=!busy,onClick={act(false)},modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Вернуть")}
        OutlinedButton(enabled=!busy,onClick={epoch=Reminders.epoch(context);revision=task.revision;error=null;confirm=true},modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch).testTag("trash-purge-"+task.id),shape=UiSpacing.buttonShape,colors=ButtonDefaults.outlinedButtonColors(contentColor=MaterialTheme.colorScheme.error)){Text("Удалить навсегда")}
        if(!confirm)error?.let{Text(it,color=MaterialTheme.colorScheme.error)}
    }}
    if(confirm)AlertDialog(onDismissRequest={if(!busy)confirm=false},title={Text("Удалить навсегда?")},text={Column(verticalArrangement=Arrangement.spacedBy(UiSpacing.small)){Text("«"+task.title+"» и только его история будут удалены без возможности вернуть из корзины. Другие дела, вещи и шаблоны останутся. Существующие резервные копии не изменятся.");error?.let{Text(it,color=MaterialTheme.colorScheme.error)}}},confirmButton={Button(enabled=!busy,onClick={act(true)},modifier=Modifier.heightIn(min=UiSpacing.touch).testTag("trash-purge-confirm"),shape=UiSpacing.buttonShape,colors=ButtonDefaults.buttonColors(containerColor=MaterialTheme.colorScheme.error,contentColor=MaterialTheme.colorScheme.onError)){Text("Удалить навсегда")}},dismissButton={TextButton(enabled=!busy,onClick={confirm=false}){Text("Отмена")}})
}
