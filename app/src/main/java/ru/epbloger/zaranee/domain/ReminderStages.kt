package ru.epbloger.zaranee.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** At most three stages; a late wake-up delivers only the newest elapsed stage. */
object ReminderStages {
    val presets=listOf(30,14,7,3,1,0)
    fun extras(primary:Int,encoded:String?):List<Int> {
        require(primary in 0..365)
        if(encoded==null)return emptyList()
        require(encoded.length<=7)
        val values=encoded.split(',').map{requireNotNull(it.toIntOrNull())}
        require(values.size in 1..2&&values.all{it in 0..365&&it!=primary}&&values.distinct().size==values.size)
        require(values.sortedDescending().joinToString(",")==encoded)
        return values
    }
    fun encode(primary:Int,values:Collection<Int>):String? {
        val encoded=values.sortedDescending().joinToString(",").ifEmpty{null}
        extras(primary,encoded)
        return encoded
    }
    fun validate(minute:Int?,primary:Int,encoded:String?){
        require(minute==null||minute in 0..1439)
        require(minute!=null||(primary==0&&encoded==null))
        extras(primary,encoded)
    }
    data class Stage(val lead:Int,val token:String,val at:Instant)
    data class Timeline(val current:Stage?,val next:Instant?,val laterSent:Boolean)
    fun timeline(occurrence:Long,due:LocalDate,minute:Int,primary:Int,encoded:String?,now:Instant,zone:ZoneId,sent:String?):Timeline {
        val stages=(extras(primary,encoded)+primary).sortedDescending().map{lead->
            Stage(lead,ReminderPolicy.identity(occurrence,due,minute,lead),AlarmTiming.personalTarget(due,minute,lead,zone,null))
        }
        val current=stages.lastOrNull{it.at<=now}
        val next=stages.firstOrNull{it.at>now}?.at
        val sentStage=stages.firstOrNull{it.token==sent?.substringBefore('|')}
        return Timeline(current,next,current!=null&&sentStage!=null&&sentStage.lead<current.lead)
    }
}
