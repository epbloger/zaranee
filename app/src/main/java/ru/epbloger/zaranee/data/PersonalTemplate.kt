package ru.epbloger.zaranee.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import ru.epbloger.zaranee.backup.BackupCodec
import ru.epbloger.zaranee.backup.BackupSnapshot
import ru.epbloger.zaranee.domain.*
import java.time.LocalDate
import java.time.YearMonth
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
        require(task.due==Schedule.first(task.rule())?.toString())
        BackupCodec.validate(BackupSnapshot(tasks=listOf(task)))
        return task
    }
    internal fun toDraft(today:LocalDate):Task{
        val seed=validatedSeed()
        val old=seed.rule()
        val anchor=when(old.mode){
            Mode.MONTH_DAY->{
                val month=YearMonth.from(today)
                val day=old.anchor.dayOfMonth
                val current=month.atDay(minOf(day,month.lengthOfMonth()))
                if(current>=today)current else month.plusMonths(1).let{it.atDay(minOf(day,it.lengthOfMonth()))}
            }
            Mode.YEARLY->{
                fun forYear(year:Int):LocalDate{
                    val month=YearMonth.of(year,old.anchor.month)
                    return month.atDay(minOf(old.anchor.dayOfMonth,month.lengthOfMonth()))
                }
                forYear(today.year).let{if(it>=today)it else forYear(today.year+1)}
            }
            else->today
        }
        val rule=old.copy(anchor=DataBounds.date(anchor))
        return seed.copy(id=UUID.randomUUID().toString(),anchor=rule.anchor.toString(),due=Schedule.first(rule)?.let(DataBounds::date)?.toString())
    }
    companion object{
        internal fun fromTask(task:Task):PersonalTemplate{
            val seed=task.copy(id="template",revision=0,occurrence=0,deleted=false,closed=false,paused=false,checkedMask=0,assetId=null,counterStep=null,counterBase=null,originalDue=null,due=Schedule.first(task.rule())?.toString())
            val row=PersonalTemplate(UUID.randomUUID().toString(),seed.title,Json.encodeToString(Task.serializer(),seed))
            row.validatedSeed()
            return row
        }
    }
}
