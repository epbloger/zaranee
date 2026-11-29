package ru.epbloger.zaranee.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import ru.epbloger.zaranee.backup.BackupCodec
import ru.epbloger.zaranee.backup.BackupSnapshot
import ru.epbloger.zaranee.domain.*
import java.time.LocalDate
import java.util.UUID

/** A reusable task definition, not a live task or completion. */
@Entity(tableName="personal_templates")
@Serializable
data class PersonalTemplate(@PrimaryKey val id:String,val title:String,val taskJson:String){
    internal fun validatedSeed():Task{
        require(id.isNotBlank()&&id.length<=128&&title.isNotBlank()&&title.length<=200&&taskJson.length<=32000)
        val task=Json.decodeFromString(Task.serializer(),taskJson)
        require(task.id=="template"&&task.title==title&&!task.deleted&&!task.closed&&!task.paused&&task.revision==0L&&task.occurrence==0L&&task.checkedMask==0L)
        require(task.assetId==null&&task.counterStep==null&&task.counterBase==null&&task.originalDue==null)
        require(task.due==task.firstDate())
        BackupCodec.validate(BackupSnapshot(tasks=listOf(task)))
        return task
    }
    internal fun withCategory(source:String,target:String):PersonalTemplate?{
        val seed=validatedSeed()
        if(seed.category!=source)return null
        return copy(taskJson=Json.encodeToString(Task.serializer(),seed.copy(category=target))).also{it.validatedSeed()}
    }
    internal fun toDraft(today:LocalDate):Task{
        val seed=validatedSeed()
        val old=seed.rule()
        // Preserve the original phase and calendar day, including a 31st or leap day.
        // Re-anchoring to a clamped February date would permanently change the rule.
        val fixed=!seed.specialSchedule()&&old.mode in setOf(Mode.FIXED,Mode.MONTH_DAY,Mode.YEARLY,Mode.MONTH_END,Mode.MONTH_NTH_WEEKDAY,Mode.MONTH_LAST_WEEKDAY)
        val rule=if(fixed)old else old.copy(anchor=DataBounds.date(today))
        val due=if(fixed)Schedule.fixedAfter(rule,today.minusDays(1)) else Schedule.first(rule)
        return seed.copy(id=UUID.randomUUID().toString(),anchor=rule.anchor.toString(),due=if(seed.specialSchedule())seed.copy(anchor=rule.anchor.toString()).firstDate(today)else due?.let(DataBounds::date)?.toString())
    }
    companion object{
        internal fun fromTask(task:Task):PersonalTemplate{
            val seed=task.copy(id="template",revision=0,occurrence=0,deleted=false,closed=false,paused=false,checkedMask=0,assetId=null,counterStep=null,counterBase=null,originalDue=null,due=task.firstDate())
            val row=PersonalTemplate(UUID.randomUUID().toString(),seed.title,Json.encodeToString(Task.serializer(),seed))
            row.validatedSeed()
            return row
        }
    }
}
