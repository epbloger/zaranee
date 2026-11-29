package ru.epbloger.zaranee.domain

import java.math.BigInteger
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** A display-only estimate from recent observed usage, never a scheduling input. */
object CounterForecast {
    data class Sample(val date:LocalDate,val value:Long)
    data class Rate(val first:LocalDate,val last:LocalDate,val value:Long,val increase:Long,val days:Long)

    fun rate(samples:List<Sample>,current:Long,today:LocalDate):Rate? {
        if(current<0||today !in DataBounds.earliest..DataBounds.latest)return null
        if(samples.any{it.value<0||it.date>today||it.date<DataBounds.earliest})return null
        val recent=samples.filter{it.date>=today.minusDays(90)}.sortedWith(compareBy<Sample>{it.date}.thenBy{it.value})
        val first=recent.firstOrNull()?:return null
        val last=recent.last()
        if(last.value!=current||ChronoUnit.DAYS.between(last.date,today)>30||recent.zipWithNext().any{(a,b)->b.value<a.value})return null
        val days=ChronoUnit.DAYS.between(first.date,last.date)
        if(days<7||last.value<=first.value)return null
        return Rate(first.date,last.date,last.value,last.value-first.value,days)
    }

    fun date(rate:Rate?,base:Long?,step:Long?,today:LocalDate):LocalDate? {
        if(rate==null||base==null||step==null||base<0||step<=0||step>Long.MAX_VALUE-base)return null
        if(rate.value<base||rate.increase<=0||rate.days !in 7..90||rate.last>today||rate.last<DataBounds.earliest)return null
        if(ChronoUnit.DAYS.between(rate.last,today)>30)return null
        val remaining=base+step-rate.value
        if(remaining<=0)return null
        // Integer ceiling, without overflowing for large cumulative counters.
        val divisor=BigInteger.valueOf(rate.increase)
        val days=BigInteger.valueOf(remaining).multiply(BigInteger.valueOf(rate.days)).add(divisor.subtract(BigInteger.ONE)).divide(divisor)
        if(days>BigInteger.valueOf(3650))return null
        val estimate=rate.last.plusDays(days.toLong())
        return estimate.takeIf{it>today&&it<=DataBounds.latest}
    }
}
