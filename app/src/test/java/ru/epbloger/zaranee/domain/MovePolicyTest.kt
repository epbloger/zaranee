package ru.epbloger.zaranee.domain

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class MovePolicyTest {
    @Test fun moveAndUndoPreserveDatesAndRejectStaleVersions(){
        val dates=listOf(DataBounds.earliest,LocalDate.of(2024,2,29),LocalDate.of(2024,3,1),DataBounds.latest)
        for(due in dates)for(original in listOf(null)+dates.map{it.toString()})for(target in dates)for(revision in 0L..40L) {
            val before=MoveState("a",due.toString(),original,revision,revision)
            val receipt=MovePolicy.move(before,target)
            if(due==target){assertNull(receipt);continue}
            val result=requireNotNull(receipt)
            assertEquals(target.toString(),result.after.due)
            assertEquals((original?:due.toString()).takeUnless{it==target.toString()},result.after.originalDue)
            assertEquals(before.copy(revision=revision+2,occurrence=revision+2),MovePolicy.undo(result.after,result))
            assertNull(MovePolicy.undo(result.after.copy(id="b"),result))
            assertNull(MovePolicy.undo(result.after.copy(revision=revision+2),result))
        }
    }
    @Test fun overflowAndInvalidDatesCannotBeAccepted(){
        val state=MoveState("a","2024-02-29",null,Long.MAX_VALUE,0)
        assertTrue(runCatching{MovePolicy.move(state,DataBounds.latest)}.isFailure)
        assertNull(MovePolicy.move(state,LocalDate.parse(state.due)))
        assertTrue(runCatching{MovePolicy.move(state,DataBounds.latest.plusDays(1))}.isFailure)
    }
}
