package ru.epbloger.zaranee

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import ru.epbloger.zaranee.data.*
import ru.epbloger.zaranee.domain.*
import ru.epbloger.zaranee.backup.BackupCodec
import ru.epbloger.zaranee.backup.BackupSnapshot
import java.time.LocalDate
import java.io.File

@RunWith(AndroidJUnit4::class)
class GoalDataTest {
    @Test fun periodProgressIsAtomicAndDoesNotLeakIntoNextPeriod()=runBlocking {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val db=Room.inMemoryDatabaseBuilder(context,ZaraneeDb::class.java).build()
        val safety=File(context.cacheDir,"goals-"+java.util.UUID.randomUUID()+".json")
        try {
            val dao=db.tasks()
            val today=LocalDate.now()
            val end=GoalPeriod.of(today,today,UnitOfTime.WEEK).end
            val goal=Task(id="goal",title="Тренировки",mode="FIXED",anchor=today.toString(),interval=1,unit="WEEK",due=end.toString(),goalTarget=3,goalLabel="раз")
            dao.insert(goal)
            val first=requireNotNull(dao.addGoalProgress(goal.id,0,today,1))
            assertNull(dao.addGoalProgress(goal.id,0,today,1))
            assertNull(dao.addGoalProgress(goal.id,1,today,3))
            assertNull(dao.complete(goal.id,1,today))
            assertNull(dao.skip(goal.id,1,today))
            assertFalse(dao.move(goal.id,1,today.plusDays(1)))
            val second=requireNotNull(dao.addGoalProgress(goal.id,1,today,2))
            val full=requireNotNull(dao.get(goal.id))
            val marks=dao.goalMarks(goal.id,end.toString())
            assertEquals(3,full.goalProgress(today,marks))
            assertEquals(0,full.goalProgress(end.plusDays(1),marks))
            assertTrue(dao.dueTasks(today.toString()).none{it.id==goal.id})
            assertTrue(dao.dueTasks(end.plusDays(1).toString()).any{it.id==goal.id})
            assertFalse(dao.undo(first))
            assertTrue(dao.undo(second))
            val reopened=requireNotNull(dao.get(goal.id))
            assertEquals(1,reopened.goalProgress(today,dao.goalMarks(goal.id,end.toString())))
            assertNotNull(dao.addGoalProgress(goal.id,reopened.revision,today,2))
            val asset=Asset(id="asset",title="Фильтр",storagePlace="Кухня",consumables="Картридж",partNumber="А-123")
            dao.insertAsset(asset)
            val saved=dao.snapshot().normalized()
            assertEquals(saved,BackupCodec.decode(BackupCodec.encode(saved)).normalized())
            dao.replaceAll(BackupSnapshot(),safety)
            assertTrue(dao.snapshot().tasks.isEmpty())
            dao.replaceAll(saved,safety)
            assertEquals(saved,dao.snapshot().normalized())
            val current=requireNotNull(dao.get(goal.id))
            val copy=requireNotNull(dao.duplicateTask(goal.id,current.revision,today))
            assertEquals(3,dao.get(copy)?.goalTarget)
            assertTrue(dao.goalMarks(copy,end.toString()).isEmpty())
            assertTrue(dao.savePersonalTemplate(goal.id,current.revision))
            assertEquals(3,dao.snapshot().personalTemplates.single().toDraft(today).goalTarget)
            assertEquals("А-123",dao.getAsset(asset.id)?.partNumber)
        }finally{db.close();safety.delete()}
    }

    @Test fun selectedWeekdaysAndDaySpecificMarksNeverCompleteOffDay()=runBlocking {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val db=Room.inMemoryDatabaseBuilder(context,ZaraneeDb::class.java).build()
        try{
            val dao=db.tasks()
            val today=LocalDate.now()
            val task=Task(id="daily",title="Две проверки",mode="FIXED",anchor=today.toString(),interval=1,unit="DAY",due=today.toString(),weekdays=today.dayOfWeek.value.toString(),intradayTimes="480,840")
            dao.insert(task)
            assertNotNull(dao.markIntraday(task.id,0,today,480))
            assertNotNull(dao.markIntraday(task.id,1,today,840))
            assertEquals(today.plusWeeks(1).toString(),dao.get(task.id)?.due)
            assertTrue(dao.dueTasks(today.plusDays(1).toString()).none{it.id==task.id})
            assertTrue(dao.dueTasks(today.plusWeeks(1).toString()).any{it.id==task.id})
            val snapshot=dao.snapshot().normalized()
            assertEquals(snapshot,BackupCodec.decode(BackupCodec.encode(snapshot)).normalized())
        }finally{db.close()}
    }
}
