package ru.epbloger.zaranee.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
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
    if(shown)OutlinedCard{Column(Modifier.fillMaxWidth().padding(UiSpacing.card),verticalArrangement=Arrangement.spacedBy(UiSpacing.tiny)){
        Text(tip.first,style=MaterialTheme.typography.titleMedium)
        Text(tip.second,style=MaterialTheme.typography.bodySmall)
        TextButton(onClick={prefs.edit().putBoolean("seen_"+tab,true).apply();shown=false}){Text("Понятно")}
    }}
}
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun SettingsPanel(onBackup:()->Unit,onLock:()->Unit,onReminders:()->Unit,onTutorial:()->Unit,onCategories:()->Unit={}){
    val context=LocalContext.current
    val prefs=remember{context.getSharedPreferences("appearance",0)}
    val tipsPrefs=remember{context.getSharedPreferences("context_tips",0)}
    var theme by remember{mutableStateOf(prefs.getString("theme","system"))}
    var hideTips by remember{mutableStateOf(tipsPrefs.getBoolean("hide_all",false))}
    Column(verticalArrangement=Arrangement.spacedBy(UiSpacing.normal)){
        Text("Настройки",style=MaterialTheme.typography.headlineMedium)
        Text("Внешний вид",style=MaterialTheme.typography.titleLarge)
        FlowRow(horizontalArrangement=Arrangement.spacedBy(UiSpacing.tiny)){listOf("system" to "Системная","light" to "Светлая","dark" to "Тёмная").forEach{(key,label)->FilterChip(selected=theme==key,onClick={theme=key;prefs.edit().putString("theme",key).apply()},label={Text(label)})}}
        HorizontalDivider()
        Text("Управление",style=MaterialTheme.typography.titleLarge)
        OutlinedButton(onClick=onReminders,modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Напоминания")}
        OutlinedButton(onClick=onCategories,modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch).testTag("manage-categories"),shape=UiSpacing.buttonShape){Text("Категории")}
        OutlinedButton(onClick=onBackup,modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Резервные копии")}
        OutlinedButton(onClick=onLock,modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("PIN и биометрия")}
        OutlinedButton(onClick=onTutorial,modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Повторить обучение")}
        Row(verticalAlignment=Alignment.CenterVertically){Text("Скрыть подсказки",Modifier.weight(1f));Switch(checked=hideTips,onCheckedChange={hideTips=it;tipsPrefs.edit().putBoolean("hide_all",it).apply()})}
        TextButton(onClick={tipsPrefs.edit().clear().apply();hideTips=false}){Text("Показать подсказки заново")}
    }
}
