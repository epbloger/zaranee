package ru.epbloger.zaranee.backup

import android.util.AtomicFile
import kotlinx.serialization.Serializable
import kotlinx.serialization.Required
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.encodeToStream
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.ExperimentalSerializationApi
import ru.epbloger.zaranee.domain.BackupPayload
import ru.epbloger.zaranee.data.*
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.time.LocalDate
import ru.epbloger.zaranee.domain.DataBounds
import ru.epbloger.zaranee.domain.GoalPeriod
import ru.epbloger.zaranee.domain.UnitOfTime
import ru.epbloger.zaranee.domain.FileIntegrity
import ru.epbloger.zaranee.domain.Mode
import ru.epbloger.zaranee.domain.TaskStateBounds
import ru.epbloger.zaranee.domain.ReminderStages
import ru.epbloger.zaranee.domain.RecoveryFile
import ru.epbloger.zaranee.domain.FollowUpPolicy

@Serializable
data class BackupSnapshot(@Required val tasks:List<Task> = emptyList(),@Required val completions:List<Completion> = emptyList(),@Required val assets:List<Asset> = emptyList(),@Required val readings:List<Reading> = emptyList(),@Required val attachments:List<Attachment> = emptyList(),@Required val attachmentChunks:List<AttachmentChunk> = emptyList(),val personalTemplates:List<PersonalTemplate> = emptyList()){
    fun normalized()=copy(tasks=tasks.sortedBy{it.id},completions=completions.sortedBy{it.id},assets=assets.sortedBy{it.id},readings=readings.sortedBy{it.id},attachments=attachments.sortedBy{it.id},attachmentChunks=attachmentChunks.sortedWith(compareBy<AttachmentChunk>{it.attachmentId}.thenBy{it.part}),personalTemplates=personalTemplates.sortedBy{it.id})
}
@Serializable private data class Envelope(val version:Int,val sha256:String,val payload:String)
@OptIn(ExperimentalSerializationApi::class)
object BackupCodec {
    const val MAX_BYTES=BackupPayload.MAX_BYTES
    private val json=Json{encodeDefaults=true;ignoreUnknownKeys=false}
    private fun hash(payload:String)=MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.UTF_8)).joinToString(""){ "%02x".format(it.toInt() and 255) }
    fun encode(snapshot:BackupSnapshot):ByteArray {
        validate(snapshot)
        val normalized=snapshot.normalized()
        return BackupPayload.encode{stream->json.encodeToStream(BackupSnapshot.serializer(),normalized,stream)}
    }
    fun decode(bytes:ByteArray):BackupSnapshot {
        require(bytes.isNotEmpty()&&bytes.size<=MAX_BYTES)
        if(BackupPayload.matches(bytes))return BackupPayload.decode(bytes){stream->
            json.decodeFromStream(BackupSnapshot.serializer(),stream)
        }.also(::validate)
        // Legacy JSON envelope (version 1), including previously encrypted exports.
        val envelope=json.decodeFromString(Envelope.serializer(),bytes.decodeToString(throwOnInvalidSequence=true))
        require(envelope.version==1&&envelope.sha256==hash(envelope.payload)){"Backup version or checksum mismatch"}
        return json.decodeFromString(BackupSnapshot.serializer(),envelope.payload).also(::validate)
    }
    fun read(input:InputStream):ByteArray=FileIntegrity.readBounded(input,MAX_BYTES)
    fun writeSafety(file:File,snapshot:BackupSnapshot){
        val bytes=encode(snapshot)
        try{
            // Normalize any legacy AtomicFile recovery before the verified atomic replacement.
            if(safetyExists(file))AtomicFile(file).openRead().use{}
            RecoveryFile.replace(file,bytes)
        }finally{bytes.fill(0)}
    }
    fun safetyExists(file:File)=file.exists()||File(file.path+".bak").exists()
    fun readSafety(file:File):BackupSnapshot=AtomicFile(file).openRead().use{decode(read(it))}
    fun validate(s:BackupSnapshot){
        require(s.tasks.size<=100000&&s.assets.size<=100000&&s.completions.size<=500000&&s.readings.size<=500000)
        fun ids(values:List<String>){require(values.all{it.isNotBlank()&&it.length<=128}&&values.toSet().size==values.size)}
        fun date(value:String?){DataBounds.optional(value)}
        fun title(value:String){require(value.isNotBlank()&&value.length<=200)}
        ids(s.tasks.map{it.id});ids(s.assets.map{it.id});ids(s.completions.map{it.id});ids(s.readings.map{it.id})
        val assetMap=s.assets.associateBy{it.id}
        val taskMap=s.tasks.associateBy{it.id}
        ids(s.attachments.map{it.id})
        require(s.personalTemplates.size<=200)
        ids(s.personalTemplates.map{it.id})
        s.personalTemplates.forEach{it.validatedSeed()}
        require(s.attachments.sumOf{it.size.toLong()}<=ru.epbloger.zaranee.domain.AttachmentData.MAX_TOTAL)
        val fileMap=s.attachments.associateBy{it.id}
        require(s.attachmentChunks.all{it.attachmentId in fileMap})
        val parts=s.attachmentChunks.groupBy{it.attachmentId}
        for(file in s.attachments){require(file.assetId in assetMap);ru.epbloger.zaranee.domain.AttachmentData.validate(file,parts[file.id].orEmpty())}
        for(a in s.assets){
            title(a.title);require(listOf(a.storagePlace,a.consumables,a.partNumber).all{it==null||it.length<=200});require(a.id.length<=119);date(a.purchaseDate);date(a.warrantyUntil)
            require(a.revision>=0 && (a.reading==null||a.reading>=0) && (a.counterUnit.isBlank()==(a.reading==null)))
            require(a.purchaseDate==null||a.warrantyUntil==null||a.warrantyUntil>=a.purchaseDate)
            require(a.counterUnit.length<=40&&a.model.length<=200&&a.serial.length<=200&&a.notes.length<=2000&& (a.purchaseCostMinor==null||a.purchaseCostMinor in 0..999999999999L))
        }
        for(t in s.tasks){
            title(t.title);date(t.anchor);date(t.due);t.rule()
            require(t.minutes in 1..1440&&t.revision>=0&&t.occurrence in 0..t.revision&&t.category.length in 1..100)
            require(t.weekdays.isEmpty()||t.weekdays.split(",").all{it.toIntOrNull() in 1..7})
            TaskStateBounds.validate(t.rule(),t.due,t.closed,t.counterStep,t.originalDue)
            t.validateIntraday();t.validateGoal()
            ReminderStages.validate(t.reminderMinute,t.reminderLeadDays,t.reminderExtraDays)
            FollowUpPolicy.validate(t.followUpTitle,t.followUpDays)
            require(t.priority in 0..2&&t.flexDays in 0..30&&(!t.strictDeadline||t.flexDays==0)&&t.notes.length<=2000)
            require(t.steps().size<=20&&t.steps().all{it.length<=120}&&t.checklist.length<=2500&&t.checkedMask in 0..((1L shl t.steps().size)-1))
            date(t.originalDue);require(t.originalDue==null||t.due!=null)
            val a=t.assetId?.let{requireNotNull(assetMap[it])}
            if(t.counterStep!=null){
                val reading=requireNotNull(a?.reading)
                val baseline=requireNotNull(t.counterBase)
                require(t.counterStep>0&&baseline>=0&&baseline<=reading)
                DataBounds.counter(baseline,t.counterStep)
            }else require(t.counterBase==null)
        }
        require(s.completions.map{it.taskId to it.revision}.distinct().size==s.completions.size)
        require(s.completions.filter{it.scheduledMinute!=null}.map{Triple(it.taskId,it.scheduled,it.scheduledMinute)}.distinct().size==s.completions.count{it.scheduledMinute!=null})
        for(c in s.completions){
            val task=requireNotNull(taskMap[c.taskId])
            title(c.title);date(c.completed);date(c.scheduled);date(c.nextDue)
            require(c.markedMinute==null||!c.skipped&&c.markedMinute in 0..1439)
            if(c.goalAmount!=null){require(c.goalAmount in 1..GoalPeriod.MAX_TARGET&&!c.goalLabel.isNullOrBlank()&&c.goalLabel.length<=40&&c.goalPeriodUnit in setOf("DAY","WEEK","MONTH")&&c.scheduled!=null&&c.scheduled>=c.completed&&c.nextDue==c.scheduled&&c.scheduledMinute==null&&!c.skipped&&!c.previousClosed&&c.counterReading==null&&c.previousCounterBase==null&&c.createdFollowUpId==null);val date=LocalDate.parse(c.completed);require(GoalPeriod.of(date,date,UnitOfTime.valueOf(requireNotNull(c.goalPeriodUnit))).end.toString()==c.scheduled)}else require(c.goalLabel==null&&c.goalPeriodUnit==null)
            c.scheduledMinute?.let{require(it in 0..1439&&c.scheduled==c.completed&&c.nextDue!=null&&c.nextDue>=c.completed&&!c.previousClosed&&c.counterReading==null&&c.previousCounterBase==null&&c.createdFollowUpId==null)}
            require(c.minutes in 1..1440&&c.category.length in 1..100&&c.revision>0&&c.revision<=task.revision)
            c.assetId?.let{require(assetMap.containsKey(it))}
            require(c.counterReading==null||c.counterReading>=0)
            require(c.previousCounterBase==null||c.previousCounterBase>=0)
            require(c.costMinor==null||c.costMinor in 0..999999999999L)
            require(c.actualMinutes==null||c.actualMinutes in 1..1440)
            require(c.note.length<=2000)
            date(c.previousOriginalDue)
            val steps=c.checklist.lines().map{it.trim()}.filter{it.isNotEmpty()}
            require(steps.size<=20&&steps.all{it.length<=120}&&c.checklist.length<=2500&&c.previousCheckedMask in 0..((1L shl steps.size)-1))
            require(!c.skipped||(c.costMinor==null&&c.actualMinutes==null&&c.note.isEmpty()&&c.createdFollowUpId==null))
            c.createdFollowUpId?.let{id->require(id==FollowUpPolicy.taskId(c.id)&&id!=c.taskId&&taskMap.containsKey(id))}
            if(c.revision==task.revision&&!task.deleted){
                require(task.due==c.nextDue&&task.checklist==c.checklist&&task.assetId==c.assetId)
                if(c.scheduledMinute!=null)require(task.intradayTimes!=null&&c.scheduledMinute in task.dailySlots())
                if(c.goalAmount!=null)require(task.goalTarget!=null&&task.goalLabel==c.goalLabel&&task.unit==c.goalPeriodUnit)
                TaskStateBounds.validate(task.rule(),c.scheduled,c.previousClosed,task.counterStep,c.previousOriginalDue)
                if(task.counterStep!=null){
                    val reading=requireNotNull(task.assetId?.let{assetMap[it]?.reading})
                    val previous=requireNotNull(c.previousCounterBase)
                    require(previous in 0..reading&&c.counterReading==task.counterBase)
                    DataBounds.counter(previous,task.counterStep)
                }else require(c.previousCounterBase==null&&c.counterReading==null)
            }
        }
        for(r in s.readings){
            val a=requireNotNull(assetMap[r.assetId])
            require(r.value>=0&&r.recordedAt>=0&&a.reading!=null&&r.value<=a.reading)
        }
    }
}
