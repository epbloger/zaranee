package ru.epbloger.zaranee.domain

import org.junit.Test
import org.junit.Assert.*
import java.time.LocalDate

class TaskWidgetTextTest {
    @Test fun privacyAndBoundaryStates(){
        val today=LocalDate.of(2026,11,28)
        for(locked in listOf(false,true))for(deleted in listOf(false,true))for(closed in listOf(false,true))for(paused in listOf(false,true))for(date in listOf(null,LocalDate.of(1900,1,1),today.minusDays(1),today,today.plusDays(1),today.plusDays(30),LocalDate.of(9999,12,31)))for(remaining in listOf(null,-1L,0L,1L,Long.MAX_VALUE)){
            val item=TaskWidgetText.Item("PRIVATE_TITLE",date,deleted,closed,paused,remaining,"км")
            val display=TaskWidgetText.render(locked,item,today)
            assertTrue(display.title.isNotBlank()&&display.detail.isNotBlank())
            assertEquals(!locked,display.choose)
            if(locked||deleted){assertFalse(display.title.contains("PRIVATE_TITLE"));assertFalse(display.detail.contains("км"))}
            else{
                assertEquals(item.title,display.title)
                assertTrue(if(closed)display.detail=="Выполнено" else if(paused)display.detail=="На паузе" else if(remaining==0L)display.detail.contains("Пора обслужить") else true)
            }
        }
        assertFalse(TaskWidgetText.render(true,null,today).choose)
        assertTrue(TaskWidgetText.render(false,null,today).choose)
    }
}
