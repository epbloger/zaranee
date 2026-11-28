package ru.epbloger.zaranee.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Elapsed interval, not the percentage of work completed. */
object TaskProgress {
    enum class Basis { DATE, COUNTER }
    data class Indicator(val basis:Basis,val fraction:Float)

    fun date(last:LocalDate?,due:LocalDate?,today:LocalDate):Indicator? {
        if(last==null||due==null||due<=last||today<last)return null
        val total=ChronoUnit.DAYS.between(last,due)
        val elapsed=ChronoUnit.DAYS.between(last,today).coerceIn(0,total)
        return Indicator(Basis.DATE,(elapsed.toDouble()/total).toFloat())
    }
    fun counterRemaining(base:Long?,step:Long?,reading:Long?):Long? {
        if(base==null||step==null||reading==null||base<0||step<=0||reading<base||step>Long.MAX_VALUE-base)return null
        return (step-(reading-base)).coerceAtLeast(0)
    }
    fun counter(base:Long?,step:Long?,reading:Long?):Indicator? {
        val remaining=counterRemaining(base,step,reading)?:return null
        val interval=requireNotNull(step)
        return Indicator(Basis.COUNTER,((interval-remaining).toDouble()/interval).toFloat())
    }
    fun nearest(date:Indicator?,counter:Indicator?):Indicator? = when {
        date==null -> counter
        counter==null -> date
        counter.fraction>=date.fraction -> counter
        else -> date
    }
}
