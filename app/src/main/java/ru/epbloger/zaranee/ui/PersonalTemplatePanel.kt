package ru.epbloger.zaranee.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import ru.epbloger.zaranee.notifications.Reminders
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import ru.epbloger.zaranee.data.PersonalTemplate

@Composable internal fun PersonalTemplatePanel(rows:List<PersonalTemplate>,enabled:Boolean,onUse:(PersonalTemplate)->Unit,onDelete:(PersonalTemplate,Long)->Unit){
    val context=LocalContext.current
    var deleteEpoch by rememberSaveable{mutableLongStateOf(-1L)}
    var open by rememberSaveable{mutableStateOf(false)}
    var deletingId by rememberSaveable{mutableStateOf<String?>(null)}
    var query by rememberSaveable{mutableStateOf("")}
    var limit by rememberSaveable{mutableIntStateOf(12)}
    OutlinedButton(enabled=enabled,onClick={open=!open},modifier=(Modifier.fillMaxWidth().testTag("my-templates")).heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Мои шаблоны · "+rows.size)}
    if(open){
        if(rows.isEmpty())Text("Открой меню любого дела и выбери «Сохранить как шаблон».",style=MaterialTheme.typography.bodySmall)
        else{
            Text("Настройки и чек-листы сохранены. Вещи, показания и история не копируются.",style=MaterialTheme.typography.bodySmall)
            if(rows.size>8||query.isNotBlank())OutlinedTextField(query,{query=it.take(200);limit=12},label={Text("Найти мой шаблон")},singleLine=true,modifier=Modifier.fillMaxWidth())
            val filtered=rows.filter{it.title.contains(query,ignoreCase=true)}
            filtered.take(limit).forEach{row->OutlinedCard{Column(Modifier.fillMaxWidth().padding(UiSpacing.card),verticalArrangement=Arrangement.spacedBy(UiSpacing.small)){
                Text(row.title,style=MaterialTheme.typography.titleMedium)
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(UiSpacing.small)){
                    Button(enabled=enabled,onClick={onUse(row)},modifier=Modifier.weight(1f).heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Открыть")}
                    OutlinedButton(enabled=enabled,onClick={deleteEpoch=Reminders.epoch(context);deletingId=row.id},modifier=Modifier.weight(1f).heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape,colors=ButtonDefaults.outlinedButtonColors(contentColor=MaterialTheme.colorScheme.error)){Text("Удалить")}
                }
            }}}
            if(filtered.size>limit)TextButton(onClick={limit+=12}){Text("Показать ещё")}
            if(filtered.isEmpty())Text("Ничего не найдено.")
        }
    }
    rows.firstOrNull{it.id==deletingId}?.let{row->
        AlertDialog(onDismissRequest={deletingId=null},title={Text("Удалить шаблон?")},text={Text("«"+row.title+"». Уже созданные дела и история останутся.")},confirmButton={Button(enabled=enabled,onClick={deletingId=null;onDelete(row,deleteEpoch)},modifier=Modifier.heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape,colors=ButtonDefaults.buttonColors(containerColor=MaterialTheme.colorScheme.error,contentColor=MaterialTheme.colorScheme.onError)){Text("Удалить")}},dismissButton={TextButton(onClick={deletingId=null}){Text("Отмена")}})
    }
}
