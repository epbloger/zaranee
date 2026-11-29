package ru.epbloger.zaranee.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ru.epbloger.zaranee.data.Asset
import ru.epbloger.zaranee.domain.TaskSearchIndex

@Composable internal fun AssetSelector(assets:List<Asset>,selected:String?,onSelect:(String?)->Unit){
    var open by rememberSaveable{mutableStateOf(false)}
    var query by rememberSaveable{mutableStateOf("")}
    val current=assets.firstOrNull{it.id==selected}
    val results=remember(assets,selected,query){
        val q=TaskSearchIndex.normalize(query).trim()
        assets.filter{(!it.archived||it.id==selected)&&TaskSearchIndex.normalize(it.title+" "+it.model+" "+it.serial).contains(q)}
    }
    OutlinedButton(onClick={query="";open=true},modifier=(Modifier.fillMaxWidth()).heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text(current?.title?:"Без вещи")}
    if(open)AlertDialog(onDismissRequest={open=false},title={Text("Выбрать вещь")},text={Column(verticalArrangement=Arrangement.spacedBy(UiSpacing.small)){
        OutlinedTextField(query,{query=it.take(200)},label={Text("Поиск")},singleLine=true,modifier=Modifier.fillMaxWidth())
        TextButton(onClick={onSelect(null);open=false}){Text("Без вещи")}
        if(results.isEmpty())Text("Ничего не найдено")
        LazyColumn(Modifier.fillMaxWidth().heightIn(max=260.dp)){
            items(results,key={it.id}){a->TextButton(onClick={onSelect(a.id);open=false},modifier=Modifier.fillMaxWidth()){
                Column(Modifier.fillMaxWidth()){Text(a.title);if(a.model.isNotBlank())Text(a.model,style=MaterialTheme.typography.bodySmall);if(a.archived)Text("В архиве")}
            }}
        }
    }},confirmButton={TextButton(onClick={open=false}){Text("Закрыть")}})
}
