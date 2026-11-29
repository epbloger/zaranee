package ru.epbloger.zaranee.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import ru.epbloger.zaranee.domain.TaskSearchIndex

@Composable internal fun CategoryFilterSelector(categories:List<String>,selected:String?,onSelect:(String?)->Unit){
    var open by rememberSaveable{mutableStateOf(false)}
    var query by rememberSaveable{mutableStateOf("")}
    val visible=remember(categories,query){
        val key=TaskSearchIndex.normalize(query).trim()
        categories.filter{TaskSearchIndex.normalize(it).contains(key)}
    }
    OutlinedButton(onClick={query="";open=true},modifier=(Modifier.fillMaxWidth().testTag("task-category-filter")).heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){
        Text("Категория: "+(selected?:"Все категории"))
    }
    if(open)AlertDialog(onDismissRequest={open=false},title={Text("Категория")},text={
        LazyColumn(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(UiSpacing.small)){
            if(categories.size>8||query.isNotBlank())item{OutlinedTextField(query,{query=it.take(100)},label={Text("Поиск категории")},singleLine=true,modifier=Modifier.fillMaxWidth())}
            item{TextButton(onClick={onSelect(null);open=false},modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch).testTag("category-filter-all")){Text("Все категории")}}
            if(visible.isEmpty())item{Text("Нет подходящих категорий.")}
            items(visible,key={it}){category->
                TextButton(onClick={onSelect(category);open=false},modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch)){
                    Text(if(category==selected)"✓ "+category else category)
                }
            }
        }
    },confirmButton={TextButton(onClick={open=false}){Text("Закрыть")}})
}
