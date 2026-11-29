package ru.epbloger.zaranee.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow
import ru.epbloger.zaranee.domain.*
import java.time.LocalDate
import java.util.UUID
import java.io.File
import kotlinx.serialization.Serializable
import ru.epbloger.zaranee.backup.BackupCodec
import ru.epbloger.zaranee.backup.BackupSnapshot

@Entity(tableName="tasks")
@Serializable
data class Task(@PrimaryKey val id:String=UUID.randomUUID().toString(), val title:String, val mode:String, val anchor:String, val interval:Int, val unit:String, val due:String?, val category:String="Без категории", val minutes:Int=10, val revision:Long=0, val deleted:Boolean=false, val closed:Boolean=false, val weekdays:String="", val assetId:String?=null, val counterStep:Long?=null, val counterBase:Long?=null,val paused:Boolean=false,val reminderMinute:Int?=null,val reminderLeadDays:Int=0,val priority:Int=1,val strictDeadline:Boolean=false,val flexDays:Int=0,val originalDue:String?=null,val notes:String="",val checklist:String="",val checkedMask:Long=0,val occurrence:Long=0,val reminderExtraDays:String?=null,val followUpTitle:String?=null,val followUpDays:Int?=null,val intradayTimes:String?=null,val goalTarget:Int?=null,val goalLabel:String?=null) {
    fun specialSchedule()=intradayTimes!=null||goalTarget!=null
    fun selectedDays()=rule().weekdays
    fun dailyDate(day:LocalDate)=IntradaySchedule.nextDay(LocalDate.parse(anchor),day,selectedDays())
    fun goalPeriod(day:LocalDate)=GoalPeriod.of(LocalDate.parse(anchor),day,UnitOfTime.valueOf(unit))
    fun firstDate(day:LocalDate=LocalDate.parse(anchor)):String?=when{goalTarget!=null->goalPeriod(day).end.toString();intradayTimes!=null->dailyDate(day)?.toString()?:DataBounds.latest.toString();else->Schedule.first(rule())?.toString()}
    fun validateGoal(){if(goalTarget==null){require(goalLabel==null);return};require(goalTarget in 1..GoalPeriod.MAX_TARGET&&!goalLabel.isNullOrBlank()&&goalLabel.length<=40&&intradayTimes==null&&mode==Mode.FIXED.name&&interval==1&&unit in setOf("DAY","WEEK","MONTH")&&weekdays.isEmpty()&&due!=null&&due>=anchor&&!closed&&counterStep==null&&counterBase==null&&originalDue==null&&flexDays==0&&checklist.isBlank()&&checkedMask==0L&&followUpTitle==null&&followUpDays==null&&reminderMinute==null&&reminderLeadDays==0&&reminderExtraDays==null);require(goalPeriod(LocalDate.parse(due)).end.toString()==due)}
    fun dailySlots():List<Int> = intradayTimes?.let(IntradaySchedule::decode).orEmpty()
    fun validateIntraday(){if(intradayTimes!=null){val slots=dailySlots();require(mode==Mode.FIXED.name&&interval==1&&unit==UnitOfTime.DAY.name&&selectedDays().all{it in 1..7}&&due!=null&&due>=anchor&&!closed&&counterStep==null&&counterBase==null&&originalDue==null&&flexDays==0&&checklist.isBlank()&&checkedMask==0L&&followUpTitle==null&&followUpDays==null&&reminderLeadDays==0&&reminderExtraDays==null&&(reminderMinute==null||reminderMinute==slots.first()));require(dailyDate(LocalDate.parse(due))?.toString()==due||due==DataBounds.latest.toString())}}
    fun steps()=checklist.lines().map{it.trim()}.filter{it.isNotEmpty()}
    fun checklistComplete()=checkedMask==((1L shl steps().size)-1)
    fun rule()=Rule(Mode.valueOf(mode),LocalDate.parse(anchor),interval,UnitOfTime.valueOf(unit),weekdays.split(",").mapNotNull{it.toIntOrNull()}.toSet())
}
@Entity(tableName="completions", indices=[Index("taskId")])
@Serializable
data class Completion(@PrimaryKey val id:String=UUID.randomUUID().toString(), val taskId:String, val title:String, val completed:String, val scheduled:String?, val nextDue:String?, val previousClosed:Boolean, val revision:Long, val minutes:Int, val category:String, val assetId:String?=null, val counterReading:Long?=null,val previousCounterBase:Long?=null,val skipped:Boolean=false,val costMinor:Long?=null,val actualMinutes:Int?=null,val note:String="",val previousOriginalDue:String?=null,val checklist:String="",val previousCheckedMask:Long=0,val createdFollowUpId:String?=null,val scheduledMinute:Int?=null,val goalAmount:Int?=null,val goalLabel:String?=null,val goalPeriodUnit:String?=null,val markedMinute:Int?=null)
@Entity(tableName="assets")
@Serializable
data class Asset(@PrimaryKey val id:String=UUID.randomUUID().toString(),val title:String,val model:String="",val purchaseDate:String?=null,val warrantyUntil:String?=null,val counterUnit:String="",val reading:Long?=null,val archived:Boolean=false,val revision:Long=0,val serial:String="",val purchaseCostMinor:Long?=null,val notes:String="",val storagePlace:String?=null,val consumables:String?=null,val partNumber:String?=null)
@Entity(tableName="readings",indices=[Index("assetId")])
@Serializable
data class Reading(@PrimaryKey val id:String=UUID.randomUUID().toString(),val assetId:String,val value:Long,val recordedAt:Long)
@Entity(tableName="attachments",indices=[Index("assetId")])
@Serializable
data class Attachment(@PrimaryKey val id:String=UUID.randomUUID().toString(),val assetId:String,val name:String,val mime:String,val size:Int,val sha256:String)
@Entity(tableName="attachment_chunks",primaryKeys=["attachmentId","part"])
@Serializable
data class AttachmentChunk(val attachmentId:String,val part:Int,val encoded:String)
data class HistoryExportSnapshot(val completions:List<Completion>,val assets:List<Asset>)
fun Task.batchCandidate()=BatchCandidate(BatchRef(id,revision),due,deleted,closed,paused,strictDeadline,counterStep!=null||specialSchedule(),checklistComplete())
sealed class BatchReceipt {
    data class Completed(val ids:List<String>):BatchReceipt()
    data class Moved(val receipts:List<MoveReceipt>):BatchReceipt()
}
@Dao
abstract class TaskDao {
    @Query("SELECT * FROM tasks WHERE deleted=0 ORDER BY due IS NULL, due, title") abstract fun observe():Flow<List<Task>>
    @Query("SELECT * FROM tasks WHERE deleted=1 ORDER BY title") abstract fun trash():Flow<List<Task>>
    @Query("SELECT * FROM completions ORDER BY completed DESC, revision DESC") abstract fun history():Flow<List<Completion>>
    @Query("SELECT * FROM completions WHERE :taskId IS NULL OR taskId=:taskId ORDER BY completed DESC, revision DESC,id") protected abstract suspend fun exportRows(taskId:String?):List<Completion>
    @Transaction open suspend fun exportHistory(taskId:String?):HistoryExportSnapshot=HistoryExportSnapshot(exportRows(taskId),allAssets())
    @Query("SELECT tasks.* FROM tasks LEFT JOIN assets ON assets.id=tasks.assetId WHERE tasks.deleted=0 AND tasks.closed=0 AND tasks.paused=0 AND tasks.intradayTimes IS NULL AND tasks.goalTarget IS NULL AND ((tasks.due IS NOT NULL AND tasks.due<=:today) OR (tasks.counterStep IS NOT NULL AND assets.reading IS NOT NULL AND assets.reading-tasks.counterBase>=tasks.counterStep)) ORDER BY tasks.due, tasks.title") protected abstract suspend fun ordinaryDueTasks(today:String):List<Task>
    @Query("SELECT * FROM tasks WHERE goalTarget IS NOT NULL AND deleted=0 AND closed=0 AND paused=0") abstract suspend fun activeGoalTasks():List<Task>
    @Query("SELECT * FROM completions WHERE goalAmount IS NOT NULL AND scheduled>=:day") abstract suspend fun activeGoalMarks(day:String):List<Completion>
    @Query("SELECT * FROM completions WHERE taskId=:id AND goalAmount IS NOT NULL AND scheduled=:end") abstract suspend fun goalMarks(id:String,end:String):List<Completion>
    @Query("SELECT * FROM tasks WHERE intradayTimes IS NOT NULL AND deleted=0 AND closed=0 AND paused=0") abstract suspend fun activeIntradayTasks():List<Task>
    @Query("SELECT * FROM tasks WHERE intradayTimes IS NOT NULL AND deleted=0 AND closed=0 AND paused=0 AND due<:today AND revision<=9223372036854775783 ORDER BY due,id LIMIT 64") protected abstract suspend fun intradayRolloverCandidates(today:String):List<Task>
    @Query("SELECT * FROM completions WHERE scheduledMinute IS NOT NULL AND scheduled=:day") abstract suspend fun intradayMarks(day:String):List<Completion>
    @Query("SELECT * FROM completions WHERE taskId=:id AND scheduled=:day AND scheduledMinute IS NOT NULL") abstract suspend fun intradayMarksForTask(id:String,day:String):List<Completion>
    @Transaction open suspend fun dueTasks(today:String):List<Task>{
        val marks=intradayMarks(today).groupBy{it.taskId}
        val day=DataBounds.parse(today)
        val daily=activeIntradayTasks().filter{t->t.dailyDate(day)==day&&t.dailySlots().any{minute->marks[t.id].orEmpty().none{it.scheduledMinute==minute}}}
        val goalMarks=activeGoalMarks(today).groupBy{it.taskId}
        val goals=activeGoalTasks().filter{t->t.anchor<=today&&t.goalProgress(day,goalMarks[t.id].orEmpty())<requireNotNull(t.goalTarget)}
        val ordinary=ordinaryDueTasks(today)
        return if(daily.isEmpty()&&goals.isEmpty())ordinary else (ordinary+daily+goals).sortedWith(compareBy<Task>{it.due}.thenBy{it.title})
    }
    /** Close a tracked day atomically. Long dormant gaps remain gaps rather than
     * generating an unbounded number of records. Each worker handles a bounded batch. */
    private suspend fun rolloverTask(t:Task,today:LocalDate):Task{
        val due=DataBounds.parse(requireNotNull(t.due))
        if(due>=today)return t
        val marks=intradayMarksForTask(t.id,due.toString())
        val remaining=if(t.dailyDate(due)==due)t.dailySlots().filter{minute->marks.none{it.scheduledMinute==minute}}else emptyList()
        val next=t.dailyDate(today)?:DataBounds.latest
        var revision=t.revision
        var occurrence=t.occurrence
        for(minute in remaining){
            revision=DataBounds.revision(revision)
            occurrence=DataBounds.revision(occurrence)
            insertCompletion(Completion(taskId=t.id,title=t.title,completed=due.toString(),scheduled=due.toString(),nextDue=next.toString(),previousClosed=false,revision=revision,minutes=t.minutes,category=t.category,assetId=t.assetId,skipped=true,scheduledMinute=minute))
        }
        if(revision==t.revision){revision=DataBounds.revision(revision);occurrence=DataBounds.revision(occurrence)}
        return t.copy(due=next.toString(),revision=revision,occurrence=occurrence).also{update(it)}
    }
    @Transaction open suspend fun rolloverIntraday(today:LocalDate){
        DataBounds.date(today);require(today<=LocalDate.now())
        for(t in intradayRolloverCandidates(today.toString()))rolloverTask(t,today)
    }
    /** Each time is a separate immutable history record. A stale click cannot write twice. */
    @Transaction open suspend fun markIntraday(id:String,expectedRevision:Long,day:LocalDate,minute:Int,skipped:Boolean=false):String?{
        var t=get(id)?:return null
        if(t.intradayTimes==null||t.deleted||t.closed||t.paused||t.revision!=expectedRevision)return null
        DataBounds.date(day)
        if(day!=LocalDate.now()||t.dailyDate(day)!=day||minute !in t.dailySlots())return null
        // Close a previous tracked day even if the user opens the app before the reminder worker.
        if(requireNotNull(t.due)<day.toString())t=rolloverTask(t,day)
        val marks=intradayMarksForTask(id,day.toString())
        if(marks.any{it.scheduledMinute==minute})return null
        val dayText=day.toString()
        val next=if(t.dailySlots().all{m->m==minute||marks.any{it.scheduledMinute==m}}&&day<DataBounds.latest)(t.dailyDate(day.plusDays(1))?:DataBounds.latest).toString() else dayText
        val rev=DataBounds.revision(t.revision)
        val c=Completion(taskId=id,title=t.title,completed=dayText,scheduled=dayText,nextDue=next,previousClosed=false,revision=rev,minutes=t.minutes,category=t.category,assetId=t.assetId,skipped=skipped,scheduledMinute=minute,markedMinute=if(skipped)null else currentLocalMinute())
        insertCompletion(c)
        update(t.copy(due=next,revision=rev,occurrence=DataBounds.revision(t.occurrence)))
        return c.id
    }
    /** A progress entry is not a generic task completion; target and period are enforced transactionally. */
    @Transaction open suspend fun addGoalProgress(id:String,expectedRevision:Long,day:LocalDate,amount:Int):String?{
        val t=get(id)?:return null
        val target=t.goalTarget?:return null
        if(t.deleted||t.paused||t.closed||t.revision!=expectedRevision||day!=LocalDate.now()||day.toString()<t.anchor||amount !in 1..target)return null
        val end=t.goalPeriod(day).end.toString()
        val progress=t.goalProgress(day,goalMarks(id,end))
        if(amount>target-progress)return null
        val rev=DataBounds.revision(t.revision)
        val c=Completion(taskId=id,title=t.title,completed=day.toString(),scheduled=end,nextDue=end,previousClosed=false,revision=rev,minutes=t.minutes,category=t.category,assetId=t.assetId,goalAmount=amount,goalLabel=t.goalLabel,goalPeriodUnit=t.unit,markedMinute=currentLocalMinute())
        insertCompletion(c)
        update(t.copy(due=end,revision=rev,occurrence=DataBounds.revision(t.occurrence)))
        return c.id
    }
    @Query("SELECT * FROM assets ORDER BY archived,title") abstract fun assets():Flow<List<Asset>>
    @Query("SELECT * FROM assets WHERE id=:id") abstract suspend fun getAsset(id:String):Asset?
    @Insert protected abstract suspend fun insertAssetRow(asset:Asset)
    @Transaction open suspend fun insertAsset(asset:Asset){validateAsset(asset);insertAssetRow(asset);asset.reading?.let{insertReading(Reading(assetId=asset.id,value=it,recordedAt=System.currentTimeMillis()))}}
    private fun validateAsset(asset:Asset){
        require(asset.title.isNotBlank()&&asset.title.length<=200&&asset.model.length<=200&&asset.serial.length<=200&&asset.notes.length<=2000)
        require(listOf(asset.storagePlace,asset.consumables,asset.partNumber).all{it==null||it.length<=200})
        require(asset.purchaseCostMinor==null||asset.purchaseCostMinor in 0..Money.MAX_MINOR)
        require(asset.reading==null||asset.reading>=0);require((asset.counterUnit.isBlank())==(asset.reading==null))
        DataBounds.optional(asset.purchaseDate);DataBounds.optional(asset.warrantyUntil)
        require(asset.id.isNotBlank()&&asset.id.length<=119&&asset.counterUnit.length<=40&&asset.revision>=0)
        require(asset.purchaseDate==null||asset.warrantyUntil==null||asset.purchaseDate<=asset.warrantyUntil)
    }
    @Update protected abstract suspend fun updateAsset(asset:Asset)
    @Transaction open suspend fun editAsset(asset:Asset,expectedRevision:Long):Boolean{
        val old=getAsset(asset.id)?:return false
        if(old.revision!=expectedRevision)return false
        val updated=asset.copy(reading=old.reading,counterUnit=old.counterUnit,archived=old.archived,revision=DataBounds.revision(old.revision))
        validateAsset(updated);updateAsset(updated)
        if(old.warrantyUntil!=updated.warrantyUntil){
            val reminder=get("warranty-"+old.id)
            if(reminder!=null&&!reminder.deleted&&reminder.assetId==old.id){
                val date=updated.warrantyUntil
                if(date==null)update(reminder.copy(paused=true,reminderMinute=null,reminderLeadDays=0,reminderExtraDays=null,revision=DataBounds.revision(reminder.revision),occurrence=DataBounds.revision(reminder.occurrence)))
                else {
                    val revised=reminder.copy(title=("Гарантия: "+updated.title).take(200),mode=Mode.ONCE.name,anchor=date,due=date,interval=1,unit=UnitOfTime.DAY.name,weekdays="",counterStep=null,counterBase=null,originalDue=null,closed=false,paused=false,strictDeadline=true,flexDays=0,reminderMinute=540,reminderLeadDays=14,reminderExtraDays=null,intradayTimes=null,goalTarget=null,goalLabel=null,revision=DataBounds.revision(reminder.revision),occurrence=DataBounds.revision(reminder.occurrence))
                    validateLink(revised)
                    update(revised)
                }
            }
        }
        return true
    }
    @Transaction open suspend fun warrantyReminder(id:String,expectedRevision:Long):Boolean{
        val a=getAsset(id)?:return false
        val date=a.warrantyUntil?:return false
        if(a.archived||a.revision!=expectedRevision)return false
        val key="warranty-"+a.id
        val old=get(key)
        if(old!=null&&old.assetId!=a.id)return false
        if(old!=null&&!old.deleted&&!old.closed&&!old.paused&&old.due==date&&old.reminderMinute!=null)return true
        val t=Task(id=key,title=("Гарантия: "+a.title).take(200),mode=Mode.ONCE.name,anchor=date,interval=1,unit=UnitOfTime.DAY.name,due=date,category="Гарантии",minutes=5,assetId=a.id,strictDeadline=true,reminderMinute=540,reminderLeadDays=14,revision=if(old==null)0 else DataBounds.revision(old.revision),occurrence=if(old==null)0 else DataBounds.revision(old.occurrence))
        if(old==null)insertTask(t)else update(t)
        return true
    }
    @Insert protected abstract suspend fun insertReading(reading:Reading)
    @Query("SELECT * FROM readings WHERE assetId=:id ORDER BY recordedAt DESC") abstract fun readings(id:String):Flow<List<Reading>>
    @Transaction open suspend fun addReading(id:String,expectedRevision:Long,value:Long):Boolean {
        val a=getAsset(id) ?: return false
        if(a.revision!=expectedRevision || a.archived || a.counterUnit.isBlank())return false
        require(value>=0 && (a.reading==null || value>=a.reading)){"Показание не может быть меньше предыдущего"}
        if(value==a.reading)return true
        insertReading(Reading(assetId=id,value=value,recordedAt=System.currentTimeMillis()))
        updateAsset(a.copy(reading=value,revision=DataBounds.revision(a.revision)))
        return true
    }
    @Transaction open suspend fun archiveAsset(id:String,expectedRevision:Long,archived:Boolean):Boolean{
        val a=getAsset(id)?:return false
        if(a.revision!=expectedRevision)return false
        updateAsset(a.copy(archived=archived,revision=DataBounds.revision(a.revision)))
        return true
    }
    @Query("SELECT * FROM attachments WHERE assetId=:assetId ORDER BY name") abstract fun attachments(assetId:String):Flow<List<Attachment>>
    @Query("SELECT * FROM attachments WHERE id=:id") protected abstract suspend fun getAttachment(id:String):Attachment?
    @Query("SELECT * FROM attachment_chunks WHERE attachmentId=:id ORDER BY part") protected abstract suspend fun chunks(id:String):List<AttachmentChunk>
    @Query("SELECT COALESCE(SUM(size),0) FROM attachments") protected abstract suspend fun totalAttachmentSize():Long
    @Query("SELECT COALESCE(SUM(size),0) FROM attachments") abstract fun observeAttachmentSize():Flow<Long>
    @Query("SELECT * FROM attachments ORDER BY id") protected abstract suspend fun allAttachments():List<Attachment>
    @Query("SELECT * FROM attachment_chunks ORDER BY attachmentId,part") protected abstract suspend fun allChunks():List<AttachmentChunk>
    @Insert protected abstract suspend fun importAttachments(rows:List<Attachment>)
    @Insert protected abstract suspend fun importChunks(rows:List<AttachmentChunk>)
    @Query("DELETE FROM attachment_chunks WHERE attachmentId=:id") protected abstract suspend fun deleteChunks(id:String)
    @Query("DELETE FROM attachments WHERE id=:id") protected abstract suspend fun deleteAttachmentRow(id:String)
    @Query("DELETE FROM attachment_chunks") protected abstract suspend fun clearChunks()
    @Query("DELETE FROM attachments") protected abstract suspend fun clearAttachments()
    @Transaction open suspend fun addAttachment(file:Attachment,parts:List<AttachmentChunk>){
        require(requireNotNull(getAsset(file.assetId)).archived.not())
        require(totalAttachmentSize()+file.size<=ru.epbloger.zaranee.domain.AttachmentData.MAX_TOTAL)
        ru.epbloger.zaranee.domain.AttachmentData.validate(file,parts)
        importAttachments(listOf(file));importChunks(parts)
    }
    @Transaction open suspend fun readAttachment(id:String):Pair<Attachment,ByteArray>?{
        val file=getAttachment(id)?:return null
        return file to ru.epbloger.zaranee.domain.AttachmentData.decode(file,chunks(id))
    }
    @Transaction open suspend fun deleteAttachment(id:String,assetId:String):Boolean{
        val file=getAttachment(id)?:return false
        if(file.assetId!=assetId)return false
        deleteChunks(id);deleteAttachmentRow(id);return true
    }
    @Query("SELECT * FROM tasks ORDER BY id") protected abstract suspend fun allTasks():List<Task>
    @Query("SELECT * FROM assets ORDER BY id") protected abstract suspend fun allAssets():List<Asset>
    @Query("SELECT * FROM completions ORDER BY id") protected abstract suspend fun allCompletions():List<Completion>
    @Query("SELECT * FROM readings ORDER BY id") protected abstract suspend fun allReadings():List<Reading>
    @Query("DELETE FROM completions") protected abstract suspend fun clearCompletions()
    @Query("DELETE FROM readings") protected abstract suspend fun clearReadings()
    @Query("DELETE FROM tasks") protected abstract suspend fun clearTasks()
    @Query("DELETE FROM assets") protected abstract suspend fun clearAssets()
    @Insert protected abstract suspend fun importTasks(rows:List<Task>)
    @Insert protected abstract suspend fun importAssets(rows:List<Asset>)
    @Insert protected abstract suspend fun importCompletions(rows:List<Completion>)
    @Insert protected abstract suspend fun importReadings(rows:List<Reading>)
    @Query("SELECT * FROM personal_templates ORDER BY title,id") abstract fun observePersonalTemplates():Flow<List<PersonalTemplate>>
    @Query("SELECT * FROM personal_templates ORDER BY id") protected abstract suspend fun allPersonalTemplates():List<PersonalTemplate>
    @Query("SELECT COUNT(*) FROM personal_templates") protected abstract suspend fun personalTemplateCount():Int
    @Insert protected abstract suspend fun insertPersonalTemplate(row:PersonalTemplate)
    @Insert protected abstract suspend fun importPersonalTemplates(rows:List<PersonalTemplate>)
    @Query("DELETE FROM personal_templates") protected abstract suspend fun clearPersonalTemplates()
    @Query("DELETE FROM personal_templates WHERE id=:id") protected abstract suspend fun deletePersonalTemplateRow(id:String):Int
    @Transaction open suspend fun savePersonalTemplate(id:String,expectedRevision:Long):Boolean{
        val source=get(id)?:return false
        if(source.deleted||source.revision!=expectedRevision)return false
        val row=PersonalTemplate.fromTask(source)
        if(allPersonalTemplates().any{it.title==row.title&&it.taskJson==row.taskJson})return true
        if(personalTemplateCount()>=200)return false
        insertPersonalTemplate(row)
        return true
    }
    @Transaction open suspend fun deletePersonalTemplate(id:String):Boolean=deletePersonalTemplateRow(id)==1
    @Transaction open suspend fun snapshot():BackupSnapshot=BackupSnapshot(allTasks(),allCompletions(),allAssets(),allReadings(),allAttachments(),allChunks(),allPersonalTemplates())
    @Transaction open suspend fun replaceAll(replacement:BackupSnapshot,safetyFile:File){
        BackupCodec.validate(replacement)
        val previous=snapshot().normalized()
        if(previous==replacement.normalized())return
        // An empty database must not overwrite the last recoverable nonempty snapshot.
        if(previous!=BackupSnapshot()||!BackupCodec.safetyExists(safetyFile))BackupCodec.writeSafety(safetyFile,previous)
        clearChunks();clearAttachments();clearCompletions();clearReadings();clearTasks();clearAssets();clearPersonalTemplates()
        importAssets(replacement.assets);importTasks(replacement.tasks);importReadings(replacement.readings);importCompletions(replacement.completions);importAttachments(replacement.attachments);importChunks(replacement.attachmentChunks);importPersonalTemplates(replacement.personalTemplates)
        require(snapshot().normalized()==replacement.normalized()){"Backup restore verification failed"}
    }
    @Query("SELECT tasks.* FROM tasks JOIN assets ON assets.id=tasks.assetId WHERE tasks.deleted=0 AND tasks.closed=0 AND tasks.paused=0 AND assets.archived=0 AND tasks.counterStep IS NOT NULL AND tasks.counterBase IS NOT NULL AND assets.reading IS NOT NULL AND assets.reading-tasks.counterBase>=tasks.counterStep ORDER BY tasks.id") abstract suspend fun counterReminderTasks():List<Task>
    @Query("SELECT * FROM tasks WHERE deleted=0 AND closed=0 AND paused=0 AND reminderMinute IS NOT NULL AND due IS NOT NULL") abstract suspend fun individualReminderTasks():List<Task>
    @Query("SELECT * FROM tasks WHERE id=:id") abstract suspend fun get(id:String):Task?
    @Query("SELECT * FROM completions WHERE id=:id") abstract suspend fun getCompletion(id:String):Completion?
    @Insert protected abstract suspend fun insertTask(task:Task)
    @Transaction open suspend fun insert(task:Task){require(task.title.isNotBlank()&&task.title.length<=200&&task.minutes in 1..1440);task.rule();validateLink(task);insertTask(task)}
    @Transaction open suspend fun duplicateTask(id:String,expectedRevision:Long,today:LocalDate):String? {
        val source=get(id)?:return null
        if(source.deleted||source.revision!=expectedRevision)return null
        val reading=if(source.counterStep!=null)source.assetId?.let{getAsset(it)?.reading} else null
        val duplicate=source.copyForNewTask(UUID.randomUUID().toString(),today,reading)
        validateLink(duplicate)
        insertTask(duplicate)
        return duplicate.id
    }
    private suspend fun validateLink(task:Task){
        require(task.revision>=0&&task.occurrence in 0..task.revision&&task.id.isNotBlank()&&task.id.length<=128&&task.category.length in 1..100)
        DataBounds.parse(task.anchor);DataBounds.optional(task.due);DataBounds.optional(task.originalDue)
        require(task.weekdays.isEmpty()||task.weekdays.split(",").all{it.toIntOrNull() in 1..7})
        TaskStateBounds.validate(task.rule(),task.due,task.closed,task.counterStep,task.originalDue)
        task.validateIntraday();task.validateGoal()
        ReminderStages.validate(task.reminderMinute,task.reminderLeadDays,task.reminderExtraDays)
        FollowUpPolicy.validate(task.followUpTitle,task.followUpDays)
        require(task.priority in 0..2&&task.flexDays in 0..30&&(!task.strictDeadline||task.flexDays==0)&&task.notes.length<=2000)
        require(task.steps().size<=20&&task.steps().all{it.length<=120}&&task.checklist.length<=2500&&task.checkedMask in 0..((1L shl task.steps().size)-1))
        task.originalDue?.let{LocalDate.parse(it);require(task.due!=null)}
        val asset=task.assetId?.let{requireNotNull(getAsset(it))}
        if(task.counterStep!=null){require(asset?.reading!=null && task.counterBase!=null && task.counterStep>0 && task.counterBase>=0 && task.counterBase<=asset.reading);DataBounds.counter(task.counterBase,task.counterStep)}else require(task.counterBase==null)
    }
    @Insert protected abstract suspend fun insertCompletion(completion:Completion)
    @Update protected abstract suspend fun update(task:Task)
    @Delete protected abstract suspend fun deleteCompletion(completion:Completion)
    @Delete protected abstract suspend fun deleteGeneratedTask(task:Task)
    @Query("SELECT MAX(completed) FROM completions WHERE taskId=:id AND skipped=0") protected abstract suspend fun latestCompletion(id:String):String?
    @Transaction open suspend fun complete(id:String, expectedRevision:Long, today:LocalDate, costMinor:Long?=null, actualMinutes:Int?=null,note:String="",allowIncomplete:Boolean=false):String? {
        val t=get(id) ?: return null
        if(t.deleted || t.closed || t.paused || t.revision!=expectedRevision || t.specialSchedule()) return null
        require(costMinor==null||costMinor in 0..999999999999L)
        require(actualMinutes==null||actualMinutes in 1..1440)
        require(note.length<=2000)
        require(allowIncomplete||t.checklistComplete())
        DataBounds.date(today);require(today<=LocalDate.now())
        require(t.counterStep==null||today==LocalDate.now()){"Для счётчика используется текущее показание"}
        require(latestCompletion(id)?.let{today.toString()>=it}!=false)
        val next=Schedule.next(t.rule(),(t.originalDue?:t.due)?.let(LocalDate::parse),today)?.let(DataBounds::date)?.toString()
        val reading=if(t.counterStep!=null) requireNotNull(t.assetId?.let{getAsset(it)?.reading}) else null
        if(reading!=null)DataBounds.counter(reading,requireNotNull(t.counterStep))
        val completionId=UUID.randomUUID().toString()
        val follow=t.followUpTitle?.let{title->
            val date=FollowUpPolicy.due(today,requireNotNull(t.followUpDays)).toString()
            Task(id=FollowUpPolicy.taskId(completionId),title=title,mode=Mode.ONCE.name,anchor=date,interval=1,unit=UnitOfTime.DAY.name,due=date,category=t.category,assetId=t.assetId,reminderMinute=t.reminderMinute)
        }
        if(follow!=null){validateLink(follow);insertTask(follow)}
        val c=Completion(id=completionId,taskId=t.id,title=t.title,completed=today.toString(),scheduled=t.due,nextDue=next,previousClosed=t.closed,revision=DataBounds.revision(t.revision),minutes=t.minutes,category=t.category,assetId=t.assetId,counterReading=reading,previousCounterBase=t.counterBase,costMinor=costMinor,actualMinutes=actualMinutes,note=note.trim(),previousOriginalDue=t.originalDue,checklist=t.checklist,previousCheckedMask=t.checkedMask,createdFollowUpId=follow?.id,markedMinute=if(today==LocalDate.now())currentLocalMinute()else null)
        insertCompletion(c)
        update(t.copy(due=next,closed=t.mode==Mode.ONCE.name&&t.counterStep==null,revision=c.revision,counterBase=reading,originalDue=null,checkedMask=0,occurrence=DataBounds.revision(t.occurrence)))
        return c.id
    }
    @Transaction open suspend fun undo(id:String):Boolean {
        val c=getCompletion(id) ?: return false
        val t=get(c.taskId) ?: return false
        if(!t.canUndoCompletion(c))return false
        val follow=c.createdFollowUpId?.let{id->
            if(id!=FollowUpPolicy.taskId(c.id))return false
            val row=get(id)?:return false
            if(!row.isPristineFollowUp())return false
            row
        }
        val restored=t.copy(due=c.scheduled,closed=c.previousClosed,revision=DataBounds.revision(t.revision),counterBase=c.previousCounterBase,originalDue=c.previousOriginalDue,checkedMask=c.previousCheckedMask,occurrence=DataBounds.revision(t.occurrence))
        validateLink(restored)
        update(restored)
        deleteCompletion(c)
        follow?.let{deleteGeneratedTask(it)}
        return true
    }
    @Transaction open suspend fun insertMany(tasks:List<Task>){require(tasks.size<=200&&tasks.map{it.id}.distinct().size==tasks.size);for(t in tasks){require(t.title.isNotBlank()&&t.title.length<=200&&t.minutes in 1..1440);t.rule();validateLink(t);insertTask(t)}}
    @Transaction open suspend fun setPaused(id:String,expectedRevision:Long,paused:Boolean):Boolean{
        val t=get(id)?:return false
        if(t.deleted||t.closed||t.revision!=expectedRevision)return false
        update(t.copy(paused=paused,revision=DataBounds.revision(t.revision),due=if(!paused&&t.specialSchedule())t.firstDate(LocalDate.now())else t.due));return true
    }
    @Transaction open suspend fun skip(id:String,expectedRevision:Long,today:LocalDate):String?{
        val t=get(id)?:return null
        if(t.deleted||t.closed||t.paused||t.revision!=expectedRevision||t.counterStep!=null||t.due==null||t.specialSchedule())return null
        DataBounds.date(today);require(today<=LocalDate.now())
        val current=DataBounds.parse(t.due)
        val next=Schedule.next(t.rule(),(t.originalDue?:t.due).let{LocalDate.parse(it)},maxOf(current,today))?.let(DataBounds::date)?.toString()
        val c=Completion(taskId=t.id,title=t.title,completed=today.toString(),scheduled=t.due,nextDue=next,previousClosed=t.closed,revision=DataBounds.revision(t.revision),minutes=t.minutes,category=t.category,assetId=t.assetId,skipped=true,previousOriginalDue=t.originalDue,checklist=t.checklist,previousCheckedMask=t.checkedMask)
        insertCompletion(c);update(t.copy(due=next,closed=t.mode==Mode.ONCE.name,revision=c.revision,originalDue=null,checkedMask=0,occurrence=DataBounds.revision(t.occurrence)));return c.id
    }
    @Query("SELECT DISTINCT category FROM tasks UNION SELECT DISTINCT category FROM completions") abstract fun usedCategories():Flow<List<String>>
    @Query("SELECT * FROM tasks WHERE category=:name") protected abstract suspend fun categoryTasks(name:String):List<Task>
    @Query("UPDATE completions SET category=:target WHERE category=:source") protected abstract suspend fun reclassifyHistory(source:String,target:String):Int
    @Update protected abstract suspend fun updateTemplate(row:PersonalTemplate)
    /** Rename or remove a label, never delete its content. All references move atomically. */
    @Transaction open suspend fun reclassifyCategory(source:String,target:String):Boolean{
        require(source.isNotBlank()&&source.length<=100&&source!="Без категории")
        require(target.isNotBlank()&&target==target.trim()&&target.length<=100&&source!=target)
        val affected=categoryTasks(source)
        val templates=allPersonalTemplates().mapNotNull{it.withCategory(source,target)}
        // Revision changes reject stale widget/editor actions; the schedule itself stays unchanged.
        for(t in affected)update(t.copy(category=target,revision=DataBounds.revision(t.revision)))
        val count=reclassifyHistory(source,target)
        for(row in templates)updateTemplate(row)
        return affected.isNotEmpty()||count>0||templates.isNotEmpty()
    }
    @Query("SELECT DISTINCT taskId FROM completions WHERE createdFollowUpId=:id AND taskId!=:id") protected abstract suspend fun parentTaskIds(id:String):List<String>
    @Query("UPDATE completions SET createdFollowUpId=NULL WHERE createdFollowUpId=:id") protected abstract suspend fun unlinkFollowUp(id:String)
    @Query("DELETE FROM completions WHERE taskId=:id") protected abstract suspend fun purgeTaskHistory(id:String)
    @Query("DELETE FROM tasks WHERE id=:id AND deleted=1 AND revision=:expectedRevision") protected abstract suspend fun purgeTaskRow(id:String,expectedRevision:Long):Int
    /** Explicit permanent deletion of one trashed task and only its history. */
    @Transaction open suspend fun purgeDeletedTask(id:String,expectedRevision:Long):Boolean{
        val t=get(id)?:return false
        if(!t.deleted||t.revision!=expectedRevision)return false
        // Keep parent history and any generated children. Invalidate undo receipts referring to this row.
        for(parentId in parentTaskIds(id)){
            val parent=requireNotNull(get(parentId))
            update(parent.copy(revision=DataBounds.revision(parent.revision)))
        }
        unlinkFollowUp(id)
        purgeTaskHistory(id)
        check(purgeTaskRow(id,expectedRevision)==1)
        return true
    }
    @Transaction open suspend fun setDeleted(id:String,expectedRevision:Long,deleted:Boolean):Boolean {
        val t=get(id) ?: return false
        if(t.revision!=expectedRevision) return false
        update(t.copy(deleted=deleted,revision=DataBounds.revision(t.revision)));return true
    }
    private fun movable(t:Task):Boolean = !t.deleted&&!t.closed&&!t.paused&&!t.strictDeadline&&t.due!=null&&!t.specialSchedule()
    private fun moveState(t:Task)=MoveState(t.id,requireNotNull(t.due),t.originalDue,t.revision,t.occurrence)
    private fun withMoveState(t:Task,state:MoveState)=t.copy(due=state.due,originalDue=state.originalDue,revision=state.revision,occurrence=state.occurrence)
    private suspend fun performMove(id:String,expectedRevision:Long,date:LocalDate):MoveReceipt? {
        val t=get(id)?:return null
        if(!movable(t)||t.revision!=expectedRevision)return null
        val receipt=MovePolicy.move(moveState(t),date)?:return null
        val next=withMoveState(t,receipt.after)
        validateLink(next)
        update(next)
        return receipt
    }
    @Transaction open suspend fun move(id:String,expectedRevision:Long,date:LocalDate):Boolean =
        performMove(id,expectedRevision,date)!=null
    @Transaction open suspend fun moveWithUndo(id:String,expectedRevision:Long,date:LocalDate):MoveReceipt? =
        performMove(id,expectedRevision,date)
    @Transaction open suspend fun undoMove(receipt:MoveReceipt):Boolean {
        val t=get(receipt.after.id)?:return false
        if(!movable(t))return false
        val state=MovePolicy.undo(moveState(t),receipt)?:return false
        val next=withMoveState(t,state)
        validateLink(next)
        update(next)
        return true
    }
    /** Throw on any stale or invalid row so Room rolls back the entire transaction. */
    @Transaction open suspend fun applyBatch(refs:List<BatchRef>,action:BatchAction,target:LocalDate):BatchReceipt{
        BatchPolicy.validate(refs)
        DataBounds.date(target)
        val candidates=refs.map{requireNotNull(get(it.id)).batchCandidate()}
        require(BatchPolicy.matches(refs,candidates,action,target))
        return when(action){
            BatchAction.COMPLETE->BatchReceipt.Completed(refs.map{requireNotNull(complete(it.id,it.revision,target))})
            BatchAction.MOVE->BatchReceipt.Moved(refs.map{requireNotNull(performMove(it.id,it.revision,target))})
        }
    }
    @Transaction open suspend fun undoBatch(receipt:BatchReceipt){
        when(receipt){
            is BatchReceipt.Completed->{
                require(receipt.ids.size in 1..BatchPolicy.MAX&&receipt.ids.distinct().size==receipt.ids.size)
                receipt.ids.forEach{require(undo(it))}
            }
            is BatchReceipt.Moved->{
                require(receipt.receipts.size in 1..BatchPolicy.MAX&&receipt.receipts.map{it.after.id}.distinct().size==receipt.receipts.size)
                receipt.receipts.forEach{require(undoMove(it))}
            }
        }
    }
    @Transaction open suspend fun toggleStep(id:String,expectedRevision:Long,index:Int):Boolean{
        val t=get(id)?:return false
        if(t.deleted||t.closed||t.paused||t.revision!=expectedRevision||index !in t.steps().indices)return false
        update(t.copy(checkedMask=t.checkedMask xor (1L shl index),revision=DataBounds.revision(t.revision)));return true
    }
    @Transaction open suspend fun applyPlan(moves:List<PlannedMove>,today:LocalDate):Boolean{
        DataBounds.date(today)
        require(moves.map{it.id}.distinct().size==moves.size)
        moves.forEach{DataBounds.date(it.from);DataBounds.date(it.to)}
        val updates=mutableListOf<Task>()
        for(m in moves){
            val t=get(m.id)?:return false
            if(t.deleted||t.closed||t.paused||t.strictDeadline||t.flexDays==0||t.counterStep!=null||t.specialSchedule()||t.revision!=m.revision||t.due!=m.from.toString())return false
            val original=LocalDate.parse(t.originalDue?:t.due)
            if(m.from<today||m.to<today||m.to>today.plusDays(6)||m.to<original.minusDays(t.flexDays.toLong())||m.to>original.plusDays(t.flexDays.toLong()))return false
            val receipt=MovePolicy.move(moveState(t),m.to)?:return false
            val updated=withMoveState(t,receipt.after)
            validateLink(updated)
            updates+=updated
        }
        updates.forEach{update(it)}
        return true
    }
    @Transaction open suspend fun edit(task:Task, expectedRevision:Long):Boolean {
        val old=get(task.id) ?: return false
        if(old.deleted || old.revision!=expectedRevision) return false
        require(task.title.isNotBlank() && task.title.length<=200 && task.minutes in 1..1440)
        task.rule()
        validateLink(task)
        val sameOccurrence=old.rule()==task.rule()&&old.due==task.due&&old.closed==task.closed&&old.intradayTimes==task.intradayTimes&&old.goalTarget==task.goalTarget&&old.goalLabel==task.goalLabel
        update(task.copy(revision=DataBounds.revision(old.revision),deleted=false,occurrence=if(sameOccurrence)old.occurrence else DataBounds.revision(old.occurrence)))
        return true
    }
}
@Database(entities=[Task::class,Completion::class,Asset::class,Reading::class,Attachment::class,AttachmentChunk::class,PersonalTemplate::class],version=5,exportSchema=true)
abstract class ZaraneeDb:RoomDatabase(){abstract fun tasks():TaskDao}
