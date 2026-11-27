package ru.epbloger.zaranee.ui

import android.content.Intent
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.*
import ru.epbloger.zaranee.data.*
import ru.epbloger.zaranee.domain.AttachmentData
import java.io.File

@Composable internal fun AttachmentPanel(asset:Asset,dao:TaskDao){
    val context=LocalContext.current
    val files by dao.attachments(asset.id).collectAsState(initial=emptyList())
    val scope=rememberCoroutineScope()
    var busy by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf<String?>(null)}
    var deleting by remember{mutableStateOf<Attachment?>(null)}
    fun action(block:suspend ()->Unit){
        if(busy)return
        busy=true
        scope.launch{
            try{block()}catch(e:CancellationException){throw e}catch(_:Exception){error="Не удалось открыть или сохранить файл. Поддерживаются PDF, JPG, PNG и WebP до 8 МБ. Общий объём вложений — до 12 МБ, чтобы резервная копия оставалась переносимой."}finally{busy=false}
        }
    }
    val pickerOwner="attachment:"+asset.id+":"+ru.epbloger.zaranee.notifications.Reminders.epoch(context)
    val pick=rememberDocumentRequest(pickerOwner,ActivityResultContracts.OpenDocument(),onFailure={error="Не удалось открыть выбор файла."}){uri->
        if(uri!=null)action{
            val (file,parts)=withContext(Dispatchers.IO){
                val name=context.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use{if(it.moveToFirst())it.getString(0)else null}?:"Документ"
                val bytes=requireNotNull(context.contentResolver.openInputStream(uri)).use{AttachmentData.read(it)}
                AttachmentData.make(asset.id,name,bytes)
            }
            dao.addAttachment(file,parts)
        }
    }
    Text("Документы и фотографии",style=MaterialTheme.typography.titleMedium)
    if(files.isEmpty())Text("Сохрани чек, гарантию, фотографию или инструкцию.",style=MaterialTheme.typography.bodySmall)
    files.forEach{file->
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            TextButton(enabled=!busy,onClick={action{
                val (meta,bytes)=requireNotNull(dao.readAttachment(file.id))
                val path=withContext(Dispatchers.IO){
                    val dir=File(context.cacheDir,"attachment-view").apply{mkdirs()}
                    dir.listFiles()?.filter{System.currentTimeMillis()-it.lastModified()>86400000}?.forEach{it.delete()}
                    File.createTempFile("document-","."+AttachmentData.extension(meta.mime),dir).also{it.writeBytes(bytes)}
                }
                val uri=FileProvider.getUriForFile(context,context.packageName+".files",path)
                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW).setDataAndType(uri,meta.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),"Открыть документ"))
            }},modifier=Modifier.weight(1f)){Icon(Icons.Default.Description,null);Spacer(Modifier.width(8.dp));Text(file.name)}
            IconButton(enabled=!busy,onClick={deleting=file}){Icon(Icons.Default.DeleteOutline,"Удалить файл "+file.name,tint=MaterialTheme.colorScheme.error)}
        }
    }
    OutlinedButton(enabled=!busy,onClick={pick(AttachmentData.types.toTypedArray())},modifier=Modifier.fillMaxWidth()){Text("Прикрепить файл")}
    if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
    deleting?.let{file->AlertDialog(onDismissRequest={deleting=null},title={Text("Удалить файл?")},text={Text("Будет удалён только «"+file.name+"». Вещь, дела и история сохранятся.")},confirmButton={Button(onClick={deleting=null;action{dao.deleteAttachment(file.id,asset.id)}},colors=ButtonDefaults.buttonColors(containerColor=MaterialTheme.colorScheme.error)){Text("Удалить")}},dismissButton={TextButton(onClick={deleting=null}){Text("Отмена")}})}
    error?.let{message->AlertDialog(onDismissRequest={error=null},title={Text("Не удалось выполнить действие")},text={Text(message)},confirmButton={TextButton(onClick={error=null}){Text("Понятно")}})}
}
