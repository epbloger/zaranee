package ru.epbloger.zaranee.domain

import java.time.LocalDate

data class MoveState(val id:String,val due:String,val originalDue:String?,val revision:Long,val occurrence:Long)
data class MoveReceipt(val before:MoveState,val after:MoveState)

object MovePolicy {
    fun move(current:MoveState,target:LocalDate):MoveReceipt? {
        DataBounds.date(target)
        DataBounds.parse(current.due)
        DataBounds.optional(current.originalDue)
        require(current.occurrence in 0..current.revision)
        val due=target.toString()
        if(due==current.due)return null
        val original=current.originalDue?:current.due
        val next=current.copy(due=due,originalDue=original.takeUnless{it==due},revision=DataBounds.revision(current.revision),occurrence=DataBounds.revision(current.occurrence))
        return MoveReceipt(current,next)
    }

    fun undo(current:MoveState,receipt:MoveReceipt):MoveState? {
        if(current!=receipt.after)return null
        if(move(receipt.before,DataBounds.parse(receipt.after.due))!=receipt)return null
        return receipt.before.copy(revision=DataBounds.revision(current.revision),occurrence=DataBounds.revision(current.occurrence))
    }
}
