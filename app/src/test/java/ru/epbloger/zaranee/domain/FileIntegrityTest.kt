package ru.epbloger.zaranee.domain

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream

class FileIntegrityTest{
    @Test fun exactBytesAndBoundaries(){
        for(size in listOf(0,1,8191,8192,8193,16384)){
            val bytes=ByteArray(size){(it%251).toByte()}
            assertTrue(FileIntegrity.matches(ByteArrayInputStream(bytes),bytes))
            assertArrayEquals(bytes,FileIntegrity.readBounded(ByteArrayInputStream(bytes),size))
            assertFalse(FileIntegrity.matches(ByteArrayInputStream(bytes+byteArrayOf(1)),bytes))
            assertTrue(runCatching{FileIntegrity.readBounded(ByteArrayInputStream(bytes+byteArrayOf(1)),size)}.isFailure)
            if(size>0){
                assertFalse(FileIntegrity.matches(ByteArrayInputStream(bytes.copyOf(size-1)),bytes))
                val changed=bytes.copyOf();changed[size-1]=(changed[size-1].toInt() xor 1).toByte()
                assertFalse(FileIntegrity.matches(ByteArrayInputStream(changed),bytes))
            }
        }
    }
    @Test fun zeroLengthBulkReadDoesNotHang(){
        val bytes=byteArrayOf(1,2,3,4)
        fun stream()=object:InputStream(){
            var position=0
            override fun read():Int=if(position<bytes.size)bytes[position++].toInt() and 255 else -1
            override fun read(b:ByteArray,off:Int,len:Int):Int=if(position<bytes.size)0 else -1
        }
        assertTrue(FileIntegrity.matches(stream(),bytes))
        assertArrayEquals(bytes,FileIntegrity.readBounded(stream(),bytes.size))
        assertTrue(runCatching{FileIntegrity.readBounded(stream(),3)}.isFailure)
    }
}
