package ru.epbloger.zaranee

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import ru.epbloger.zaranee.backup.*
import ru.epbloger.zaranee.data.*
import ru.epbloger.zaranee.domain.*
import java.io.File
import java.time.LocalDate
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class PersistentDatabaseTest {
    @Test fun persistedDataAndRecoverySurviveDatabaseReopen() = runBlocking {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val name="persistence-"+UUID.randomUUID()+".db"
        val safety=File(context.cacheDir,name+".json")
        fun open()=Room.databaseBuilder(context,ZaraneeDb::class.java,name).build()
        var db=open()
        try{
            val today=LocalDate.now()
            val dao=db.tasks()
            val asset=Asset(title="Автомобиль",counterUnit="км",reading=1000)
            dao.insertAsset(asset)
            assertTrue(dao.addReading(asset.id,0,1250))
            val task=Task(title="Фильтр",mode=Mode.RELATIVE.name,anchor=today.toString(),due=today.toString(),interval=7,unit=UnitOfTime.DAY.name,assetId=asset.id)
            dao.insert(task)
            assertNotNull(dao.complete(task.id,0,today,12345,17,"Проверка"))
            assertTrue(dao.setDeleted(task.id,1,true))
            val bytes="%PDF-1.4\nPersistence test".toByteArray()
            val (file,chunks)=AttachmentData.make(asset.id,"Чек.pdf",bytes)
            dao.addAttachment(file,chunks)
            val original=dao.snapshot().normalized()
            db.close()
            db=open()
            assertEquals(original,db.tasks().snapshot().normalized())
            assertArrayEquals(bytes,db.tasks().readAttachment(file.id)!!.second)
            db.tasks().replaceAll(BackupSnapshot(),safety)
            db.close()
            db=open()
            assertEquals(BackupSnapshot(),db.tasks().snapshot())
            db.tasks().replaceAll(BackupSnapshot(),safety)
            val recovered=BackupCodec.readSafety(safety)
            assertEquals(original,recovered.normalized())
            db.tasks().replaceAll(recovered,safety)
            db.close()
            db=open()
            assertEquals(original,db.tasks().snapshot().normalized())
            assertArrayEquals(bytes,db.tasks().readAttachment(file.id)!!.second)
        }finally{
            db.close()
            context.deleteDatabase(name)
            safety.delete()
        }
    }
}
