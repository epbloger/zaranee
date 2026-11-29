package ru.epbloger.zaranee

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.room.Room
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import ru.epbloger.zaranee.backup.*
import ru.epbloger.zaranee.data.*
import ru.epbloger.zaranee.domain.*
import java.io.File
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class DataSafetyTest{
    private lateinit var db:ZaraneeDb
    private lateinit var dao:TaskDao
    private lateinit var safety:File
    private val today=LocalDate.parse("2020-11-28")
    @Before fun setup(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        db=Room.inMemoryDatabaseBuilder(context,ZaraneeDb::class.java).build()
        dao=db.tasks()
        safety=File(context.cacheDir,"test-"+java.util.UUID.randomUUID()+".json")
    }
    @After fun cleanup(){db.close();safety.delete()}
    private fun task(title:String="Фильтр")=Task(title=title,mode=Mode.RELATIVE.name,anchor=today.toString(),interval=7,unit=UnitOfTime.DAY.name,due=today.toString())
    @Test fun completionIsAtomicAndDuplicateRejected()=runBlocking{
        val t=task()
        dao.insert(t)
        val id=requireNotNull(dao.complete(t.id,t.revision,today))
        assertNull(dao.complete(t.id,t.revision,today))
        assertEquals(today.plusDays(7).toString(),dao.get(t.id)!!.due)
        assertEquals(1,dao.snapshot().completions.size)
        assertTrue(dao.undo(id))
        assertEquals(t.due,dao.get(t.id)!!.due)
        assertTrue(dao.snapshot().completions.isEmpty())
    }
    @Test fun deleteOnlySelectedTaskAndKeepHistory()=runBlocking{
        val a=task();val b=task("Другой")
        dao.insert(a);dao.insert(b);dao.complete(a.id,0,today)
        assertTrue(dao.setDeleted(a.id,1,true))
        assertTrue(dao.get(a.id)!!.deleted)
        assertFalse(dao.get(b.id)!!.deleted)
        assertEquals(1,dao.snapshot().completions.size)
        assertTrue(dao.setDeleted(a.id,2,false))
        assertFalse(dao.get(a.id)!!.deleted)
    }
    @Test fun counterCompletionAndUndoPreserveBaseline()=runBlocking{
        val a=Asset(title="Машина",counterUnit="км",reading=1000)
        dao.insertAsset(a)
        val t=task().copy(assetId=a.id,counterStep=500,counterBase=1000,due=null,mode=Mode.UNSCHEDULED.name)
        dao.insert(t)
        assertTrue(dao.addReading(a.id,0,1500))
        assertEquals(listOf(t.id),dao.dueTasks(today.toString()).map{it.id})
        val id=requireNotNull(dao.complete(t.id,0,LocalDate.now()))
        assertEquals(1500L,dao.get(t.id)!!.counterBase!!)
        assertTrue(dao.dueTasks(today.toString()).isEmpty())
        assertTrue(dao.undo(id))
        assertEquals(1000L,dao.get(t.id)!!.counterBase!!)
        assertEquals(2,dao.snapshot().readings.size)
    }
    @Test fun fullRestoreAfterClearIncludingTrashAssetsAndHistory()=runBlocking{
        val a=Asset(title="Машина",counterUnit="км",reading=1000);dao.insertAsset(a)
        val t=task().copy(assetId=a.id,counterStep=100,counterBase=1000);dao.insert(t);dao.complete(t.id,0,LocalDate.now());dao.setDeleted(t.id,1,true)
        dao.addReading(a.id,0,1200)
        val original=dao.snapshot()
        val bytes=BackupCodec.encode(original)
        dao.replaceAll(BackupSnapshot(),safety)
        assertTrue(dao.snapshot().tasks.isEmpty())
        assertEquals(original.normalized(),BackupCodec.readSafety(safety).normalized())
        dao.replaceAll(BackupCodec.decode(bytes),safety)
        assertEquals(original.normalized(),dao.snapshot().normalized())
    }
    @Test fun invalidRestoreCannotModifyDatabase()=runBlocking{
        val t=task();dao.insert(t)
        val original=dao.snapshot()
        val invalid=original.copy(tasks=listOf(t,t))
        assertTrue(runCatching{dao.replaceAll(invalid,safety)}.isFailure)
        assertEquals(original,dao.snapshot())
        assertFalse(safety.exists())
        val bytes=BackupCodec.encode(original).copyOf()
        bytes[bytes.lastIndex]=(bytes.last().toInt() xor 1).toByte()
        assertTrue(runCatching{BackupCodec.decode(bytes)}.isFailure)
        assertEquals(original,dao.snapshot())
    }
    @Test fun missingAssetIsRejectedWithoutPartialWrite()=runBlocking{
        assertTrue(runCatching{dao.insert(task().copy(assetId="missing"))}.isFailure)
        assertTrue(dao.snapshot().tasks.isEmpty())
    }

    @Test fun pauseAndSkipAreDistinctFromCompletion()=runBlocking{
        val t=task();dao.insert(t)
        assertTrue(dao.setPaused(t.id,0,true));assertTrue(dao.dueTasks(today.toString()).isEmpty())
        assertNull(dao.complete(t.id,1,today))
        assertTrue(dao.setPaused(t.id,1,false))
        val id=requireNotNull(dao.skip(t.id,2,today))
        val row=dao.snapshot().completions.single()
        assertTrue(row.skipped);assertEquals(today.plusDays(7).toString(),dao.get(t.id)!!.due)
        assertTrue(dao.undo(id));assertEquals(t.due,dao.get(t.id)!!.due)
    }

    @Test fun completionDetailsRoundTripAndUndo()=runBlocking{
        val t=task();dao.insert(t)
        val id=requireNotNull(dao.complete(t.id,0,today,12345,17,"Новый фильтр"))
        val row=dao.snapshot().completions.single()
        assertEquals(12345L,row.costMinor!!);assertEquals(17,row.actualMinutes!!);assertEquals("Новый фильтр",row.note)
        assertEquals(dao.snapshot().normalized(),BackupCodec.decode(BackupCodec.encode(dao.snapshot())).normalized())
        assertTrue(dao.undo(id));assertTrue(dao.snapshot().completions.isEmpty())
    }

    @Test fun documentSurvivesBackupAndOnlySelectedFileIsDeleted()=runBlocking{
        val a=Asset(title="Техника");dao.insertAsset(a)
        val bytes="%PDF-1.4\nExample".toByteArray()
        val (file,parts)=AttachmentData.make(a.id,"Чек.pdf",bytes)
        dao.addAttachment(file,parts)
        val (other,otherParts)=AttachmentData.make(a.id,"Инструкция.pdf",bytes)
        dao.addAttachment(other,otherParts)
        val backup=BackupCodec.encode(dao.snapshot())
        dao.replaceAll(BackupSnapshot(),safety)
        dao.replaceAll(BackupCodec.decode(backup),safety)
        assertArrayEquals(bytes,dao.readAttachment(file.id)!!.second)
        assertTrue(dao.deleteAttachment(file.id,a.id));assertNull(dao.readAttachment(file.id))
        assertArrayEquals(bytes,dao.readAttachment(other.id)!!.second)
        assertNotNull(dao.getAsset(a.id))
    }

    @Test fun checklistCompletionResetsAndUndoRestores()=runBlocking{
        val t=task().copy(checklist="Первый\nВторой")
        dao.insert(t);assertTrue(dao.toggleStep(t.id,0,0))
        assertTrue(runCatching{dao.complete(t.id,1,today)}.isFailure)
        val id=requireNotNull(dao.complete(t.id,1,today,allowIncomplete=true))
        assertEquals(0L,dao.get(t.id)!!.checkedMask)
        assertTrue(dao.undo(id));assertEquals(1L,dao.get(t.id)!!.checkedMask)
    }
    @Test fun strictDeadlineCannotBeMovedAndFlexiblePlanIsAtomic()=runBlocking{
        val strict=task("Строго").copy(strictDeadline=true)
        val flexible=task("Гибко").copy(flexDays=2)
        dao.insert(strict);dao.insert(flexible)
        assertFalse(dao.move(strict.id,0,today.plusDays(1)))
        assertFalse(dao.applyPlan(listOf(PlannedMove(flexible.id,0,today,today.plusDays(1)),PlannedMove(strict.id,0,today,today.plusDays(1))),today))
        assertEquals(today.toString(),dao.get(flexible.id)!!.due)
        assertTrue(dao.applyPlan(listOf(PlannedMove(flexible.id,0,today,today.plusDays(1))),today))
        assertEquals(today.plusDays(1).toString(),dao.get(flexible.id)!!.due)
        assertEquals(today.toString(),dao.get(flexible.id)!!.originalDue)
        val moved=requireNotNull(dao.get(flexible.id))
        assertEquals(1L,moved.revision)
        assertEquals(1L,moved.occurrence)
        val previous=dao.snapshot().normalized()
        assertFalse(dao.applyPlan(listOf(PlannedMove(flexible.id,1,today.plusDays(1),today.plusDays(1))),today))
        assertEquals(previous,dao.snapshot().normalized())
        assertTrue(dao.applyPlan(listOf(PlannedMove(flexible.id,1,today.plusDays(1),today)),today))
        val restored=requireNotNull(dao.get(flexible.id))
        assertEquals(today.toString(),restored.due)
        assertNull(restored.originalDue)
        assertEquals(2L,restored.revision)
        assertEquals(2L,restored.occurrence)
        assertEquals(strict,dao.get(strict.id))
    }
    @Test fun warrantyReminderIsUniqueAndUpdatedWhenDateChanges()=runBlocking{
        val a=Asset(title="Телефон",warrantyUntil=today.plusDays(30).toString())
        dao.insertAsset(a);assertTrue(dao.warrantyReminder(a.id,0));assertTrue(dao.warrantyReminder(a.id,0))
        assertEquals(1,dao.snapshot().tasks.size)
        assertTrue(dao.editAsset(a.copy(warrantyUntil=today.plusDays(60).toString()),0))
        val t=dao.snapshot().tasks.single()
        assertEquals(today.plusDays(60).toString(),t.due);assertTrue(t.strictDeadline)
    }

    @Test fun invalidDateAndRevisionOverflowNeverWritePartially()=runBlocking{
        val t=task().copy(revision=Long.MAX_VALUE)
        dao.insert(t)
        val before=dao.snapshot()
        assertTrue(runCatching{dao.complete(t.id,Long.MAX_VALUE,today)}.isFailure)
        assertEquals(before,dao.snapshot())
        assertTrue(runCatching{dao.insert(task().copy(anchor="+10000-01-01"))}.isFailure)
        assertEquals(before,dao.snapshot())
    }
    @Test fun staleCompletionAndDuplicateReadingsAreSafe()=runBlocking{
        val a=Asset(title="Счётчик",counterUnit="км",reading=1000)
        dao.insertAsset(a)
        assertTrue(dao.addReading(a.id,0,1000))
        assertEquals(1,dao.snapshot().readings.size)
        val t=task();dao.insert(t)
        assertTrue(dao.move(t.id,0,today.plusDays(1)))
        assertNull(dao.complete(t.id,0,today))
        assertTrue(dao.snapshot().completions.isEmpty())
    }
    @Test fun noDateTaskCannotAcquireDateByMovingAndBadBackupCannotReplace()=runBlocking{
        val t=task().copy(mode=Mode.UNSCHEDULED.name,due=null)
        dao.insert(t);assertFalse(dao.move(t.id,0,today))
        val before=dao.snapshot()
        assertTrue(runCatching{dao.replaceAll(before.copy(tasks=listOf(t.copy(due=today.toString()))),safety)}.isFailure)
        assertEquals(before,dao.snapshot())
    }
    @Test fun counterOverflowDoesNotLoseCompletionOrHistory()=runBlocking{
        val a=Asset(title="Счётчик",counterUnit="км",reading=Long.MAX_VALUE-10)
        dao.insertAsset(a)
        val t=task().copy(assetId=a.id,counterStep=10,counterBase=Long.MAX_VALUE-10,due=null,mode=Mode.UNSCHEDULED.name)
        dao.insert(t);assertTrue(dao.addReading(a.id,0,Long.MAX_VALUE))
        val before=dao.snapshot()
        assertTrue(runCatching{dao.complete(t.id,0,LocalDate.now())}.isFailure)
        assertEquals(before,dao.snapshot())
    }

    @Test fun notificationOccurrenceChangesOnlyWithScheduleOrCompletion()=runBlocking{
        val t=task().copy(reminderMinute=540)
        dao.insert(t)
        assertTrue(dao.edit(t.copy(notes="Дополнение"),0))
        assertEquals(0L,dao.get(t.id)!!.occurrence)
        val id=requireNotNull(dao.complete(t.id,1,today))
        assertEquals(1L,dao.get(t.id)!!.occurrence)
        assertTrue(dao.undo(id))
        assertEquals(2L,dao.get(t.id)!!.occurrence)
    }
    @Test fun historyExportIsFilteredAndDoesNotChangeData()=runBlocking{
        val a=task();val b=task("Другой");dao.insert(a);dao.insert(b)
        dao.complete(a.id,0,today);dao.complete(b.id,0,today)
        val before=dao.snapshot()
        assertEquals(listOf(a.id),dao.exportHistory(a.id).completions.map{it.taskId})
        assertEquals(2,dao.exportHistory(null).completions.size)
        assertEquals(before,dao.snapshot())
    }

    @Test fun repeatedClearCannotEraseRecoveryCopy()=runBlocking{
        val t=task();dao.insert(t)
        val original=dao.snapshot()
        dao.replaceAll(BackupSnapshot(),safety)
        dao.replaceAll(BackupSnapshot(),safety)
        assertEquals(original.normalized(),BackupCodec.readSafety(safety).normalized())
        dao.replaceAll(BackupCodec.readSafety(safety),safety)
        assertEquals(original.normalized(),dao.snapshot().normalized())
        assertEquals(original.normalized(),BackupCodec.readSafety(safety).normalized())
    }
    @Test fun invalidUndoPayloadCannotReplaceHealthyDatabase()=runBlocking{
        val t=task();dao.insert(t)
        dao.complete(t.id,0,today)
        val before=dao.snapshot()
        val c=before.completions.single()
        for(bad in listOf(c.copy(scheduled=null),c.copy(previousClosed=true),c.copy(nextDue=null),c.copy(previousCounterBase=1))){
            assertTrue(runCatching{dao.replaceAll(before.copy(completions=listOf(bad)),safety)}.isFailure)
            assertEquals(before,dao.snapshot())
        }
        assertFalse(safety.exists())
    }
    @Test fun impossibleSchedulesAreRejectedWithoutWrites()=runBlocking{
        val t=task()
        assertTrue(runCatching{dao.insert(t.copy(due=null))}.isFailure)
        val last=DataBounds.latest
        val otherDay=last.dayOfWeek.value%7+1
        assertTrue(runCatching{dao.insert(t.copy(mode=Mode.WEEKDAYS.name,anchor=last.toString(),due=last.toString(),weekdays=otherDay.toString()))}.isFailure)
        assertTrue(dao.snapshot().tasks.isEmpty())
    }

    @Test fun failedSafetyWritePreventsDestructiveReplacement()=runBlocking{
        dao.insert(task())
        val original=dao.snapshot()
        val blocked=File(safety.parentFile,"blocked-"+java.util.UUID.randomUUID())
        try{
            blocked.writeText("not a directory")
            assertTrue(runCatching{dao.replaceAll(BackupSnapshot(),File(blocked,"copy.json"))}.isFailure)
            assertEquals(original,dao.snapshot())
        }finally{blocked.delete()}
    }

    @Test fun moveUndoRestoresOnlyOriginalTaskAndRejectsStaleReceipt():Unit=runBlocking{
        val a=task()
        val b=task("Другое дело")
        dao.insert(a);dao.insert(b)
        val initial=dao.snapshot().normalized()
        assertNull(dao.moveWithUndo(a.id,0,today))
        assertEquals(initial,dao.snapshot().normalized())
        val receipt=requireNotNull(dao.moveWithUndo(a.id,0,today.plusDays(1)))
        assertEquals(today.toString(),dao.get(a.id)!!.originalDue)
        assertEquals(1L,dao.get(a.id)!!.occurrence)
        assertTrue(dao.undoMove(receipt))
        assertEquals(a.copy(revision=2,occurrence=2),dao.get(a.id))
        assertEquals(b,dao.get(b.id))
        assertFalse(dao.undoMove(receipt))
        val next=requireNotNull(dao.moveWithUndo(a.id,2,today.plusDays(2)))
        assertNotNull(dao.complete(a.id,3,today))
        val completed=dao.snapshot().normalized()
        assertFalse(dao.undoMove(next))
        assertEquals(completed,dao.snapshot().normalized())
    }

    @Test fun returningToOriginalDateClearsTemporaryOverride():Unit=runBlocking{
        val a=task();dao.insert(a)
        assertTrue(dao.move(a.id,0,today.plusDays(1)))
        val receipt=requireNotNull(dao.moveWithUndo(a.id,1,today))
        assertNull(dao.get(a.id)!!.originalDue)
        assertTrue(dao.undoMove(receipt))
        assertEquals(today.plusDays(1).toString(),dao.get(a.id)!!.due)
        assertEquals(today.toString(),dao.get(a.id)!!.originalDue)
    }

    @Test fun warrantyDateChangeNormalizesCustomizedReminderWithoutLosingHistory():Unit=runBlocking{
        val a=Asset(title="Автомобиль",counterUnit="км",reading=1000,warrantyUntil=today.plusDays(30).toString())
        dao.insertAsset(a)
        assertTrue(dao.warrantyReminder(a.id,0))
        val warranty=dao.snapshot().tasks.single()
        assertTrue(dao.edit(warranty.copy(mode=Mode.RELATIVE.name,interval=7,counterStep=100,counterBase=1000,notes="Не потерять заметку",checklist="Проверить документы",checkedMask=1),warranty.revision))
        val previous=dao.get(warranty.id)!!
        assertNotNull(dao.complete(previous.id,previous.revision,LocalDate.now()))
        val before=dao.snapshot()
        val nextDate=LocalDate.now().plusDays(60).toString()
        assertTrue(dao.editAsset(a.copy(warrantyUntil=nextDate),0))
        val updated=dao.get(warranty.id)!!
        assertEquals(Mode.ONCE.name,updated.mode)
        assertEquals(nextDate,updated.due)
        assertNull(updated.counterStep)
        assertNull(updated.counterBase)
        assertEquals("Не потерять заметку",updated.notes)
        assertEquals("Проверить документы",updated.checklist)
        assertEquals(before.completions,dao.snapshot().completions)
        val snapshot=dao.snapshot().normalized()
        assertEquals(snapshot,BackupCodec.decode(BackupCodec.encode(snapshot)).normalized())
    }

    @Test fun copyTaskKeepsSourceAndHistorySeparateAndStartsNewCounter():Unit=runBlocking{
        val a=Asset(title="Автомобиль",counterUnit="км",reading=1000)
        dao.insertAsset(a)
        val t=task().copy(assetId=a.id,counterStep=100,counterBase=1000,notes="Заметка",checklist="Проверить",checkedMask=1)
        dao.insert(t)
        assertNotNull(dao.complete(t.id,0,LocalDate.now()))
        assertTrue(dao.toggleStep(t.id,1,0))
        assertTrue(dao.addReading(a.id,0,1050))
        val original=dao.get(t.id)!!
        val history=dao.snapshot().completions
        assertNull(dao.duplicateTask(t.id,0,LocalDate.now()))
        val id=requireNotNull(dao.duplicateTask(t.id,original.revision,LocalDate.now()))
        val copy=dao.get(id)!!
        assertNotEquals(t.id,id)
        assertEquals(original.copy(id=id,title=original.title+" (копия)",revision=0,occurrence=0,checkedMask=0,counterBase=1050),copy)
        assertEquals(original,dao.get(t.id))
        assertEquals(history,dao.snapshot().completions)
        assertEquals(2,dao.snapshot().tasks.size)
    }

    @Test fun legacyJsonAndProtectedCopiesRemainReadable():Unit=runBlocking{
        dao.insert(task())
        val original=dao.snapshot().normalized()
        val json=kotlinx.serialization.json.Json{encodeDefaults=true}
        val payload=json.encodeToString(BackupSnapshot.serializer(),original)
        val digest=java.security.MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.UTF_8)).joinToString(""){"%02x".format(it.toInt() and 255)}
        val legacy=kotlinx.serialization.json.JsonObject(mapOf(
            "version" to kotlinx.serialization.json.JsonPrimitive(1),
            "sha256" to kotlinx.serialization.json.JsonPrimitive(digest),
            "payload" to kotlinx.serialization.json.JsonPrimitive(payload)
        )).toString().toByteArray(Charsets.UTF_8)
        val key="test-password".toCharArray()
        try{
            assertEquals(original,BackupCodec.decode(legacy).normalized())
            assertEquals(original,BackupCodec.decode(BackupEncryption.decrypt(BackupEncryption.encrypt(legacy,key),key)).normalized())
            val modern=BackupCodec.encode(original)
            assertTrue(BackupPayload.matches(modern))
            assertEquals(original,BackupCodec.decode(BackupEncryption.decrypt(BackupEncryption.encrypt(modern,key),key)).normalized())
        }finally{key.fill(' ')}
    }

    @Test fun monthEndRepeatAndBackupPreserveLeapYearDates():Unit=runBlocking{
        val anchor=LocalDate.of(2024,2,5)
        val first=LocalDate.of(2024,2,29)
        val t=task().copy(mode=Mode.MONTH_END.name,anchor=anchor.toString(),due=first.toString(),interval=1,unit=UnitOfTime.MONTH.name)
        dao.insert(t)
        val completion=requireNotNull(dao.complete(t.id,0,first))
        assertEquals("2024-03-31",dao.get(t.id)!!.due)
        val snapshot=dao.snapshot().normalized()
        assertEquals(snapshot,BackupCodec.decode(BackupCodec.encode(snapshot)).normalized())
        assertTrue(dao.undo(completion))
        assertEquals(first.toString(),dao.get(t.id)!!.due)
        assertNotNull(dao.skip(t.id,2,first))
        assertEquals("2024-03-31",dao.get(t.id)!!.due)
    }

    @Test fun batchCompletionRollsBackOnStaleOrInvalidTaskAndUndoIsAtomic():Unit=runBlocking{
        val a=task("Первое");val b=task("Второе");val other=task("Не выбрано")
        dao.insertMany(listOf(a,b,other))
        val original=dao.snapshot().normalized()
        val refs=listOf(BatchRef(a.id,0),BatchRef(b.id,0))
        assertTrue(runCatching{dao.applyBatch(listOf(refs.first(),refs.last().copy(revision=1)),BatchAction.COMPLETE,today)}.isFailure)
        assertEquals(original,dao.snapshot().normalized())
        val result=dao.applyBatch(refs,BatchAction.COMPLETE,today)
        assertEquals(2,dao.snapshot().completions.size)
        assertEquals(other,dao.get(other.id))
        dao.undoBatch(result)
        assertTrue(dao.snapshot().completions.isEmpty())
        assertEquals(a.copy(revision=2,occurrence=2),dao.get(a.id))
        val repeated=dao.applyBatch(listOf(BatchRef(a.id,2),BatchRef(b.id,2)),BatchAction.COMPLETE,today)
        assertTrue(dao.setPaused(b.id,3,true))
        val changed=dao.snapshot().normalized()
        assertTrue(runCatching{dao.undoBatch(repeated)}.isFailure)
        assertEquals(changed,dao.snapshot().normalized())
    }
    @Test fun batchMoveKeepsStrictAndUnselectedTasksIntact():Unit=runBlocking{
        val a=task("Первое");val b=task("Второе");val strict=task("Строгое").copy(strictDeadline=true)
        dao.insertMany(listOf(a,b,strict))
        val before=dao.snapshot().normalized()
        val date=today.plusDays(2)
        assertTrue(runCatching{dao.applyBatch(listOf(BatchRef(a.id,0),BatchRef(strict.id,0)),BatchAction.MOVE,date)}.isFailure)
        assertEquals(before,dao.snapshot().normalized())
        val result=dao.applyBatch(listOf(BatchRef(a.id,0),BatchRef(b.id,0)),BatchAction.MOVE,date)
        assertEquals(date.toString(),dao.get(a.id)!!.due)
        assertEquals(date.toString(),dao.get(b.id)!!.due)
        assertEquals(strict,dao.get(strict.id))
        dao.undoBatch(result)
        assertEquals(a.copy(revision=2,occurrence=2),dao.get(a.id))
        assertEquals(b.copy(revision=2,occurrence=2),dao.get(b.id))
        assertTrue(dao.snapshot().completions.isEmpty())
    }
    @Test fun batchFailureAfterFirstMutationRollsBackAllRows():Unit=runBlocking{
        val a=task("Первое")
        val b=task("Граница").copy(mode=Mode.FIXED.name,anchor="9999-12-31",due="9999-12-31",interval=1,unit=UnitOfTime.DAY.name)
        dao.insertMany(listOf(a,b))
        val before=dao.snapshot().normalized()
        assertTrue(runCatching{dao.applyBatch(listOf(BatchRef(a.id,0),BatchRef(b.id,0)),BatchAction.COMPLETE,today)}.isFailure)
        assertEquals(before,dao.snapshot().normalized())
    }
    @Test fun categoryManagementPreservesTasksHistoryTemplatesAndBackup()=runBlocking{
        val a=task().copy(category="Мастерская")
        val b=task("Другое").copy(category="Другая")
        val c=task("В корзине").copy(category="Мастерская")
        dao.insert(a);dao.insert(b);dao.insert(c)
        assertTrue(dao.setDeleted(c.id,0,true))
        val id=requireNotNull(dao.complete(a.id,0,today,12345,12,"Сохранить"))
        assertTrue(dao.savePersonalTemplate(a.id,1))
        val before=dao.snapshot().normalized()
        assertTrue(dao.reclassifyCategory("Мастерская","Техника"))
        val renamed=dao.snapshot().normalized()
        assertEquals(before.tasks.map{if(it.category=="Мастерская")it.copy(category="Техника",revision=it.revision+1)else it},renamed.tasks)
        assertEquals(before.completions.map{it.copy(category="Техника")},renamed.completions)
        assertEquals("Техника",renamed.personalTemplates.single().validatedSeed().category)
        assertFalse(dao.undo(id))
        assertTrue(dao.reclassifyCategory("Техника","Без категории"))
        val after=dao.snapshot().normalized()
        assertEquals(before.tasks.size,after.tasks.size)
        assertEquals(before.completions.map{it.copy(category="Без категории")},after.completions)
        assertEquals("Без категории",after.personalTemplates.single().validatedSeed().category)
        assertEquals(b,dao.get(b.id))
        assertFalse(dao.reclassifyCategory("Техника","Другая"))
        assertEquals(after,BackupCodec.decode(BackupCodec.encode(after)).normalized())
        dao.replaceAll(BackupSnapshot(),safety)
        dao.replaceAll(after,safety)
        assertEquals(after,dao.snapshot().normalized())
    }
    @Test fun permanentDeletionIsScopedAndUnlinksFollowUpWithoutRemovingParentHistory()=runBlocking{
        val a=task().copy(followUpTitle="Следующее",followUpDays=1)
        val b=task("Другое")
        val asset=Asset(title="Вещь")
        dao.insertAsset(asset);dao.insert(a);dao.insert(b)
        val id=requireNotNull(dao.complete(a.id,0,today))
        val child=requireNotNull(dao.get(FollowUpPolicy.taskId(id)))
        assertFalse(dao.purgeDeletedTask(child.id,0))
        assertTrue(dao.setDeleted(child.id,0,true))
        assertFalse(dao.purgeDeletedTask(child.id,0))
        assertTrue(dao.purgeDeletedTask(child.id,1))
        assertNull(dao.get(child.id))
        assertNotNull(dao.getCompletion(id))
        assertNull(dao.getCompletion(id)?.createdFollowUpId)
        assertFalse(dao.undo(id))
        assertEquals(b,dao.get(b.id))
        assertEquals(asset,dao.getAsset(asset.id))
        assertTrue(dao.setDeleted(a.id,2,true))
        assertTrue(dao.purgeDeletedTask(a.id,3))
        assertNull(dao.getCompletion(id))
        val saved=dao.snapshot().normalized()
        assertEquals(listOf(b),saved.tasks)
        assertEquals(listOf(asset),saved.assets)
        assertEquals(saved,BackupCodec.decode(BackupCodec.encode(saved)).normalized())
    }

}
