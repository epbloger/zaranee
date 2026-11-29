package ru.epbloger.zaranee.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import ru.epbloger.zaranee.domain.IntradaySchedule

@Composable internal fun TimeSlotsEditor(value:String,onChange:(String)->Unit,slots:List<Int>?){
    val context=LocalContext.current
    var manual by rememberSaveable{mutableStateOf(false)}
    var error by rememberSaveable{mutableStateOf(false)}
    val values=slots?:value.split(',').mapNotNull(IntradaySchedule::parseTime).distinct().sorted()
    var picking by rememberSaveable{mutableStateOf(false)}
    var editing by rememberSaveable{mutableStateOf<Int?>(null)}
    val latestValues by rememberUpdatedState(values)
    val change by rememberUpdatedState(onChange)
    fun choose(old:Int?){editing=old;picking=true}
    if(picking){
        DisposableEffect(context){
            val old=editing
            val start=old?:values.lastOrNull()?.let{(it+60)%1440}?:480
            val dialog=android.app.TimePickerDialog(context,{_,h,m->
                val minute=h*60+m
                val next=latestValues.filter{it!=old}+minute
                if(next.distinct().size!=next.size){error=true}
                else{error=false;change(next.sorted().joinToString(", ",transform=::intradayTime))}
                picking=false
            },start/60,start%60,true)
            dialog.setOnCancelListener{picking=false}
            dialog.show()
            onDispose{dialog.dismiss()}
        }
    }
    Column(verticalArrangement=Arrangement.spacedBy(UiSpacing.tiny)){
        values.forEach{minute->
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                OutlinedButton(enabled=slots!=null,onClick={choose(minute)},modifier=Modifier.weight(1f).heightIn(min=UiSpacing.touch).testTag("slot-time-"+minute),shape=UiSpacing.buttonShape){Icon(Icons.Default.Schedule,null);Spacer(Modifier.width(UiSpacing.small));Text(intradayTime(minute))}
                IconButton(enabled=slots!=null&&values.size>2,onClick={onChange(values.filter{it!=minute}.joinToString(", ",transform=::intradayTime))}){Icon(Icons.Default.Close,"Удалить время "+intradayTime(minute))}
            }
        }
        OutlinedButton(enabled=slots!=null&&values.size<IntradaySchedule.MAX_SLOTS,onClick={choose(null)},modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch).testTag("slot-add"),shape=UiSpacing.buttonShape){Text("Добавить время")}
        if(error)Text("Это время уже добавлено.",color=MaterialTheme.colorScheme.error)
        TextButton(onClick={manual=!manual},modifier=Modifier.testTag("slots-manual")){Text(if(manual)"Скрыть ручной ввод" else "Ввести списком")}
        if(manual||slots==null)OutlinedTextField(value,{onChange(it.take(160))},label={Text("Время через запятую")},modifier=Modifier.fillMaxWidth().testTag("intraday-times"),isError=slots==null,supportingText={Text("Например, 08:00, 14:00, 20:00")},minLines=1,maxLines=3)
    }
}

/** Use the native clock dialog and retain a keyboard alternative for accessibility. */
@Composable internal fun VisualTimeField(value:String,onChange:(String)->Unit,label:String,tag:String){
    val context=LocalContext.current
    var showPicker by rememberSaveable{mutableStateOf(false)}
    val change by rememberUpdatedState(onChange)
    val parsed=IntradaySchedule.parseTime(value)
    if(showPicker){
        DisposableEffect(context){
            val start=parsed?:540
            val dialog=android.app.TimePickerDialog(context,{_,h,m->change(intradayTime(h*60+m));showPicker=false},start/60,start%60,true)
            dialog.setOnCancelListener{showPicker=false}
            dialog.show()
            onDispose{dialog.dismiss()}
        }
    }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(UiSpacing.tiny)){
        OutlinedTextField(value,{onChange(it.take(5))},label={Text(label)},modifier=Modifier.weight(1f).testTag(tag),singleLine=true,isError=parsed==null,supportingText={if(parsed==null)Text("Укажи время в формате ЧЧ:ММ, например 09:30.")})
        IconButton(onClick={showPicker=true}){Icon(Icons.Default.Schedule,"Выбрать "+label.lowercase())}
    }
}
