package ru.epbloger.zaranee

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import ru.epbloger.zaranee.backup.*
import ru.epbloger.zaranee.data.*
import ru.epbloger.zaranee.domain.*
import java.io.File
import java.time.LocalDate
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class LinkedAndTemplateTest{
    @Test fun completionCreatesExactlyOneFollowUpAndUndoRemovesOnlyPristineTask()=runBlocking{
        val db=Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext,ZaraneeDb::class.java).build()
        try{
            val dao=db.tasks();val today=LocalDate.now()
            val source=Task(title="Заказать фильтр",mode=Mode.ONCE.name,anchor=today.toString(),interval=1,unit="DAY",due=today.toString(),followUpTitle="Установить фильтр",followUpDays=3)
            dao.insert(source)
            val id=requireNotNull(dao.complete(source.id,0,today))
            assertNull(dao.complete(source.id,0,today))
            val follow=requireNotNull(dao.get(FollowUpPolicy.taskId(id)))
            assertEquals(today.plusDays(3).toString(),follow.due)
            assertEquals("Установить фильтр",follow.title)
            assertEquals(follow.id,dao.getCompletion(id)?.createdFollowUpId)
            assertEquals(2,dao.snapshot().tasks.size)
            assertTrue(dao.undo(id));assertNull(dao.get(follow.id))
            val second=requireNotNull(dao.complete(source.id,2,today))
            val generated=requireNotNull(dao.get(FollowUpPolicy.taskId(second)))
            assertTrue(dao.edit(generated.copy(title="Мой новый заголовок"),0))
            val before=dao.snapshot()
            assertFalse(dao.undo(second));assertEquals(before,dao.snapshot())
        }finally{db.close()}
    }
    @Test fun skipDoesNotCreateFollowUpAndTemplatesSurviveBackupWithoutHistory()=runBlocking{
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val db=Room.inMemoryDatabaseBuilder(context,ZaraneeDb::class.java).build()
        val safety=File(context.cacheDir,"template-"+UUID.randomUUID()+".json")
        try{
            val dao=db.tasks();val today=LocalDate.now()
            val source=Task(title="Моё обслуживание",mode=Mode.RELATIVE.name,anchor=today.toString(),interval=7,unit="DAY",due=today.toString(),checklist="Проверить фильтр",followUpTitle="Заказать новый",followUpDays=1)
            dao.insert(source)
            assertNotNull(dao.skip(source.id,0,today))
            assertEquals(1,dao.snapshot().tasks.size)
            assertTrue(dao.savePersonalTemplate(source.id,1))
            assertTrue(dao.savePersonalTemplate(source.id,1))
            val snapshot=dao.snapshot()
            val template=snapshot.personalTemplates.single()
            val draft=template.toDraft(today.plusDays(1))
            assertEquals(source.title,draft.title);assertEquals(source.checklist,draft.checklist)
            assertEquals(source.followUpTitle,draft.followUpTitle);assertEquals(0L,draft.revision)
            assertNotEquals(source.id,draft.id);assertNull(draft.assetId)
            assertTrue(dao.deletePersonalTemplate(template.id))
            assertEquals(snapshot.tasks,dao.snapshot().tasks);assertEquals(snapshot.completions,dao.snapshot().completions)
            val decoded=BackupCodec.decode(BackupCodec.encode(snapshot))
            dao.replaceAll(decoded,safety)
            assertEquals(snapshot.normalized(),dao.snapshot().normalized())
        }finally{db.close();safety.delete()}
    }
    @Test fun calendarTemplatesPreserveOriginalDayAndPhase(){
        val old=Task(title="Срок",mode=Mode.MONTH_DAY.name,anchor="2024-01-31",interval=1,unit="MONTH",due="2024-01-31")
        val draft=PersonalTemplate.fromTask(old).toDraft(LocalDate.of(2026,2,1))
        assertEquals("2024-01-31",draft.anchor)
        assertEquals("2026-02-28",draft.due)
        assertEquals(LocalDate.of(2026,3,31),Schedule.next(draft.rule(),LocalDate.parse(draft.due),LocalDate.of(2026,2,28)))
        val annual=old.copy(mode=Mode.YEARLY.name,anchor="2024-02-29",unit="YEAR",due="2024-02-29")
        val a=PersonalTemplate.fromTask(annual).toDraft(LocalDate.of(2027,1,1))
        assertEquals("2027-02-28",a.due)
        assertEquals(LocalDate.of(2028,2,29),Schedule.next(a.rule(),LocalDate.parse(a.due),LocalDate.of(2027,2,28)))
    }

    @Test fun generatedFollowUpAndPersonalTemplateSurviveClearAndRestore()=runBlocking{
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val db=Room.inMemoryDatabaseBuilder(context,ZaraneeDb::class.java).build()
        val safety=File(context.cacheDir,"linked-restore-"+UUID.randomUUID()+".json")
        try{
            val dao=db.tasks();val today=LocalDate.now()
            val source=Task(title="Заказать",mode=Mode.ONCE.name,anchor=today.toString(),interval=1,unit="DAY",due=today.toString(),followUpTitle="Установить",followUpDays=2)
            dao.insert(source)
            assertTrue(dao.savePersonalTemplate(source.id,0))
            val completion=requireNotNull(dao.complete(source.id,0,today))
            val before=dao.snapshot().normalized()
            val bytes=BackupCodec.encode(before)
            dao.replaceAll(BackupSnapshot(),safety)
            assertEquals(BackupSnapshot(),dao.snapshot())
            dao.replaceAll(BackupCodec.decode(bytes),safety)
            assertEquals(before,dao.snapshot().normalized())
            assertTrue(dao.undo(completion))
            assertNull(dao.get(FollowUpPolicy.taskId(completion)))
            assertEquals(1,dao.snapshot().personalTemplates.size)
            assertEquals(source.due,dao.get(source.id)?.due)
        }finally{db.close();safety.delete()}
    }

}
