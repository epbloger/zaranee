package ru.epbloger.zaranee.domain

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class QuickTaskInputTest {
    @Test fun explicitSuffixCreatesOnlyConfirmedSuggestion(){
        val today=LocalDate.of(2024,2,29)
        val daily=requireNotNull(QuickTaskInput.parse("Полить цветы каждый день",today))
        assertEquals("Полить цветы",daily.title)
        assertEquals(Rule(Mode.RELATIVE,today),daily.rule)
        assertEquals(Rule(Mode.ONCE,today.plusDays(1)),QuickTaskInput.parse("Купить молоко завтра",today)?.rule)
        for(n in 1..3650)for((word,unit) in listOf("дней" to UnitOfTime.DAY,"недель" to UnitOfTime.WEEK,"месяцев" to UnitOfTime.MONTH,"лет" to UnitOfTime.YEAR)){
            val result=requireNotNull(QuickTaskInput.parse("Проверка каждые "+n+" "+word,today))
            assertEquals("Проверка",result.title)
            assertEquals(Rule(Mode.RELATIVE,today,n,unit),result.rule)
        }
    }
    @Test fun invalidOrAmbiguousInputIsNotRewritten(){
        val today=LocalDate.of(2024,2,29)
        for(text in listOf("","каждые 3 дня","Дело каждые 0 дней","Дело каждые 3651 день","Дело каждые -1 день","Дело завтра каждый день","Дело каждую неделю завтра","Дело завтра в 9","Дело каждые 2 часа","Дело каждый день и завтра"))assertNull(text,QuickTaskInput.parse(text,today))
        assertNull(QuickTaskInput.parse("Дело завтра",DataBounds.latest))
        assertEquals(DataBounds.latest,QuickTaskInput.parse("Дело сегодня",DataBounds.latest)?.rule?.anchor)
    }
}
