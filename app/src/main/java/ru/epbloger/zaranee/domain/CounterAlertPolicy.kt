package ru.epbloger.zaranee.domain

object CounterAlertPolicy {
    fun key(occurrence:Long,base:Long,step:Long):String{
        require(occurrence>=0&&base>=0&&step>0)
        return "$occurrence:$base:$step"
    }
    fun shouldDeliver(key:String,sent:String?,calendarNoticeReady:Boolean,allowed:Boolean):Boolean =
        allowed&&!calendarNoticeReady&&key!=sent
}
