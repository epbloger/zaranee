package ru.epbloger.zaranee.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import ru.epbloger.zaranee.BuildConfig
import ru.epbloger.zaranee.R

@Composable internal fun AboutPanel(){
    val context=LocalContext.current
    var document by rememberSaveable{mutableStateOf<String?>(null)}
    var error by rememberSaveable{mutableStateOf(false)}
    val docs=listOf(Triple("privacy","Политика конфиденциальности",Icons.Default.Shield),Triple("terms","Условия использования",Icons.Default.Description),Triple("ads","Реклама и сторонние сервисы",Icons.Default.Campaign),Triple("developer","Разработчик и контакты",Icons.Default.ContactSupport))
    fun open(url:String){if(runCatching{context.startActivity(Intent(if(url.startsWith("mailto:"))Intent.ACTION_SENDTO else Intent.ACTION_VIEW,Uri.parse(url)))}.isFailure)error=true}
    Column(verticalArrangement=Arrangement.spacedBy(UiSpacing.normal),modifier=Modifier.fillMaxWidth().testTag("about-page")){
        Text("О приложении",style=MaterialTheme.typography.headlineMedium)
        ElevatedCard{Row(Modifier.fillMaxWidth().padding(UiSpacing.card),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(UiSpacing.normal)){
            Image(painterResource(R.drawable.ic_brand_logo),null,Modifier.size(64.dp))
            Column(Modifier.weight(1f)){
                Text("ЗАРАНЕЕ.",style=MaterialTheme.typography.titleLarge)
                Text("Дела и напоминания")
                Text("Версия "+BuildConfig.VERSION_NAME+" · Moorkis Development",style=MaterialTheme.typography.bodySmall)
            }
        }}
        Text("Юридическая информация",style=MaterialTheme.typography.titleLarge)
        Text("Документы доступны без интернета.",style=MaterialTheme.typography.bodySmall)
        docs.forEach{(id,title,icon)->AboutLink(title,icon,Modifier.testTag("legal-"+id)){document=id}}
        AboutLink("Документы на сайте",Icons.Default.Language){open("https://epbloger.github.io/zaranee/privacy.html")}
        HorizontalDivider()
        Text("Поддержка",style=MaterialTheme.typography.titleLarge)
        AboutLink("Сайт приложения",Icons.Default.Language,Modifier.testTag("official-website")){open("https://epbloger.github.io/zaranee/")}
        AboutLink("Написать разработчику",Icons.Default.Email){open("mailto:helpmoorkis@yandex.ru")}
        AboutLink("Репозиторий проекта",Icons.Default.Code){open("https://github.com/epbloger/zaranee")}
        AboutLink("Сообщить о проблеме",Icons.Default.BugReport){open("https://github.com/epbloger/zaranee/issues")}
        HorizontalDivider()
        Text("Другие приложения разработчика",style=MaterialTheme.typography.titleLarge)
        AboutLink("ЗАБЕРИ. — учёт покупок",Icons.Default.ShoppingBag){open("https://www.rustore.ru/catalog/app/ru.epbloger.zaberi")}
        AboutLink("ТРАЧУ. — учёт финансов",Icons.Default.AccountBalanceWallet){open("https://www.rustore.ru/catalog/app/ru.epbloger.trachu")}
    }
    document?.let{id->
        val title=docs.firstOrNull{it.first==id}?.second.orEmpty()
        val contents=remember(id){runCatching{context.assets.open("legal/"+id+".md").bufferedReader(Charsets.UTF_8).use{it.readText()}}.getOrDefault("Документ недоступен. Обнови приложение.")}
        AlertDialog(onDismissRequest={document=null},title={Text(title)},text={Column(Modifier.verticalScroll(rememberScrollState()).testTag("legal-document"),verticalArrangement=Arrangement.spacedBy(UiSpacing.normal)){
            contents.lineSequence().filter{it.isNotBlank()}.forEach{line->
                if(line.startsWith("## "))Text(line.removePrefix("## "),style=MaterialTheme.typography.titleMedium)
                else Text(line,style=MaterialTheme.typography.bodyMedium)
            }
        }},confirmButton={Button(onClick={document=null},modifier=Modifier.heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Закрыть")}})
    }
    if(error)AlertDialog(onDismissRequest={error=false},title={Text("Не удалось открыть ссылку")},text={Text("Проверь браузер или почтовое приложение. Контакт: helpmoorkis@yandex.ru")},confirmButton={TextButton(onClick={error=false}){Text("Понятно")}})
}
@Composable private fun AboutLink(title:String,icon:ImageVector,modifier:Modifier=Modifier,onClick:()->Unit){
    OutlinedButton(onClick=onClick,modifier=modifier.fillMaxWidth().heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){
        Icon(icon,null);Spacer(Modifier.width(12.dp));Text(title,Modifier.weight(1f));Icon(Icons.Default.ChevronRight,null)
    }
}
