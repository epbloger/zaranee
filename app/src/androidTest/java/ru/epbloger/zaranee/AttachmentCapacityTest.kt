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
import kotlin.random.Random
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class AttachmentCapacityTest {
    @Test fun fullCapacityProtectedCopyAndRestore():Unit=runBlocking{
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val db=Room.inMemoryDatabaseBuilder(context,ZaraneeDb::class.java).build()
        val safety=File(context.cacheDir,"capacity-"+UUID.randomUUID()+".zrb")
        val password="test-password".toCharArray()
        try{
            val dao=db.tasks()
            val asset=Asset(title="Документы")
            dao.insertAsset(asset)
            val random=Random(42)
            val expected=mutableListOf<Attachment>()
            // High-entropy, PDF-signature test payloads; not rendered documents.
            for(size in listOf(8,8,4)){
                val raw=random.nextBytes(size*1024*1024)
                "%PDF-".toByteArray().copyInto(raw)
                val (file,parts)=AttachmentData.make(asset.id,"Файл-"+expected.size+".pdf",raw)
                dao.addAttachment(file,parts)
                expected+=file
            }
            val (extra,parts)=AttachmentData.make(asset.id,"Лишний.pdf","%PDF-1.4".toByteArray())
            assertTrue(runCatching{dao.addAttachment(extra,parts)}.isFailure)
            assertEquals(expected.toSet(),dao.snapshot().attachments.toSet())
            val encrypted=BackupCodec.encode(dao.snapshot()).let{plain->try{BackupEncryption.encrypt(plain,password)}finally{plain.fill(0)}}
            dao.replaceAll(BackupSnapshot(),safety)
            assertEquals(BackupSnapshot(),dao.snapshot())
            val restored=try{BackupEncryption.decrypt(encrypted,password).let{plain->try{BackupCodec.decode(plain)}finally{plain.fill(0)}}}finally{encrypted.fill(0)}
            dao.replaceAll(restored,safety)
            assertEquals(expected.toSet(),dao.snapshot().attachments.toSet())
            for(file in expected){
                val pair=requireNotNull(dao.readAttachment(file.id))
                assertEquals(file,pair.first)
                assertEquals(file.size,pair.second.size)
            }
        }finally{password.fill(' ');db.close();safety.delete()}
    }
}
