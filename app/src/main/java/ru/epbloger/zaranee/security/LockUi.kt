package ru.epbloger.zaranee.security

import ru.epbloger.zaranee.ui.UiSpacing

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

private fun supported(c:Context)=BiometricManager.from(c).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)==BiometricManager.BIOMETRIC_SUCCESS
@Composable private fun PinField(value:String,onChange:(String)->Unit,label:String){
    OutlinedTextField(value,{onChange(it.filter{ch->ch in '0'..'9'}.take(6))},label={Text(label)},singleLine=true,visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.NumberPassword),modifier=Modifier.fillMaxWidth(),isError=!LockStore.valid(value),supportingText={if(!LockStore.valid(value))Text("Введи 6 цифр.")})
}
@Composable fun PinScreen(activity:FragmentActivity,onUnlock:()->Unit){
    val context=LocalContext.current
    var pin by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    var message by remember{mutableStateOf("")}
    var seconds by remember{mutableLongStateOf(LockStore.remaining(context))}
    val scope=rememberCoroutineScope()
    LaunchedEffect(Unit){while(true){seconds=LockStore.remaining(context);delay(1000)}}
    Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background){
        Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(UiSpacing.screen),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally){
            Icon(Icons.Default.Lock,null,Modifier.size(UiSpacing.brand),tint=MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(UiSpacing.card));Text("ЗАРАНЕЕ.",style=MaterialTheme.typography.headlineLarge)
            Text("Введи PIN-код, чтобы открыть приложение")
            Spacer(Modifier.height(UiSpacing.normal))
            PinField(pin,{pin=it;message=""},"PIN-код")
            if(seconds>0)Text("Повтори через $seconds сек.",color=MaterialTheme.colorScheme.error)
            else if(message.isNotEmpty())Text(message,color=MaterialTheme.colorScheme.error)
            Spacer(Modifier.height(UiSpacing.normal))
            Button(enabled=!busy&&LockStore.valid(pin)&&seconds==0L,onClick={
                busy=true;val entered=pin;pin=""
                scope.launch{try{val ok=withContext(Dispatchers.Default){LockStore.verify(context,entered)};if(ok)onUnlock()else message="Неверный PIN-код"}catch(e:CancellationException){throw e}catch(_:Exception){message="Не удалось проверить PIN-код"}finally{busy=false}}
            },modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Открыть")}
            if(LockStore.biometric(context)&&supported(context))OutlinedButton(enabled=!busy,onClick={
                busy=true
                try{
                    val prompt=BiometricPrompt(activity,ContextCompat.getMainExecutor(context),object:BiometricPrompt.AuthenticationCallback(){
                        override fun onAuthenticationSucceeded(result:BiometricPrompt.AuthenticationResult){busy=false;onUnlock()}
                        override fun onAuthenticationError(errorCode:Int,errString:CharSequence){busy=false}
                        override fun onAuthenticationFailed(){message="Не удалось распознать. Попробуй ещё раз."}
                    })
                    prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("Открыть ЗАРАНЕЕ.").setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG).setNegativeButtonText("Ввести PIN").build())
                }catch(_:Exception){busy=false;message="Биометрия сейчас недоступна"}
            },modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Открыть биометрией")}
        }
    }
}
@Composable fun LockSettingsPanel(onChanged:()->Unit){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var enabled by remember{mutableStateOf(LockStore.enabled(context))}
    var dialog by remember{mutableStateOf(false)}
    var disabling by remember{mutableStateOf(false)}
    var old by remember{mutableStateOf("")}
    var pin by remember{mutableStateOf("")}
    var repeat by remember{mutableStateOf("")}
    var bio by remember{mutableStateOf(LockStore.biometric(context))}
    var busy by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf("")}
    fun open(remove:Boolean){disabling=remove;old="";pin="";repeat="";error="";bio=LockStore.biometric(context);dialog=true}
    Column(verticalArrangement=Arrangement.spacedBy(UiSpacing.normal)){
        Text("Защита приложения",style=MaterialTheme.typography.headlineMedium)
        Text(if(enabled)"PIN-код включён" else "Приложение открывается без PIN-кода")
        Text("Блокировка защищает интерфейс от случайного доступа к телефону. Она не шифрует базу данных. Храни резервную копию в безопасном месте.")
        if(enabled)Text("При блокировке скрываются названия дел в уведомлениях и виджете.")
        Button(onClick={open(false)},modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text(if(enabled)"Изменить PIN и биометрию" else "Установить PIN")}
        if(enabled)OutlinedButton(onClick={open(true)},modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Отключить блокировку")}
    }
    if(dialog){
        val valid=(!enabled||LockStore.valid(old))&&(disabling||LockStore.valid(pin)&&pin==repeat)
        AlertDialog(onDismissRequest={if(!busy){dialog=false;old="";pin="";repeat=""}},title={Text(if(disabling)"Отключить защиту?" else "Настроить PIN-код")},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(UiSpacing.small)){
            if(enabled)PinField(old,{old=it;error=""},"Текущий PIN")
            if(!disabling){
                PinField(pin,{pin=it;error=""},"Новый PIN (6 цифр)")
                PinField(repeat,{repeat=it;error=""},"Повтори PIN")
                if(LockStore.valid(pin)&&repeat.isNotEmpty()&&repeat!=pin)Text("PIN-коды не совпадают",color=MaterialTheme.colorScheme.error)
                if(supported(context))Row(verticalAlignment=Alignment.CenterVertically){Text("Разрешить биометрию",Modifier.weight(1f));Switch(checked=bio,onCheckedChange={bio=it})}
                Text("Если забудешь PIN и биометрия недоступна, открыть локальные данные не получится. Не забудь создать внешнюю резервную копию.",style=MaterialTheme.typography.bodySmall)
            }
            if(error.isNotEmpty())Text(error,color=MaterialTheme.colorScheme.error)
        }},confirmButton={Button(enabled=valid&&!busy,onClick={
            busy=true;val current=old;val next=if(disabling)null else pin;val allowBio=bio
            scope.launch{try{
                val ok=ru.epbloger.zaranee.notifications.Reminders.changeProtection(context){withContext(Dispatchers.Default){LockStore.configure(context,if(enabled)current else null,next,allowBio)}}
                if(ok){enabled=LockStore.enabled(context);dialog=false;old="";pin="";repeat="";onChanged()}
                else error=if(LockStore.remaining(context)>0)"Слишком много попыток. Подожди минуту." else "Неверный текущий PIN"
            }catch(e:CancellationException){throw e}catch(_:Exception){error="Не удалось сохранить настройки"}finally{busy=false}}
        },modifier=Modifier.heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text(if(disabling)"Отключить" else "Сохранить")}},dismissButton={TextButton(enabled=!busy,onClick={dialog=false;old="";pin="";repeat=""}){Text("Отмена")}})
    }
}
