package ru.epbloger.zaranee.domain

import java.time.LocalDate

enum class BatchAction { COMPLETE, MOVE }
data class BatchRef(val id:String,val revision:Long)
data class BatchCandidate(val ref:BatchRef,val due:String?,val deleted:Boolean,val closed:Boolean,val paused:Boolean,val strict:Boolean,val counter:Boolean,val checklistComplete:Boolean)
object BatchPolicy {
    const val MAX=50
    fun eligible(item:BatchCandidate,action:BatchAction,target:LocalDate):Boolean {
        if(item.deleted||item.closed||item.paused||item.counter||item.ref.revision<0||item.ref.revision==Long.MAX_VALUE)return false
        return when(action){
            BatchAction.COMPLETE->item.checklistComplete
            BatchAction.MOVE->!item.strict&&item.due!=null&&item.due!=target.toString()
        }
    }
    fun validate(refs:List<BatchRef>){
        require(refs.size in 1..MAX&&refs.map{it.id}.distinct().size==refs.size)
        require(refs.all{it.id.isNotBlank()&&it.id.length<=128&&it.revision in 0 until Long.MAX_VALUE})
    }
    fun matches(refs:List<BatchRef>,items:List<BatchCandidate>,action:BatchAction,target:LocalDate):Boolean {
        validate(refs)
        val byId=items.associateBy{it.ref.id}
        return refs.all{ref->byId[ref.id]?.let{it.ref==ref&&eligible(it,action,target)}==true}
    }
}
