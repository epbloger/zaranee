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

@Composable internal fun TaskCategoryPicker(selected:String,categories:List<String>,onSelect:(String)->Unit){
    var open by rememberSaveable{mutableStateOf(false)}
    var query by rememberSaveable{mutableStateOf("")}
    val all=remember(categories,selected){
        (categories+listOf("Дом","Автомобиль","Здоровье","Питомцы","Техника","Документы")+selected)
            .filter{it.isNotBlank()&&it!="Без категории"}.distinct().sortedWith(compareBy<String>{TaskSearchIndex.normalize(it)}.thenBy{it})
    }
    val visible=remember(all,query){val key=TaskSearchIndex.normalize(query.trim());all.filter{TaskSearchIndex.normalize(it).contains(key)}}
    OutlinedButton(onClick={query="";open=true},modifier=(Modifier.fillMaxWidth().testTag("task-category-select")).heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){
        Text("Категория: "+selected.ifBlank{"Без категории"})
    }
    if(open)AlertDialog(onDismissRequest={open=false},title={Text("Категория дела")},text={
        LazyColumn(Modifier.fillMaxWidth().testTag("category-editor-list"),verticalArrangement=Arrangement.spacedBy(UiSpacing.small)){
            item{OutlinedTextField(query,{query=it.take(101)},label={Text("Найти или создать категорию")},singleLine=true,isError=query.length>100,supportingText={if(query.length>100)Text("Не более 100 символов.") else if(query.isBlank())Text("Введи название или выбери готовую категорию.")},modifier=Modifier.fillMaxWidth().testTag("category-editor-query"))}
            item{TextButton(onClick={onSelect("");open=false},modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch)){Text("Без категории")}}
            items(visible,key={it}){name->
                TextButton(onClick={onSelect(name);open=false},modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch)){Text(if(name==selected)"✓ "+name else name)}
            }
            if(visible.isEmpty()&&query.isNotBlank())item{Text("Такой категории пока нет.",style=MaterialTheme.typography.bodySmall)}
        }
    },confirmButton={
        val value=query.trim()
        Button(enabled=value.isNotEmpty()&&value.length<=100,onClick={
            val match=all.firstOrNull{it==value}?:all.firstOrNull{TaskSearchIndex.normalize(it)==TaskSearchIndex.normalize(value)}
            onSelect(match?:value);open=false
        },modifier=Modifier.heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Выбрать название")}
    },dismissButton={TextButton(onClick={open=false}){Text("Отмена")}})
}
