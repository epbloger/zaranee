package ru.epbloger.zaranee.domain

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class TaskProgressTest {
    @Test fun intervalIsNotConfusedWithCompletion(){
        val start=LocalDate.of(2024,2,28)
        val due=LocalDate.of(2024,3,1)
        assertEquals(0.5f,TaskProgress.date(start,due,start.plusDays(1))!!.fraction,0f)
        assertEquals(1f,TaskProgress.date(start,due,due.plusDays(30))!!.fraction,0f)
        assertNull(TaskProgress.date(null,due,start))
        assertNull(TaskProgress.date(start,start,start))
        assertNull(TaskProgress.date(start,due,start.minusDays(1)))
    }
    @Test fun extremeCountersRemainBounded(){
        val values=listOf(null,Long.MIN_VALUE,-1L,0L,1L,100L,Long.MAX_VALUE-1,Long.MAX_VALUE)
        for(base in values)for(step in values)for(reading in values){
            val valid=base!=null&&step!=null&&reading!=null&&base>=0&&step>0&&reading>=base&&step<=Long.MAX_VALUE-base
            val result=TaskProgress.counter(base,step,reading)
            assertEquals(valid,result!=null)
            if(result!=null){
                assertTrue(result.fraction in 0f..1f)
                assertEquals((base!!+step!!-reading!!).coerceAtLeast(0),TaskProgress.counterRemaining(base,step,reading))
            }
        }
        val date=TaskProgress.Indicator(TaskProgress.Basis.DATE,0.8f)
        val counter=TaskProgress.Indicator(TaskProgress.Basis.COUNTER,0.9f)
        assertEquals(counter,TaskProgress.nearest(date,counter))
    }
    @Test fun pinChangesOrderOnly(){
        val rows=(0 until 10000).map{i->SearchTask(i.toString(),"Ёлка "+i,if(i%2==0)"Дом" else "Авто","",if(i%3==0)"2024-02-29" else "2024-03-01",i%3,i%11==0,i%13==0,i%17==0)}
        val ordinary=TaskSearchIndex(rows,"2024-02-29")
        val pins=(0 until 10000 step 7).map{it.toString()}.toSet()
        val pinned=TaskSearchIndex(rows,"2024-02-29",pins)
        assertEquals(ordinary.dueCount,pinned.dueCount)
        for(filter in listOf("Все","Сегодня","Готово","Пауза"))for(category in listOf(null,"Дом","Авто","Нет"))for(q in listOf("","елка","123")){
            val before=ordinary.find(q,filter,category)
            assertEquals(before.filter{it in pins}+before.filterNot{it in pins},pinned.find(q,filter,category))
        }
    }
}
