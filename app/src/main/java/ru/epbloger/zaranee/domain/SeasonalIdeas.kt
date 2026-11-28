package ru.epbloger.zaranee.domain

/** Optional northern-hemisphere suggestions, never automatic tasks or deadlines. */
object SeasonalIdeas {
    fun ids(month:Int):Set<String> = when(month){
        12,1,2->setOf("7-16","6-12")
        3,4,5->setOf("2-18","3-18","7-15","6-12")
        6,7,8->setOf("3-18","7-15")
        9,10,11->setOf("2-18","7-16","6-12")
        else->emptySet()
    }
}
