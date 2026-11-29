package ru.epbloger.zaranee.domain

/** Search keys and urgency are computed once per data/date snapshot, not inside the sort comparator. */
data class SearchTask(val id:String,val title:String,val category:String,val notes:String,val due:String?,val priority:Int,val closed:Boolean,val paused:Boolean,val counterDue:Boolean)
class TaskSearchIndex(tasks:List<SearchTask>,private val today:String,pinned:Set<String> = emptySet()){
    private data class Entry(val task:SearchTask,val key:String,val due:Boolean)
    private val rows=tasks.map{t->Entry(t,normalize(t.title+" "+t.category+" "+t.notes),!t.closed&&!t.paused&&(t.counterDue||t.due?.let{it<=today}==true))}
        .sortedWith(compareByDescending<Entry>{it.task.id in pinned}.thenByDescending{it.due}.thenByDescending{it.task.priority}.thenBy{it.task.due?:"9999-12-31"}.thenBy{it.task.title}.thenBy{it.task.id})
    private val soonEnd=java.time.LocalDate.parse(today).plusDays(7).coerceAtMost(java.time.LocalDate.of(9999,12,31)).toString()
    private fun soon(t:SearchTask)=!t.closed&&!t.paused&&!t.counterDue&&t.due!=null&&t.due>today&&t.due<=soonEnd
    private fun overdue(t:SearchTask)=!t.closed&&!t.paused&&t.due!=null&&t.due<today
    val soonCount=rows.count{soon(it.task)}
    val overdueCount=rows.count{overdue(it.task)}
    val dueCount=rows.count{it.due}
    val categories=tasks.map{it.category}.distinct().sortedWith(compareBy<String>{normalize(it)}.thenBy{it})
    fun find(query:String,filter:String,category:String?=null):List<String>{
        val key=normalize(query).trim()
        return rows.asSequence().filter{entry->
            val t=entry.task
            (category==null||t.category==category)&&(when(filter){"Сегодня"->entry.due;"Скоро"->soon(t);"Просрочено"->overdue(t);"Готово"->t.closed;"Пауза"->t.paused&&!t.closed;else->!t.closed&&!t.paused})&&entry.key.contains(key)
        }.map{it.task.id}.toList()
    }
    companion object{
        fun normalize(value:String)=value.lowercase().replace('ё','е')
    }
}
