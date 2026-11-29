package ru.epbloger.zaranee

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import ru.epbloger.zaranee.data.*
import ru.epbloger.zaranee.backup.BackupCodec
import java.time.LocalDate
import java.io.File

@RunWith(AndroidJUnit4::class)
class IntradayDataTest {
    @Test fun independentSlotsUndoSkipRolloverAndBackup()=runBlocking {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val db=Room.inMemoryDatabaseBuilder(context,ZaraneeDb::class.java).build()
        val safety=File(context.cacheDir,"intraday-"+java.util.UUID.randomUUID()+".json")
        try {
            val dao=db.tasks()
            val today=LocalDate.now()
            val yesterday=today.minusDays(1)
            val t=Task(id="intraday",title="Три проверки",mode="FIXED",anchor=yesterday.toString(),interval=1,unit="DAY",due=yesterday.toString(),intradayTimes="480,840,1200",reminderMinute=480)
            dao.insert(t)
            dao.rolloverIntraday(today)
            val rolled=dao.snapshot()
            assertEquals(3,rolled.completions.size)
            assertTrue(rolled.completions.all{it.skipped&&it.scheduled==yesterday.toString()})
            assertEquals(today.toString(),dao.get(t.id)?.due)
            assertEquals(3L,dao.get(t.id)?.revision)
            assertFalse(dao.undo(rolled.completions.maxByOrNull{it.revision}!!.id))
            val first=requireNotNull(dao.markIntraday(t.id,3,today,840))
            assertNull(dao.markIntraday(t.id,3,today,480))
            assertNull(dao.markIntraday(t.id,4,today,840))
            assertNull(dao.complete(t.id,4,today))
            assertNull(dao.moveWithUndo(t.id,4,today.plusDays(1)))
            val second=requireNotNull(dao.markIntraday(t.id,4,today,480))
            assertTrue(dao.undo(second))
            val reopened=requireNotNull(dao.get(t.id))
            assertEquals(1,dao.intradayMarksForTask(t.id,today.toString()).size)
            assertNotNull(dao.markIntraday(t.id,reopened.revision,today,480))
            val beforeSkip=requireNotNull(dao.get(t.id))
            assertNotNull(dao.markIntraday(t.id,beforeSkip.revision,today,1200,skipped=true))
            val finished=requireNotNull(dao.get(t.id))
            assertEquals(today.plusDays(1).toString(),finished.due)
            assertEquals(3,dao.intradayMarksForTask(t.id,today.toString()).size)
            assertTrue(dao.dueTasks(today.toString()).none{it.id==t.id})
            assertTrue(dao.dueTasks(today.plusDays(1).toString()).any{it.id==t.id})
            assertTrue(dao.snapshot().completions.any{it.id==first})
            val saved=dao.snapshot().normalized()
            assertEquals(saved,BackupCodec.decode(BackupCodec.encode(saved)).normalized())
            dao.replaceAll(ru.epbloger.zaranee.backup.BackupSnapshot(),safety)
            assertTrue(dao.snapshot().tasks.isEmpty())
            dao.replaceAll(saved,safety)
            assertEquals(saved,dao.snapshot().normalized())
            val copy=requireNotNull(dao.duplicateTask(t.id,finished.revision,today))
            assertEquals(t.intradayTimes,dao.get(copy)?.intradayTimes)
            assertTrue(dao.intradayMarksForTask(copy,today.toString()).isEmpty())
            assertTrue(dao.savePersonalTemplate(t.id,finished.revision))
            assertEquals(t.intradayTimes,dao.snapshot().personalTemplates.single().toDraft(today).intradayTimes)
        }finally{db.close();safety.delete()}
    }
}
