package ru.epbloger.zaranee.domain

import java.time.LocalDate

object FollowUpPolicy {
    fun validate(title:String?,days:Int?){
        require((title==null)==(days==null))
        if(title!=null){require(title.isNotBlank()&&title==title.trim()&&title.length<=200);require(days in 0..365)}
    }
    fun due(completed:LocalDate,days:Int):LocalDate{
        require(days in 0..365)
        return DataBounds.date(completed.plusDays(days.toLong()))
    }
    fun taskId(completionId:String)="follow-"+completionId
}
