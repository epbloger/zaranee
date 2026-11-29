package ru.epbloger.zaranee

import android.util.Log
import android.os.SystemClock
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import ru.epbloger.zaranee.data.ZaraneeDb
import java.time.LocalDate
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class LargeDatasetTest {
    @Test fun tenThousandTasksAndHundredThousandCompletions():Unit=runBlocking {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val name="load-"+UUID.randomUUID()+".db"
        val db=Room.databaseBuilder(context,ZaraneeDb::class.java,name).build()
        try {
            val today=LocalDate.now()
            val due=today.toString()
            val anchor=today.minusDays(10).toString()
            val dates=(0L..10L).map{today.minusDays(10-it).toString()}
            val sql=db.openHelper.writableDatabase
            // Seed a realistic, internally consistent history in a single SQL transaction.
            // Raw SQL is used only for fixture generation; all assertions use production DAO methods.
            val start=SystemClock.elapsedRealtime()
            sql.beginTransaction()
            try {
                sql.compileStatement("""INSERT INTO tasks
                    (id,title,mode,anchor,interval,unit,due,category,minutes,revision,deleted,closed,weekdays,paused,reminderLeadDays,priority,strictDeadline,flexDays,notes,checklist,checkedMask,occurrence)
                    VALUES(?,?,'RELATIVE',?,1,'DAY',?,'Дом',10,10,0,0,'',0,0,1,0,0,'','',0,10)""").use { task ->
                    sql.compileStatement("""INSERT INTO completions
                        (id,taskId,title,completed,scheduled,nextDue,previousClosed,revision,minutes,category,skipped,note,checklist,previousCheckedMask)
                        VALUES(?,?,?,?,?,?,0,?,10,'Дом',0,'','',0)""").use { completion ->
                        for(i in 0 until 10000) {
                            val id="task-"+i
                            val title="Обслуживание "+i
                            task.bindString(1,id);task.bindString(2,title);task.bindString(3,anchor);task.bindString(4,due)
                            task.executeInsert()
                            for(j in 1..10) {
                                completion.bindString(1,"history-"+i+"-"+j)
                                completion.bindString(2,id);completion.bindString(3,title)
                                completion.bindString(4,dates[j-1]);completion.bindString(5,dates[j-1]);completion.bindString(6,dates[j])
                                completion.bindLong(7,j.toLong());completion.executeInsert()
                            }
                        }
                    }
                }
                sql.setTransactionSuccessful()
            } finally { sql.endTransaction() }
            val seeded=SystemClock.elapsedRealtime()
            val dao=db.tasks()
            assertEquals(10000,dao.observe().first().size)
            assertEquals(10000,dao.dueTasks(due).size)
            assertEquals(100000,dao.history().first().size)
            assertEquals(10,dao.exportHistory("task-0").completions.size)
            val queried=SystemClock.elapsedRealtime()
            val completion=requireNotNull(dao.complete("task-0",10,today))
            assertEquals(today.plusDays(1).toString(),dao.get("task-0")!!.due)
            assertEquals(due,dao.get("task-1")!!.due)
            assertEquals(9999,dao.dueTasks(due).size)
            assertEquals(11,dao.exportHistory("task-0").completions.size)
            assertEquals(10,dao.exportHistory("task-1").completions.size)
            assertTrue(dao.undo(completion))
            assertEquals(due,dao.get("task-0")!!.due)
            assertEquals(10000,dao.dueTasks(due).size)
            assertEquals(100000,dao.history().first().size)
            assertEquals(10,dao.exportHistory("task-0").completions.size)
            val mutated=SystemClock.elapsedRealtime()
            val snapshot=dao.snapshot().normalized()
            val encoded=ru.epbloger.zaranee.backup.BackupCodec.encode(snapshot)
            val recovered=ru.epbloger.zaranee.backup.BackupCodec.decode(encoded).normalized()
            assertEquals(snapshot,recovered)
            assertEquals(10000,recovered.tasks.size)
            assertEquals(100000,recovered.completions.size)
            Log.i("ZaraneeLoadTest","seedMs="+(seeded-start)+", queriesMs="+(queried-seeded)+", mutationsAndChecksMs="+(mutated-queried)+", backupRoundTripMs="+(SystemClock.elapsedRealtime()-mutated)+", backupBytes="+encoded.size)
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }
}
