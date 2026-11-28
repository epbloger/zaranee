package ru.epbloger.zaranee.domain
import org.junit.Assert.*
import org.junit.Test
class TaskSearchIndexTest{
    @Test fun largeDatasetKeepsAllRowsAndStablePriority(){
        val rows=(0 until 10000).map{i->SearchTask(i.toString(),"Фильтр ёлка $i","Дом","Заметка",if(i%2==0)"2026-11-28" else "2026-12-01",i%3,false,false,false)}
        val index=TaskSearchIndex(rows,"2026-11-28")
        assertEquals(5000,index.dueCount)
        assertEquals(10000,index.find("ЕЛКА","Все").toSet().size)
        assertEquals(5000,index.find("","Сегодня").size)
        assertEquals(0,index.find("","Готово").size)
        assertEquals(index.find("","Все"),TaskSearchIndex(rows.reversed(),"2026-11-28").find("","Все"))
    }
    @Test fun pausedAndClosedNeverCountAsDue(){
        val base=SearchTask("a","A","Дом","",null,1,false,false,true)
        val index=TaskSearchIndex(listOf(base,base.copy(id="b",paused=true),base.copy(id="c",closed=true)),"2026-11-28")
        assertEquals(1,index.dueCount)
        assertEquals(listOf("a"),index.find("","Сегодня"))
        assertEquals(listOf("b"),index.find("","Пауза"))
        assertEquals(listOf("c"),index.find("","Готово"))
    }

    @Test fun categoryFilterCombinesWithSearchAndStatusWithoutChangingTotals(){
        val row=SearchTask("a","Ёлка","Дом","",null,1,false,false,true)
        val index=TaskSearchIndex(listOf(row,row.copy(id="b",category="Авто"),row.copy(id="c",category="Все",paused=true),row.copy(id="d",category="Дом",closed=true)),"2026-11-28")
        assertEquals(setOf("Дом","Авто","Все"),index.categories.toSet())
        assertEquals(listOf("a"),index.find("елка","Сегодня","Дом"))
        assertEquals(listOf("d"),index.find("","Готово","Дом"))
        assertEquals(listOf("c"),index.find("","Пауза","Все"))
        assertEquals(emptyList<String>(),index.find("","Сегодня","Все"))
        assertEquals(2,index.dueCount)
    }
    @Test fun upcomingAndOverdueFiltersRespectActiveStateAndSevenDayBoundary(){
        val base=SearchTask("a","Дело","Дом","",null,1,false,false,false)
        val rows=listOf(base.copy(id="late",due="2026-11-27"),base.copy(id="today",due="2026-11-28"),base.copy(id="soon",due="2026-12-05"),base.copy(id="later",due="2026-12-06"),base.copy(id="counter",due="2026-12-01",counterDue=true),base.copy(id="paused",due="2026-12-01",paused=true),base.copy(id="closed",due="2026-11-27",closed=true))
        val index=TaskSearchIndex(rows,"2026-11-28")
        assertEquals(1,index.soonCount)
        assertEquals(1,index.overdueCount)
        assertEquals(listOf("soon"),index.find("","Скоро"))
        assertEquals(listOf("late"),index.find("","Просрочено"))
        assertEquals(setOf("late","today","counter"),index.find("","Сегодня").toSet())
        assertEquals(5,index.find("","Все").size)
    }

    @Test fun upcomingFilterKeepsCanonicalDateAtEndOfStorageRange(){
        val task=SearchTask("a","A","Дом","","9999-12-31",1,false,false,false)
        assertEquals(1,TaskSearchIndex(listOf(task),"9999-12-28").soonCount)
        assertEquals(0,TaskSearchIndex(listOf(task),"9999-12-31").soonCount)
    }

}
