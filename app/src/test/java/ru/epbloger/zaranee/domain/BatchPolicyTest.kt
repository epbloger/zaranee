package ru.epbloger.zaranee.domain

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class BatchPolicyTest{
    @Test fun eligibilityAndStaleReferences(){
        val date=LocalDate.of(2024,2,29)
        for(deleted in listOf(false,true))for(closed in listOf(false,true))for(paused in listOf(false,true))for(strict in listOf(false,true))for(counter in listOf(false,true))for(checklist in listOf(false,true))for(revision in listOf(-1L,0L,1L,Long.MAX_VALUE))for(due in listOf(null,date.toString(),"2024-02-28"))for(action in BatchAction.entries){
            val ref=BatchRef("a",revision)
            val item=BatchCandidate(ref,due,deleted,closed,paused,strict,counter,checklist)
            val expected=!deleted&&!closed&&!paused&&!counter&&revision in 0 until Long.MAX_VALUE&&when(action){BatchAction.COMPLETE->checklist;BatchAction.MOVE->!strict&&due!=null&&due!=date.toString()}
            assertEquals(expected,BatchPolicy.eligible(item,action,date))
            if(revision in 0 until Long.MAX_VALUE){
                assertEquals(expected,BatchPolicy.matches(listOf(ref),listOf(item),action,date))
                assertFalse(BatchPolicy.matches(listOf(ref.copy(revision=revision+1)),listOf(item),action,date))
            }
        }
        for(n in 0..100)assertEquals(n in 1..50,runCatching{BatchPolicy.validate((0 until n).map{BatchRef("id-"+it,0)})}.isSuccess)
        assertTrue(runCatching{BatchPolicy.validate(listOf(BatchRef("a",0),BatchRef("a",1)))}.isFailure)
    }
}
