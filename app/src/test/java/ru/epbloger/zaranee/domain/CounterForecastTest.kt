package ru.epbloger.zaranee.domain

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.math.BigInteger

class CounterForecastTest {
    private val today=LocalDate.of(2026,11,28)
    @Test fun recentUsageAndOverflowBoundaries(){
        for(days in 0L..100L)for(age in listOf(0L,1L,30L,31L))for(inc in listOf(0L,1L,20L,1000L,Long.MAX_VALUE-1)){
            val last=today.minusDays(age)
            val first=last.minusDays(days)
            val samples=listOf(CounterForecast.Sample(first,0),CounterForecast.Sample(last,inc))
            val r=CounterForecast.rate(samples.reversed(),inc,today)
            assertEquals(days>=7&&days+age<=90&&age<=30&&inc>0,r!=null)
            if(r!=null)for(step in listOf(1L,20L,1000L,Long.MAX_VALUE)){
                val remaining=step-inc
                val expected=if(remaining<=0)null else{
                    val delay=BigInteger.valueOf(remaining).multiply(BigInteger.valueOf(days)).add(BigInteger.valueOf(inc-1)).divide(BigInteger.valueOf(inc))
                    if(delay>BigInteger.valueOf(3650))null else last.plusDays(delay.toLong()).takeIf{it>today}
                }
                assertEquals(expected,CounterForecast.date(r,0,step,today))
            }
        }
    }
    @Test fun missingOrInconsistentReadingsDoNotProduceForecast(){
        fun sample(days:Long,value:Long)=CounterForecast.Sample(today.minusDays(days),value)
        val readings=listOf(sample(10,100),sample(0,150))
        val rate=requireNotNull(CounterForecast.rate(readings,150,today))
        assertEquals(today.plusDays(10),CounterForecast.date(rate,100,100,today))
        assertNull(CounterForecast.date(rate,Long.MAX_VALUE,1,today))
        assertNull(CounterForecast.rate(listOf(sample(10,100),sample(5,90),sample(0,150)),150,today))
        assertNull(CounterForecast.rate(listOf(sample(-1,100)),100,today))
        assertNull(CounterForecast.rate(readings,151,today))
        assertNull(CounterForecast.rate(emptyList(),150,today))
        assertNull(CounterForecast.date(rate,100,50,today))
        assertNull(CounterForecast.date(rate,null,100,today))
    }
}
