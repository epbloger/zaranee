package ru.epbloger.zaranee.domain

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class QuickScheduleTest {
    @Test fun shortcutsMatchOnlyExpectedRules() {
        val day=LocalDate.of(2024,2,29)
        for(mode in Mode.entries) for(unit in UnitOfTime.entries) for(n in 1..3650) {
            val anchor=if(mode==Mode.MONTH_NTH_WEEKDAY)day.minusDays(1) else day
            if(Schedule.isMonthlyWeekday(mode)&&unit!=UnitOfTime.MONTH){
                assertTrue(runCatching{Rule(mode,anchor,n,unit)}.isFailure)
                continue
            }
            val r=Rule(mode,anchor,n,unit,if(mode==Mode.WEEKDAYS)setOf(1) else emptySet())
            val expected=when {
                mode==Mode.ONCE -> QuickSchedule.ONCE
                mode==Mode.UNSCHEDULED -> QuickSchedule.ANYTIME
                mode!=Mode.RELATIVE -> null
                n==1&&unit==UnitOfTime.DAY -> QuickSchedule.DAILY
                n==7&&unit==UnitOfTime.DAY||n==1&&unit==UnitOfTime.WEEK -> QuickSchedule.WEEKLY
                n==1&&unit==UnitOfTime.MONTH -> QuickSchedule.MONTHLY
                else -> null
            }
            assertEquals(expected,QuickSchedule.matching(r))
            assertTrue(QuickSchedule.entries.count{it.matches(r)}<=1)
        }
        assertNull(QuickSchedule.matching(null))
        for(p in QuickSchedule.entries)assertTrue(p.matches(Rule(p.mode,LocalDate.of(9999,12,31),p.interval,p.unit)))
    }
}
