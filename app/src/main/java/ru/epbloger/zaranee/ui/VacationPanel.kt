package ru.epbloger.zaranee.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import ru.epbloger.zaranee.domain.VacationPolicy
import ru.epbloger.zaranee.notifications.Reminders
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun VacationPanel(today:LocalDate,onError:(String)->Unit){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var until by remember{mutableStateOf(Reminders.vacationUntil(context))}
    var open by remember{mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    val active=VacationPolicy.active(until,today)
    fun apply(value:LocalDate?){
        if(busy)return
        busy=true
        scope.launch{
            try{Reminders.setVacationUntil(context,value);until=value;open=false}
            catch(e:CancellationException){throw e}
            catch(_:Exception){onError("Не удалось изменить режим отпуска. Попробуй ещё раз.")}
            finally{busy=false}
        }
    }
    OutlinedButton(enabled=!busy,onClick={open=!open},modifier=(Modifier.fillMaxWidth().testTag("vacation-open")).heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){
        Text(if(active)"Отпуск до "+until?.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")) else "Режим отпуска")
    }
    if(open){
        Text("Обычные уведомления временно на паузе. Строгие сроки и высокая важность — без изменений. Даты дел не сдвигаются.",style=MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement=Arrangement.spacedBy(UiSpacing.tiny)){
            listOf(7L,14L,30L).forEach{days->OutlinedButton(enabled=!busy,onClick={apply(today.plusDays(days-1))},modifier=Modifier.heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("$days дн.")}}
        }
        if(active)TextButton(enabled=!busy,onClick={apply(null)},modifier=Modifier.fillMaxWidth()){Text("Завершить отпуск")}
    }
}
