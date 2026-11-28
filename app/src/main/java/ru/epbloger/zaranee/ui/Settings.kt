package ru.epbloger.zaranee.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val tips=mapOf(
    1 to ("Календарь" to "Выбери день, чтобы увидеть назначенные дела. Нажми на дело, чтобы открыть его."),
    2 to ("Мои вещи" to "Добавь вещь и создай для неё обслуживание. В карточке можно хранить документы, гарантии и показания."),
    3 to ("Статистика" to "Выбери период, категорию или вещь. Фактические расходы и время можно указать через «Выполнить с деталями»."),
    6 to ("Резервные копии" to "Сохраняй внешний файл копии перед сменой телефона и удалением данных."),
    7 to ("Шаблоны" to "Выбери готовые дела и настрой подходящие сроки. Можно добавить несколько сразу."),
    8 to ("Защита" to "Установи PIN, чтобы закрыть доступ к интерфейсу. Виджет и уведомления будут скрывать названия.")
)
internal fun contextTipKeys()=tips.keys
@Composable internal fun ContextHint(tab:Int){
    val context=LocalContext.current
    val prefs=remember{context.getSharedPreferences("context_tips",0)}
    var shown by remember(tab){mutableStateOf(!prefs.getBoolean("hide_all",false)&&!prefs.getBoolean("seen_"+tab,false))}
    val tip=tips[tab]?:return
    if(shown)OutlinedCard{Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
        Text(tip.first,style=MaterialTheme.typography.titleMedium)
        Text(tip.second,style=MaterialTheme.typography.bodySmall)
        TextButton(onClick={prefs.edit().putBoolean("seen_"+tab,true).apply();shown=false}){Text("Понятно")}
    }}
}
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun SettingsPanel(onBackup:()->Unit,onLock:()->Unit,onReminders:()->Unit,onTutorial:()->Unit){
    val context=LocalContext.current
    val prefs=remember{context.getSharedPreferences("appearance",0)}
    val tipsPrefs=remember{context.getSharedPreferences("context_tips",0)}
    var theme by remember{mutableStateOf(prefs.getString("theme","system"))}
    var hideTips by remember{mutableStateOf(tipsPrefs.getBoolean("hide_all",false))}
    var legal by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf(false)}
    fun open(url:String){if(runCatching{context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)))}.isFailure)error=true}
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
        Text("Настройки",style=MaterialTheme.typography.headlineMedium)
        Text("Внешний вид",style=MaterialTheme.typography.titleLarge)
        FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){listOf("system" to "Системная","light" to "Светлая","dark" to "Тёмная").forEach{(key,label)->FilterChip(selected=theme==key,onClick={theme=key;prefs.edit().putString("theme",key).apply()},label={Text(label)})}}
        HorizontalDivider()
        Text("Управление",style=MaterialTheme.typography.titleLarge)
        OutlinedButton(onClick=onReminders,modifier=Modifier.fillMaxWidth()){Text("Напоминания")}
        OutlinedButton(onClick=onBackup,modifier=Modifier.fillMaxWidth()){Text("Резервные копии")}
        OutlinedButton(onClick=onLock,modifier=Modifier.fillMaxWidth()){Text("PIN и биометрия")}
        OutlinedButton(onClick=onTutorial,modifier=Modifier.fillMaxWidth()){Text("Повторить обучение")}
        Row(verticalAlignment=Alignment.CenterVertically){Text("Скрыть подсказки",Modifier.weight(1f));Switch(checked=hideTips,onCheckedChange={hideTips=it;tipsPrefs.edit().putBoolean("hide_all",it).apply()})}
        TextButton(onClick={tipsPrefs.edit().clear().apply();hideTips=false}){Text("Показать подсказки заново")}
        HorizontalDivider()
        Text("О приложении",style=MaterialTheme.typography.titleLarge)
        Text("ЗАРАНЕЕ. — дела и напоминания\nВерсия 1.0.0")
        TextButton(onClick={legal=true}){Text("Конфиденциальность")}
        TextButton(onClick={open("https://github.com/epbloger/zaranee/issues")}){Text("Сообщить о проблеме")}
        Text("Другие приложения разработчика",style=MaterialTheme.typography.titleMedium)
        TextButton(onClick={open("https://www.rustore.ru/catalog/app/ru.epbloger.zaberi")}){Text("ЗАБЕРИ. — учёт покупок")}
        TextButton(onClick={open("https://www.rustore.ru/catalog/app/ru.epbloger.trachu")}){Text("ТРАЧУ. — учёт финансов")}
    }
    if(legal)AlertDialog(onDismissRequest={legal=false},title={Text("Конфиденциальность")},text={Text("Дела, история, вещи и вложения сохраняются локально. Приложение не требует регистрации. Экспорт выполняется по твоему действию. При голосовом вводе речь обрабатывает выбранная служба телефона, которая может использовать интернет. Рекламный SDK Яндекса использует сеть и технические данные для показа рекламы; персонализация и отслеживание местоположения отключены. PIN защищает интерфейс, а не шифрует базу. Не публикуй резервные копии с личными сведениями.")},confirmButton={TextButton(onClick={legal=false}){Text("Закрыть")}})
    if(error)AlertDialog(onDismissRequest={error=false},title={Text("Не удалось открыть ссылку")},text={Text("Проверь браузер и подключение к интернету.")},confirmButton={TextButton(onClick={error=false}){Text("Понятно")}})
}
