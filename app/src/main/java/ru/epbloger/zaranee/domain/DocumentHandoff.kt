package ru.epbloger.zaranee.domain

class DocumentHandoff<T>(initialOwner:String?=null){
    data class Result<T>(val owner:String,val value:T?)
    var active:String?=initialOwner
        private set
    var result:Result<T>?=null
        private set
    fun begin(owner:String):Boolean{
        require(owner.isNotBlank())
        if(active!=null)return false
        result=null
        active=owner
        return true
    }
    fun finish(value:T?){
        val owner=active?:return
        active=null
        result=Result(owner,value)
    }
    fun consume(owner:String):Result<T>?{
        val current=result?.takeIf{it.owner==owner}?:return null
        result=null
        return current
    }
}
