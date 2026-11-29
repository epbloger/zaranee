package ru.epbloger.zaranee.domain
import org.junit.Test
import org.junit.Assert.*
import java.time.*
class ReminderStagesTest{
    @Test fun selectsLatestElapsedStageAndSuppressesOlderAfterClockRollback(){
        val due=LocalDate.of(2024,2,29)
        val zone=ZoneId.of("Europe/Berlin")
        for(primary in 0..365)for(a in listOf(0,1,7,30,365))for(b in listOf(0,1,7,30,365)){
            val extra=listOf(a,b).distinct().filter{it!=primary}.sortedDescending()
            val encoded=ReminderStages.encode(primary,extra)
            assertEquals(extra,ReminderStages.extras(primary,encoded))
            val all=(extra+primary).sortedDescending()
            val targets=all.map{AlarmTiming.personalTarget(due,540,it,zone,null)}
            for(i in targets.indices){
                val at=targets[i]
                val plan=ReminderStages.timeline(0,due,540,primary,encoded,at,zone,null)
                assertEquals(all[i],plan.current?.lead)
                assertEquals(targets.getOrNull(i+1),plan.next)
                val previous=ReminderStages.timeline(0,due,540,primary,encoded,at.minusSeconds(1),zone,null)
                assertEquals(all.getOrNull(i-1),previous.current?.lead)
                val sent=ReminderPolicy.deliveryKey(ReminderPolicy.identity(0,due,540,all.last()),null)
                assertEquals(i<targets.lastIndex,ReminderStages.timeline(0,due,540,primary,encoded,at,zone,sent).laterSent)
            }
        }
    }
    @Test fun rejectsInvalidAndDuplicateOffsets(){
        for(bad in listOf("","1,1","2,3","1,2,3","366","-1","01"," 1","3,0"))
            assertTrue(runCatching{ReminderStages.extras(0,bad)}.isFailure)
        assertTrue(runCatching{ReminderStages.validate(null,0,"7")}.isFailure)
        ReminderStages.validate(540,30,"7,0")
    }
}
