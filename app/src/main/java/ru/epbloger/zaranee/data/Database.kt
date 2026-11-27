package ru.epbloger.zaranee.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow
import ru.epbloger.zaranee.domain.*
import java.time.LocalDate
import java.util.UUID

@Entity(tableName="tasks")
data class Task(@PrimaryKey val id:String=UUID.randomUUID().toString(), val title:String, val mode:String, val anchor:String, val interval:Int, val unit:String, val due:String?, val category:String="Без категории", val minutes:Int=10, val revision:Long=0, val deleted:Boolean=false, val closed:Boolean=false, val weekdays:String="") {
    fun rule()=Rule(Mode.valueOf(mode),LocalDate.parse(anchor),interval,UnitOfTime.valueOf(unit),weekdays.split(",").mapNotNull{it.toIntOrNull()}.toSet())
}
@Entity(tableName="completions", indices=[Index("taskId")])
data class Completion(@PrimaryKey val id:String=UUID.randomUUID().toString(), val taskId:String, val title:String, val completed:String, val scheduled:String?, val nextDue:String?, val previousClosed:Boolean, val revision:Long, val minutes:Int, val category:String)
@Dao
abstract class TaskDao {
    @Query("SELECT * FROM tasks WHERE deleted=0 ORDER BY due IS NULL, due, title") abstract fun observe():Flow<List<Task>>
    @Query("SELECT * FROM tasks WHERE deleted=1 ORDER BY title") abstract fun trash():Flow<List<Task>>
    @Query("SELECT * FROM completions ORDER BY completed DESC, revision DESC") abstract fun history():Flow<List<Completion>>
    @Query("SELECT * FROM tasks WHERE deleted=0 AND closed=0 AND due IS NOT NULL AND due<=:today ORDER BY due, title") abstract suspend fun dueTasks(today:String):List<Task>
    @Query("SELECT * FROM tasks WHERE id=:id") abstract suspend fun get(id:String):Task?
    @Query("SELECT * FROM completions WHERE id=:id") abstract suspend fun getCompletion(id:String):Completion?
    @Insert abstract suspend fun insert(task:Task)
    @Insert abstract suspend fun insertCompletion(completion:Completion)
    @Update abstract suspend fun update(task:Task)
    @Delete abstract suspend fun deleteCompletion(completion:Completion)
    @Transaction open suspend fun complete(id:String, expectedRevision:Long, today:LocalDate):String? {
        val t=get(id) ?: return null
        if(t.deleted || t.closed || t.revision!=expectedRevision) return null
        val next=Schedule.next(t.rule(),t.due?.let(LocalDate::parse),today)?.toString()
        val c=Completion(taskId=t.id,title=t.title,completed=today.toString(),scheduled=t.due,nextDue=next,previousClosed=t.closed,revision=t.revision+1,minutes=t.minutes,category=t.category)
        insertCompletion(c)
        update(t.copy(due=next,closed=t.mode==Mode.ONCE.name,revision=c.revision))
        return c.id
    }
    @Transaction open suspend fun undo(id:String):Boolean {
        val c=getCompletion(id) ?: return false
        val t=get(c.taskId) ?: return false
        if(t.deleted || t.revision!=c.revision) return false
        update(t.copy(due=c.scheduled,closed=c.previousClosed,revision=t.revision+1))
        deleteCompletion(c)
        return true
    }
    @Transaction open suspend fun setDeleted(id:String,expectedRevision:Long,deleted:Boolean):Boolean {
        val t=get(id) ?: return false
        if(t.revision!=expectedRevision) return false
        update(t.copy(deleted=deleted,revision=t.revision+1));return true
    }
    @Transaction open suspend fun move(id:String,expectedRevision:Long,date:LocalDate):Boolean {
        val t=get(id) ?: return false
        if(t.deleted || t.closed || t.revision!=expectedRevision) return false
        update(t.copy(due=date.toString(),revision=t.revision+1));return true
    }
    @Transaction open suspend fun edit(task:Task, expectedRevision:Long):Boolean {
        val old=get(task.id) ?: return false
        if(old.deleted || old.revision!=expectedRevision) return false
        require(task.title.isNotBlank() && task.minutes in 1..1440)
        task.rule()
        update(task.copy(revision=old.revision+1,deleted=false))
        return true
    }
}
@Database(entities=[Task::class,Completion::class],version=1,exportSchema=true)
abstract class ZaraneeDb:RoomDatabase(){abstract fun tasks():TaskDao}
