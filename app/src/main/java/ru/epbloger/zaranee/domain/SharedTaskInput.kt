package ru.epbloger.zaranee.domain

/** External text is only a draft. Bound before storing it in saved state. */
object SharedTaskInput {
    fun bounded(value:CharSequence?):String?=value?.take(2001)?.toString()?.trim()?.takeIf{it.isNotBlank()}
    fun title(value:String):String=value.trim().replace(Regex("\\s+")," ").take(200)
    fun notes(value:String):String=if(value.length>200||value.contains('\n')||value.contains('\r'))value.take(2000) else ""
}
