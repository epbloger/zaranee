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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import ru.epbloger.zaranee.domain.BackupEncryption
import ru.epbloger.zaranee.domain.FileIntegrity
import android.content.ContentResolver
import android.net.Uri
import ru.epbloger.zaranee.ui.rememberDocumentRequest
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
    override fun onCleared(){exportPassword?.fill(' ');exportPassword=null}
}
@Composable fun BackupPanel(dao:TaskDao){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val safetyFile=remember{File(context.noBackupFilesDir,"before-restore.json")}
    var busy by remember{mutableStateOf(false)}
    var protectExport by remember{mutableStateOf(false)}
    var password by remember{mutableStateOf("")}
    var repeatPassword by remember{mutableStateOf("")}
    val session:BackupSession=viewModel()
    var protectedInput by remember{mutableStateOf<ByteArray?>(null)}
    var passwordError by remember{mutableStateOf(false)}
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
    val pickerFailure={message="Не удалось открыть выбор файла. Попробуй ещё раз."}
    val dataEpoch=Reminders.epoch(context)
    val export=rememberDocumentRequest("backup-plain:"+dataEpoch,ActivityResultContracts.CreateDocument("application/json"),onFailure=pickerFailure){uri->
        if(uri!=null)operation("Резервная копия сохранена. Храни её в безопасном месте."){
            val snapshot=dao.snapshot()
            withContext(Dispatchers.IO){val bytes=BackupCodec.encode(snapshot);try{writeVerified(context.contentResolver,uri,bytes)}finally{bytes.fill(0)}}
        }
    }
    val encryptedExport=rememberDocumentRequest("backup-encrypted:"+dataEpoch,ActivityResultContracts.CreateDocument("application/octet-stream"),onFailure={session.exportPassword?.fill(' ');session.exportPassword=null;pickerFailure()}){uri->
        val key=session.exportPassword;session.exportPassword=null
        if(uri!=null&&key!=null)operation("Защищённая резервная копия сохранена. Не забудь пароль."){
            try{
                val snapshot=dao.snapshot()
                withContext(Dispatchers.IO){val plain=BackupCodec.encode(snapshot);val bytes=try{BackupEncryption.encrypt(plain,key)}finally{plain.fill(0)};writeVerified(context.contentResolver,uri,bytes)}
            }finally{key.fill(' ')}
        }else{key?.fill(' ');if(uri!=null)message="Пароль не сохранился при возвращении в приложение. Создай защищённую копию заново."}
    }
    val importFile=rememberDocumentRequest("backup-import:"+dataEpoch,ActivityResultContracts.OpenDocument(),onFailure=pickerFailure){uri->
        if(uri!=null)operation{
            val bytes=withContext(Dispatchers.IO){requireNotNull(context.contentResolver.openInputStream(uri)).use{input->
                FileIntegrity.readBounded(input,BackupCodec.MAX_BYTES+BackupEncryption.OVERHEAD)
            }}
            if(BackupEncryption.protected(bytes)){protectedInput=bytes;password="";passwordError=false}
            else pending=withContext(Dispatchers.Default){BackupCodec.decode(bytes)}
        }
    }
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
        Text("Резервные копии",style=MaterialTheme.typography.headlineMedium)
        Text("Сохраняй копию дел, истории, вещей, документов и показаний на случай смены телефона.")
        Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.secondaryContainer)){Text("Защищённая копия шифруется паролем. Обычная копия содержит открытые личные данные — храни её в безопасном месте.",Modifier.padding(16.dp),color=MaterialTheme.colorScheme.onSecondaryContainer)}
        Button(enabled=!busy,onClick={password="";repeatPassword="";protectExport=true},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text("Создать защищённую копию")}
        OutlinedButton(enabled=!busy,onClick={export("zaranee-"+LocalDate.now()+".json")},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text("Копия без пароля")}
        OutlinedButton(enabled=!busy,onClick={importFile(arrayOf("application/json","application/octet-stream","text/plain"))},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text("Восстановить из файла")}
        if(safetyExists)OutlinedButton(enabled=!busy,onClick={operation{pending=withContext(Dispatchers.IO){BackupCodec.readSafety(safetyFile)}}},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text("Восстановить предыдущие данные")}
        if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
        HorizontalDivider()
        Text("Удаление всех данных",style=MaterialTheme.typography.titleLarge)
        Text("Сначала сохрани резервную копию. Приложение также создаст внутреннюю страховочную копию перед удалением, но она исчезнет при удалении приложения.")
        OutlinedButton(enabled=!busy,onClick={confirmText="";clear=true},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp),colors=ButtonDefaults.outlinedButtonColors(contentColor=MaterialTheme.colorScheme.error)){Text("Удалить все данные")}
    }
    if(protectExport)AlertDialog(onDismissRequest={protectExport=false;password="";repeatPassword=""},title={Text("Пароль резервной копии")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
        Text("Пароль нужен для восстановления. Если его забыть, расшифровать копию не получится.")
        OutlinedTextField(password,{password=it.take(128)},label={Text("Пароль (от 8 символов)")},singleLine=true,visualTransformation=PasswordVisualTransformation())
        OutlinedTextField(repeatPassword,{repeatPassword=it.take(128)},label={Text("Повтори пароль")},singleLine=true,visualTransformation=PasswordVisualTransformation(),isError=repeatPassword.isNotEmpty()&&password!=repeatPassword)
    }},confirmButton={Button(enabled=password.length>=8&&password==repeatPassword,onClick={session.exportPassword?.fill(' ');session.exportPassword=password.toCharArray();password="";repeatPassword="";protectExport=false;encryptedExport("zaranee-"+LocalDate.now()+".zrn")}){Text("Сохранить")}},dismissButton={TextButton(onClick={protectExport=false;password="";repeatPassword=""}){Text("Отмена")}})
    protectedInput?.let{bytes->AlertDialog(onDismissRequest={if(!busy){protectedInput=null;password=""}},title={Text("Пароль копии")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
        OutlinedTextField(password,{password=it.take(128);passwordError=false},label={Text("Пароль")},singleLine=true,visualTransformation=PasswordVisualTransformation(),isError=passwordError)
        if(passwordError)Text("Неверный пароль или повреждённая копия. Текущие данные не изменены.",color=MaterialTheme.colorScheme.error)
    }},confirmButton={Button(enabled=!busy&&password.length>=8,onClick={
        val key=password.toCharArray();password="";busy=true
        scope.launch{
            try{pending=withContext(Dispatchers.Default){val plain=BackupEncryption.decrypt(bytes,key);try{BackupCodec.decode(plain)}finally{plain.fill(0)}};protectedInput=null}
            catch(e:kotlinx.coroutines.CancellationException){throw e}catch(_:Exception){passwordError=true}
            finally{key.fill(' ');busy=false}
        }
    }){Text("Открыть")}},dismissButton={TextButton(enabled=!busy,onClick={protectedInput=null;password=""}){Text("Отмена")}})}
    pending?.let{snapshot->
        AlertDialog(onDismissRequest={if(!busy)pending=null},title={Text("Восстановить данные?")},text={Text("В копии: ${snapshot.tasks.size} дел, ${snapshot.assets.size} вещей, ${snapshot.completions.size} выполнений, ${snapshot.readings.size} показаний, ${snapshot.attachments.size} файлов. Текущие данные будут заменены. Перед заменой создаётся внутренняя страховочная копия.")},confirmButton={Button(enabled=!busy,onClick={operation("Данные восстановлены."){Reminders.replaceData(context){dao.replaceAll(snapshot,safetyFile);runCatching{File(context.cacheDir,"attachment-view").deleteRecursively()}};pending=null;runCatching{Reminders.schedule(context)}}}){Text("Восстановить")}},dismissButton={TextButton(enabled=!busy,onClick={pending=null}){Text("Отмена")}})
    }
    if(clear)AlertDialog(onDismissRequest={if(!busy)clear=false},title={Text("Удалить все данные?")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){Text("Будут удалены все дела, вещи, история, документы и показания. Рекомендуем сначала создать внешний файл копии.");OutlinedTextField(confirmText,{confirmText=it.take(8)},label={Text("Введи УДАЛИТЬ")},singleLine=true)}},confirmButton={Button(enabled=!busy&&confirmText=="УДАЛИТЬ",onClick={operation("В базе не осталось данных. Если была создана страховочная копия, её можно восстановить на этом экране."){Reminders.replaceData(context){dao.replaceAll(BackupSnapshot(),safetyFile);runCatching{File(context.cacheDir,"attachment-view").deleteRecursively()}};clear=false;confirmText="";runCatching{Reminders.schedule(context)}}},colors=ButtonDefaults.buttonColors(containerColor=MaterialTheme.colorScheme.error)){Text("Удалить всё")}},dismissButton={TextButton(enabled=!busy,onClick={clear=false}){Text("Отмена")}})
    message?.let{AlertDialog(onDismissRequest={message=null},title={Text("Резервные копии")},text={Text(it)},confirmButton={TextButton(onClick={message=null}){Text("Понятно")}})}
}
