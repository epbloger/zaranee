package ru.epbloger.zaranee.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow
import ru.epbloger.zaranee.domain.*
import java.time.LocalDate
import java.util.UUID

@Entity(tableName="tasks")
data class Task(@PrimaryKey val id:String=UUID.randomUUID().toString(), val title:String, val mode:String, val anchor:String, val interval:Int, val unit:String, val due:String?, val category:String="Без категории", val minutes:Int=10, val revision:Long=0, val deleted:Boolean=false, val closed:Boolean=false, val weekdays:String="", val assetId:String?=null, val counterStep:Long?=null, val counterBase:Long?=null) {
    fun rule()=Rule(Mode.valueOf(mode),LocalDate.parse(anchor),interval,UnitOfTime.valueOf(unit),weekdays.split(",").mapNotNull{it.toIntOrNull()}.toSet())
}
@Entity(tableName="completions", indices=[Index("taskId")])
data class Completion(@PrimaryKey val id:String=UUID.randomUUID().toString(), val taskId:String, val title:String, val completed:String, val scheduled:String?, val nextDue:String?, val previousClosed:Boolean, val revision:Long, val minutes:Int, val category:String, val assetId:String?=null, val counterReading:Long?=null)
@Entity(tableName="assets")
data class Asset(@PrimaryKey val id:String=UUID.randomUUID().toString(),val title:String,val model:String="",val purchaseDate:String?=null,val warrantyUntil:String?=null,val counterUnit:String="",val reading:Long?=null,val archived:Boolean=false,val revision:Long=0)
@Entity(tableName="readings",indices=[Index("assetId")])
data class Reading(@PrimaryKey val id:String=UUID.randomUUID().toString(),val assetId:String,val value:Long,val recordedAt:Long)
@Dao
abstract class TaskDao {
    @Query("SELECT * FROM tasks WHERE deleted=0 ORDER BY due IS NULL, due, title") abstract fun observe():Flow<List<Task>>
    @Query("SELECT * FROM tasks WHERE deleted=1 ORDER BY title") abstract fun trash():Flow<List<Task>>
    @Query("SELECT * FROM completions ORDER BY completed DESC, revision DESC") abstract fun history():Flow<List<Completion>>
    @Query("SELECT tasks.* FROM tasks LEFT JOIN assets ON assets.id=tasks.assetId WHERE tasks.deleted=0 AND tasks.closed=0 AND ((tasks.due IS NOT NULL AND tasks.due<=:today) OR (tasks.counterStep IS NOT NULL AND assets.reading IS NOT NULL AND assets.reading-tasks.counterBase>=tasks.counterStep)) ORDER BY tasks.due, tasks.title") abstract suspend fun dueTasks(today:String):List<Task>
    @Query("SELECT * FROM assets ORDER BY archived,title") abstract fun assets():Flow<List<Asset>>
    @Query("SELECT * FROM assets WHERE id=:id") abstract suspend fun getAsset(id:String):Asset?
    @Insert abstract suspend fun insertAsset(asset:Asset)
    @Update abstract suspend fun updateAsset(asset:Asset)
    @Insert abstract suspend fun insertReading(reading:Reading)
    @Query("SELECT * FROM readings WHERE assetId=:id ORDER BY recordedAt DESC") abstract fun readings(id:String):Flow<List<Reading>>
    @Transaction open suspend fun addReading(id:String,expectedRevision:Long,value:Long):Boolean {
        val a=getAsset(id) ?: return false
        if(a.revision!=expectedRevision || a.archived || a.counterUnit.isBlank())return false
        require(value>=0 && (a.reading==null || value>=a.reading)){"Показание не может быть меньше предыдущего"}
        insertReading(Reading(assetId=id,value=value,recordedAt=System.currentTimeMillis()))
        updateAsset(a.copy(reading=value,revision=a.revision+1))
        return true
    }
    @Transaction open suspend fun archiveAsset(id:String,expectedRevision:Long,archived:Boolean):Boolean{
        val a=getAsset(id)?:return false
        if(a.revision!=expectedRevision)return false
        updateAsset(a.copy(archived=archived,revision=a.revision+1))
        return true
    }
    @Query("SELECT * FROM tasks WHERE id=:id") abstract suspend fun get(id:String):Task?
    @Query("SELECT * FROM completions WHERE id=:id") abstract suspend fun getCompletion(id:String):Completion?
    @Insert protected abstract suspend fun insertTask(task:Task)
    @Transaction open suspend fun insert(task:Task){require(task.title.isNotBlank()&&task.minutes in 1..1440);task.rule();validateLink(task);insertTask(task)}
    private suspend fun validateLink(task:Task){
        val asset=task.assetId?.let{requireNotNull(getAsset(it))}
        if(task.counterStep!=null){require(asset?.reading!=null && task.counterBase!=null && task.counterStep>0 && task.counterBase>=0 && task.counterBase<=asset.reading);Math.addExact(task.counterBase,task.counterStep)}else require(task.counterBase==null)
    }
    @Insert abstract suspend fun insertCompletion(completion:Completion)
    @Update abstract suspend fun update(task:Task)
    @Delete abstract suspend fun deleteCompletion(completion:Completion)
    @Transaction open suspend fun complete(id:String, expectedRevision:Long, today:LocalDate):String? {
        val t=get(id) ?: return null
        if(t.deleted || t.closed || t.revision!=expectedRevision) return null
        val next=Schedule.next(t.rule(),t.due?.let(LocalDate::parse),today)?.toString()
        val reading=if(t.counterStep!=null) requireNotNull(t.assetId?.let{getAsset(it)?.reading}) else null
        val c=Completion(taskId=t.id,title=t.title,completed=today.toString(),scheduled=t.due,nextDue=next,previousClosed=t.closed,revision=t.revision+1,minutes=t.minutes,category=t.category,assetId=t.assetId,counterReading=t.counterBase)
        insertCompletion(c)
        update(t.copy(due=next,closed=t.mode==Mode.ONCE.name&&t.counterStep==null,revision=c.revision,counterBase=reading))
        return c.id
    }
    @Transaction open suspend fun undo(id:String):Boolean {
        val c=getCompletion(id) ?: return false
        val t=get(c.taskId) ?: return false
        if(t.deleted || t.revision!=c.revision) return false
        update(t.copy(due=c.scheduled,closed=c.previousClosed,revision=t.revision+1,counterBase=c.counterReading))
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
        validateLink(task)
        update(task.copy(revision=old.revision+1,deleted=false))
        return true
    }
}
@Database(entities=[Task::class,Completion::class,Asset::class,Reading::class],version=1,exportSchema=true)
abstract class ZaraneeDb:RoomDatabase(){abstract fun tasks():TaskDao}
