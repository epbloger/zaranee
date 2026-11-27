package ru.epbloger.zaranee.backup

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.epbloger.zaranee.data.TaskDao
import ru.epbloger.zaranee.notifications.Reminders
import java.io.File
import java.time.LocalDate

@Composable fun BackupPanel(dao:TaskDao){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val safetyFile=remember{File(context.noBackupFilesDir,"before-restore.json")}
    var busy by remember{mutableStateOf(false)}
    var pending by remember{mutableStateOf<BackupSnapshot?>(null)}
    var message by rememberSaveable{mutableStateOf<String?>(null)}
    var clear by rememberSaveable{mutableStateOf(false)}
    var confirmText by rememberSaveable{mutableStateOf("")}
    var safetyExists by remember{mutableStateOf(safetyFile.exists())}
    fun operation(success:String?=null,block:suspend ()->Unit){
        if(busy)return
        busy=true
        scope.launch{
            try{block();if(success!=null)message=success}
            catch(e:kotlinx.coroutines.CancellationException){throw e}
            catch(e:Exception){message="Не удалось выполнить операцию. Проверь файл и свободное место. Если восстановление не удалось, прежние данные сохранены."}
            finally{busy=false;safetyExists=safetyFile.exists()}
        }
    }
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")){uri->
        if(uri!=null)operation("Резервная копия сохранена. Храни её в безопасном месте."){
            val snapshot=dao.snapshot()
            withContext(Dispatchers.IO){val bytes=BackupCodec.encode(snapshot);requireNotNull(context.contentResolver.openOutputStream(uri,"wt")).use{it.write(bytes);it.flush()}}
        }
    }
    val import=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null)operation{pending=withContext(Dispatchers.IO){requireNotNull(context.contentResolver.openInputStream(uri)).use{BackupCodec.decode(BackupCodec.read(it))}}}
    }
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
        Text("Резервные копии",style=MaterialTheme.typography.headlineMedium)
        Text("Сохраняй копию дел, истории, вещей, документов и показаний на случай смены телефона.")
        Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.secondaryContainer)){Text("Копия содержит личные данные и пока не зашифрована. Не отправляй её незнакомым людям и не храни в общедоступных папках.",Modifier.padding(16.dp),color=MaterialTheme.colorScheme.onSecondaryContainer)}
        Button(enabled=!busy,onClick={export.launch("zaranee-"+LocalDate.now()+".json")},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text("Создать резервную копию")}
        OutlinedButton(enabled=!busy,onClick={import.launch(arrayOf("application/json","application/octet-stream","text/plain"))},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text("Восстановить из файла")}
        if(safetyExists)OutlinedButton(enabled=!busy,onClick={operation{pending=withContext(Dispatchers.IO){BackupCodec.readSafety(safetyFile)}}},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text("Восстановить предыдущие данные")}
        if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
        HorizontalDivider()
        Text("Удаление всех данных",style=MaterialTheme.typography.titleLarge)
        Text("Сначала сохрани резервную копию. Приложение также создаст внутреннюю страховочную копию перед удалением, но она исчезнет при удалении приложения.")
        OutlinedButton(enabled=!busy,onClick={confirmText="";clear=true},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp),colors=ButtonDefaults.outlinedButtonColors(contentColor=MaterialTheme.colorScheme.error)){Text("Удалить все данные")}
    }
    pending?.let{snapshot->
        AlertDialog(onDismissRequest={if(!busy)pending=null},title={Text("Восстановить данные?")},text={Text("В копии: ${snapshot.tasks.size} дел, ${snapshot.assets.size} вещей, ${snapshot.completions.size} выполнений, ${snapshot.readings.size} показаний, ${snapshot.attachments.size} файлов. Текущие данные будут заменены. Перед заменой создаётся внутренняя страховочная копия.")},confirmButton={Button(enabled=!busy,onClick={operation("Данные восстановлены."){Reminders.replaceData(context){dao.replaceAll(snapshot,safetyFile)};pending=null;runCatching{Reminders.schedule(context)}}}){Text("Восстановить")}},dismissButton={TextButton(enabled=!busy,onClick={pending=null}){Text("Отмена")}})
    }
    if(clear)AlertDialog(onDismissRequest={if(!busy)clear=false},title={Text("Удалить все данные?")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){Text("Будут удалены все дела, вещи, история, документы и показания. Рекомендуем сначала создать внешний файл копии.");OutlinedTextField(confirmText,{confirmText=it},label={Text("Введи УДАЛИТЬ")},singleLine=true)}},confirmButton={Button(enabled=!busy&&confirmText=="УДАЛИТЬ",onClick={operation("Все данные удалены. Страховочная копия сохранена."){Reminders.replaceData(context){dao.replaceAll(BackupSnapshot(),safetyFile)};clear=false;confirmText="";runCatching{Reminders.schedule(context)}}},colors=ButtonDefaults.buttonColors(containerColor=MaterialTheme.colorScheme.error)){Text("Удалить всё")}},dismissButton={TextButton(enabled=!busy,onClick={clear=false}){Text("Отмена")}})
    message?.let{AlertDialog(onDismissRequest={message=null},title={Text("Резервные копии")},text={Text(it)},confirmButton={TextButton(onClick={message=null}){Text("Понятно")}})}
}
