package ru.epbloger.zaranee.domain

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class AlarmTimingTest{
    @Test fun allMinutesAcrossLeapDaysAndZoneTransitions(){
        for(z in listOf("Europe/Berlin","Asia/Yekaterinburg","Pacific/Apia","America/New_York","UTC").map(ZoneId::of))for(d in listOf(LocalDate.of(2024,2,29),LocalDate.of(2026,3,29),LocalDate.of(2026,10,25),LocalDate.of(2026,3,8),LocalDate.of(2026,11,1)))for(m in 0..1439){
            val at=d.atTime(m/60,m%60).atZone(z).toInstant()
            assertEquals(at,AlarmTiming.dailyTarget(d,m,z))
            assertEquals(at,AlarmTiming.nextDaily(at.minusSeconds(1).atZone(z),m))
            assertTrue(AlarmTiming.dailyReady(at.atZone(z),m))
            assertEquals(d.plusDays(1).atTime(m/60,m%60).atZone(z).toInstant(),AlarmTiming.nextDaily(at.atZone(z),m))
            assertEquals(at.plusSeconds(3600),AlarmTiming.personalTarget(d.plusDays(7),m,7,z,at.plusSeconds(3600)))
            assertEquals(at,AlarmTiming.personalTarget(d,m,0,z,at.minusSeconds(3600)))
            assertNull(AlarmTiming.earlierFuture(null,at,at))
            assertEquals(at,AlarmTiming.earlierFuture(at.plusSeconds(1),at,at.minusSeconds(1)))
        }
    }
    @Test fun invalidValuesAreRejected(){
        val date=LocalDate.of(2026,11,28)
        assertTrue(runCatching{AlarmTiming.dailyTarget(date,-1,ZoneOffset.UTC)}.isFailure)
        assertTrue(runCatching{AlarmTiming.dailyTarget(date,1440,ZoneOffset.UTC)}.isFailure)
        assertTrue(runCatching{AlarmTiming.personalTarget(date,540,366,ZoneOffset.UTC,null)}.isFailure)
    }
}
