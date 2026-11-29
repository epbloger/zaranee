package ru.epbloger.zaranee.ui
import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import ru.epbloger.zaranee.domain.DocumentHandoff

class DocumentSession(private val savedState:SavedStateHandle):ViewModel(){
    private val handoff=DocumentHandoff<Uri>(savedState.get<String>("document_owner"))
    var sequence by mutableIntStateOf(0)
        private set
    fun begin(owner:String):Boolean{
        if(!handoff.begin(owner))return false
        savedState["document_owner"]=owner
        return true
    }
    fun finish(uri:Uri?){handoff.finish(uri);savedState.remove<String>("document_owner");sequence++}
    fun consume(owner:String)=handoff.consume(owner)
}
class DocumentGateway internal constructor(val session:DocumentSession,private val launchIntent:(Intent)->Unit){
    fun launch(owner:String,intent:Intent):Boolean{
        if(!session.begin(owner))return false
        return try{launchIntent(intent);true}catch(_:Exception){session.finish(null);false}
    }
}
val LocalDocumentGateway=staticCompositionLocalOf<DocumentGateway?>{null}
@Composable fun rememberDocumentGateway():DocumentGateway{
    val session:DocumentSession=viewModel()
    val launcher=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){result->
        session.finish(if(result.resultCode==Activity.RESULT_OK)result.data?.data else null)
    }
    return remember(session,launcher){DocumentGateway(session){launcher.launch(it)}}
}
@Composable internal fun <I> rememberDocumentRequest(owner:String,contract:ActivityResultContract<I,Uri?>,onFailure:()->Unit,onResult:(Uri?)->Unit): (I)->Unit {
    val context=LocalContext.current
    val gateway=LocalDocumentGateway.current
    val callback by rememberUpdatedState(onResult)
    val failure by rememberUpdatedState(onFailure)
    if(gateway==null){
        val launcher=rememberLauncherForActivityResult(contract){callback(it)}
        return {input->try{launcher.launch(input)}catch(_:Exception){failure()}}
    }
    val sequence=gateway.session.sequence
    LaunchedEffect(gateway,owner,sequence){gateway.session.consume(owner)?.let{callback(it.value)}}
    return {input->try{if(!gateway.launch(owner,contract.createIntent(context,input)))failure()}catch(_:Exception){failure()}}
}
