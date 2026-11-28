package ru.epbloger.zaranee.domain

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

class RecoveryFileTest {
    @Test fun replacementPreservesPreviousFileOnFailure(){
        val dir=Files.createTempDirectory("recovery").toFile()
        try{
            val file=File(dir,"snapshot")
            val bytes=ByteArray(8193){it.toByte()}
            RecoveryFile.replace(file,bytes)
            assertArrayEquals(bytes,file.readBytes())
            val next=byteArrayOf(7,8,9)
            RecoveryFile.replace(file,next)
            assertArrayEquals(next,file.readBytes())
            val target=File(dir,"nonempty")
            assertTrue(target.mkdir())
            File(target,"keep").writeText("keep")
            assertTrue(runCatching{RecoveryFile.replace(target,bytes)}.isFailure)
            assertEquals("keep",File(target,"keep").readText())
            assertArrayEquals(next,file.readBytes())
            assertFalse(dir.listFiles()!!.any{it.name.endsWith(".tmp")})
        }finally{dir.deleteRecursively()}
    }
}
