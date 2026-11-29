package ru.epbloger.zaranee.backup

import ru.epbloger.zaranee.ui.UiSpacing

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import ru.epbloger.zaranee.domain.BackupEncryption
import ru.epbloger.zaranee.domain.FileIntegrity
import android.content.ContentResolver
import android.net.Uri
import ru.epbloger.zaranee.ui.rememberDocumentRequest
import ru.epbloger.zaranee.ui.TaskPinStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.epbloger.zaranee.data.TaskDao
import ru.epbloger.zaranee.notifications.Reminders
import java.io.File
import java.time.LocalDate

private fun writeVerified(resolver:ContentResolver,uri:Uri,bytes:ByteArray){
    requireNotNull(resolver.openOutputStream(uri,"wt")).use{it.write(bytes);it.flush()}
    require(requireNotNull(resolver.openInputStream(uri)).use{FileIntegrity.matches(it,bytes)}){"Saved file verification failed"}
}

class BackupSession:ViewModel(){
    var exportPassword:CharArray?=null
    var busy by mutableStateOf(false)
    var protectedInput by mutableStateOf<ByteArray?>(null)
    var pending by mutableStateOf<BackupSnapshot?>(null)
    var passwordError by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
    var epoch:Long?=null
    var clear by mutableStateOf(false)
    var confirmText by mutableStateOf("")
    fun discardInput(){protectedInput?.fill(0);protectedInput=null;passwordError=false}
    fun resetIfStale(current:Long){
        if(epoch==null){epoch=current;return}
        if(epoch!=current&&!busy){discardInput();pending=null;clear=false;confirmText="";exportPassword?.fill(' ');exportPassword=null;epoch=current}
    }
    override fun onCleared(){exportPassword?.fill(' ');exportPassword=null;discardInput();pending=null}
}
@Composable fun BackupPanel(dao:TaskDao,session:BackupSession=viewModel()){
    val context=LocalContext.current.applicationContext
    val scope=session.viewModelScope
    val backupReminder=rememberBackupReminder(context)
    val safetyFile=remember{File(context.noBackupFilesDir,"before-restore.json")}
    val busy=session.busy
    var protectExport by remember{mutableStateOf(false)}
    var password by remember{mutableStateOf("")}
    var repeatPassword by remember{mutableStateOf("")}
    val protectedInput=session.protectedInput
    val passwordError=session.passwordError
    val pending=session.pending
    val message=session.message
    val clear=session.clear
    val confirmText=session.confirmText
    val safetyExists=BackupCodec.safetyExists(safetyFile)
    val dataEpoch=Reminders.epoch(context)
    LaunchedEffect(dataEpoch,busy){session.resetIfStale(dataEpoch)}
    fun operation(success:String?=null,block:suspend ()->Unit){
        if(session.busy)return
        session.busy=true
        scope.launch{
            try{block();if(success!=null)session.message=success}
            catch(e:kotlinx.coroutines.CancellationException){throw e}
            catch(e:Exception){session.message="Не удалось выполнить операцию. Проверь файл и свободное место. Если восстановление не удалось, прежние данные сохранены."}
            finally{session.busy=false}
        }
    }
    val pickerFailure={session.message="Не удалось открыть выбор файла. Попробуй ещё раз."}
    val export=rememberDocumentRequest("backup-plain:"+dataEpoch,ActivityResultContracts.CreateDocument("application/octet-stream"),onFailure=pickerFailure){uri->
        if(uri!=null)operation("Резервная копия сохранена. Храни её в безопасном месте."){
            val snapshot=dao.snapshot()
            withContext(Dispatchers.IO){val bytes=BackupCodec.encode(snapshot);try{writeVerified(context.contentResolver,uri,bytes)}finally{bytes.fill(0)}}
            BackupReminderStore.verified(context,LocalDate.now())
        }
    }
    val encryptedExport=rememberDocumentRequest("backup-encrypted:"+dataEpoch,ActivityResultContracts.CreateDocument("application/octet-stream"),onFailure={session.exportPassword?.fill(' ');session.exportPassword=null;pickerFailure()}){uri->
        val key=session.exportPassword;session.exportPassword=null
        if(uri!=null&&key!=null&&!session.busy)operation("Защищённая резервная копия сохранена. Не забудь пароль."){
            try{
                val snapshot=dao.snapshot()
                withContext(Dispatchers.IO){val plain=BackupCodec.encode(snapshot);val bytes=try{BackupEncryption.encrypt(plain,key)}finally{plain.fill(0)};try{writeVerified(context.contentResolver,uri,bytes)}finally{bytes.fill(0)}}
                BackupReminderStore.verified(context,LocalDate.now())
            }finally{key.fill(' ')}
        }else{key?.fill(' ');if(uri!=null)session.message="Пароль не сохранился при возвращении в приложение. Создай защищённую копию заново."}
    }
    val importFile=rememberDocumentRequest("backup-import:"+dataEpoch,ActivityResultContracts.OpenDocument(),onFailure=pickerFailure){uri->
        if(uri!=null)operation{
            val bytes=withContext(Dispatchers.IO){requireNotNull(context.contentResolver.openInputStream(uri)).use{input->
                FileIntegrity.readBounded(input,BackupCodec.MAX_BYTES+BackupEncryption.OVERHEAD)
            }}
            if(BackupEncryption.protected(bytes)){session.discardInput();session.pending=null;session.protectedInput=bytes;password="";session.passwordError=false}
            else session.pending=withContext(Dispatchers.Default){try{BackupCodec.decode(bytes)}finally{bytes.fill(0)}}
        }
    }
    Column(verticalArrangement=Arrangement.spacedBy(UiSpacing.normal)){
        Text("Резервные копии",style=MaterialTheme.typography.headlineMedium)
        Text("Сохраняй копию дел, истории, вещей, документов и показаний на случай смены телефона.")
        Text(backupReminder.lastVerified?.let{"Последний проверенный экспорт: "+it.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy",java.util.Locale.forLanguageTag("ru")))}?:"Проверенный экспорт ещё не выполнялся.",style=MaterialTheme.typography.bodyMedium)
        Text("Файл проверяется при сохранении. Храни его отдельно от телефона.",style=MaterialTheme.typography.bodySmall)
        Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.secondaryContainer)){Text("Защищённая копия шифруется паролем. Обычная копия содержит открытые личные данные — храни её в безопасном месте.",Modifier.padding(UiSpacing.card),color=MaterialTheme.colorScheme.onSecondaryContainer)}
        Button(enabled=!busy,onClick={password="";repeatPassword="";protectExport=true},modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Создать защищённую копию")}
        OutlinedButton(enabled=!busy,onClick={export("zaranee-"+LocalDate.now()+".zrb")},modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Копия без пароля")}
        OutlinedButton(enabled=!busy,onClick={importFile(arrayOf("application/json","application/octet-stream","text/plain"))},modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Восстановить из файла")}
        if(safetyExists)OutlinedButton(enabled=!busy,onClick={operation{session.pending=withContext(Dispatchers.IO){BackupCodec.readSafety(safetyFile)}}},modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Восстановить предыдущие данные")}
        if(busy){LinearProgressIndicator(Modifier.fillMaxWidth());Text("Операция выполняется. Можно свернуть приложение; переходы внутри приложения временно недоступны.",style=MaterialTheme.typography.bodySmall)}
        HorizontalDivider()
        Text("Удаление всех данных",style=MaterialTheme.typography.titleLarge)
        Text("Сначала сохрани резервную копию. Приложение также создаст внутреннюю страховочную копию перед удалением, но она исчезнет при удалении приложения.")
        OutlinedButton(enabled=!busy,onClick={session.confirmText="";session.clear=true},modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch),colors=ButtonDefaults.outlinedButtonColors(contentColor=MaterialTheme.colorScheme.error),shape=UiSpacing.buttonShape){Text("Удалить все данные")}
    }
    if(protectExport)AlertDialog(onDismissRequest={protectExport=false;password="";repeatPassword=""},title={Text("Пароль резервной копии")},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(UiSpacing.small)){
        Text("Пароль нужен для восстановления. Если его забыть, расшифровать копию не получится.")
        OutlinedTextField(password,{password=it.take(128)},label={Text("Пароль (от 8 символов)")},singleLine=true,visualTransformation=PasswordVisualTransformation(),isError=password.length<8,supportingText={if(password.length<8)Text("Введи не менее 8 символов.")})
        OutlinedTextField(repeatPassword,{repeatPassword=it.take(128)},label={Text("Повтори пароль")},singleLine=true,visualTransformation=PasswordVisualTransformation(),isError=repeatPassword.isBlank()||password!=repeatPassword,supportingText={if(repeatPassword.isBlank())Text("Повтори пароль.") else if(password!=repeatPassword)Text("Пароли не совпадают.")})
    }},confirmButton={Button(enabled=password.length>=8&&password==repeatPassword,onClick={session.exportPassword?.fill(' ');session.exportPassword=password.toCharArray();password="";repeatPassword="";protectExport=false;encryptedExport("zaranee-"+LocalDate.now()+".zrn")},modifier=Modifier.heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Сохранить")}},dismissButton={TextButton(onClick={protectExport=false;password="";repeatPassword=""}){Text("Отмена")}})
    protectedInput?.let{bytes->AlertDialog(onDismissRequest={if(!session.busy){session.discardInput();password=""}},title={Text("Пароль копии")},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(UiSpacing.small)){
        OutlinedTextField(password,{password=it.take(128);session.passwordError=false},label={Text("Пароль")},singleLine=true,visualTransformation=PasswordVisualTransformation(),isError=passwordError||password.length<8,supportingText={if(password.length<8)Text("Введи не менее 8 символов.")})
        if(passwordError)Text("Неверный пароль или повреждённая копия. Текущие данные не изменены.",color=MaterialTheme.colorScheme.error)
    }},confirmButton={Button(enabled=!busy&&password.length>=8,onClick={
        if(session.busy)return@Button
        val key=password.toCharArray();password="";session.busy=true
        scope.launch{
            try{session.pending=withContext(Dispatchers.Default){val plain=BackupEncryption.decrypt(bytes,key);try{BackupCodec.decode(plain)}finally{plain.fill(0)}};session.discardInput()}
            catch(e:kotlinx.coroutines.CancellationException){throw e}catch(_:Exception){session.passwordError=true}
            finally{key.fill(' ');session.busy=false}
        }
    },modifier=Modifier.heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Открыть")}},dismissButton={TextButton(enabled=!busy,onClick={session.discardInput();password=""}){Text("Отмена")}})}
    pending?.let{snapshot->
        AlertDialog(onDismissRequest={if(!session.busy)session.pending=null},title={Text("Восстановить данные?")},text={Column(Modifier.verticalScroll(rememberScrollState())){Text("В копии: ${snapshot.tasks.size} дел, ${snapshot.assets.size} вещей, ${snapshot.completions.size} выполнений, ${snapshot.readings.size} показаний, ${snapshot.attachments.size} файлов, ${snapshot.personalTemplates.size} личных шаблонов. Текущие данные будут заменены. Перед заменой создаётся внутренняя страховочная копия.")}},confirmButton={Button(enabled=!busy,onClick={operation("Данные восстановлены."){Reminders.replaceData(context){dao.replaceAll(snapshot,safetyFile);runCatching{File(context.cacheDir,"attachment-view").deleteRecursively()}};TaskPinStore.retain(context,snapshot.tasks.map{it.id}.toSet());BackupReminderStore.reset(context);session.pending=null;session.epoch=Reminders.epoch(context);runCatching{Reminders.schedule(context)}}},modifier=Modifier.heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Восстановить")}},dismissButton={TextButton(enabled=!busy,onClick={session.pending=null}){Text("Отмена")}})
    }
    if(clear&&!busy)AlertDialog(onDismissRequest={if(!busy)session.clear=false},title={Text("Удалить все данные?")},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(UiSpacing.small)){Text("Будут удалены все дела, вещи, история, документы, показания и личные шаблоны. Рекомендуем сначала создать внешний файл копии.");OutlinedTextField(confirmText,{session.confirmText=it.take(8)},label={Text("Введи УДАЛИТЬ")},singleLine=true,isError=confirmText!="УДАЛИТЬ",supportingText={if(confirmText!="УДАЛИТЬ")Text("Для подтверждения введи слово УДАЛИТЬ.")})}},confirmButton={Button(enabled=!busy&&confirmText=="УДАЛИТЬ",onClick={operation("В базе не осталось данных. Если была создана страховочная копия, её можно восстановить на этом экране."){Reminders.replaceData(context){dao.replaceAll(BackupSnapshot(),safetyFile);runCatching{File(context.cacheDir,"attachment-view").deleteRecursively()}};TaskPinStore.retain(context,emptySet());BackupReminderStore.reset(context);session.clear=false;session.confirmText="";session.epoch=Reminders.epoch(context);runCatching{Reminders.schedule(context)}}},colors=ButtonDefaults.buttonColors(containerColor=MaterialTheme.colorScheme.error,contentColor=MaterialTheme.colorScheme.onError),modifier=Modifier.heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Удалить всё")}},dismissButton={TextButton(enabled=!busy,onClick={session.clear=false}){Text("Отмена")}})
    message?.let{AlertDialog(onDismissRequest={session.message=null},title={Text("Резервные копии")},text={Text(it)},confirmButton={TextButton(onClick={session.message=null}){Text("Понятно")}})}
}
