package ru.epbloger.zaranee.domain

import java.nio.ByteBuffer
import java.util.Random
import org.junit.Assert.*
import org.junit.Test

class BackupPayloadTest {
    @Test fun roundTripAndRejectCorruption(){
        val random=Random(42)
        for(size in listOf(1,7,8192,65537,1048576)){
            val input=ByteArray(size).also{random.nextBytes(it)}
            val encoded=BackupPayload.encode{it.write(input)}
            assertTrue(BackupPayload.matches(encoded))
            assertArrayEquals(input,BackupPayload.decode(encoded){it.readBytes()})
            for(index in listOf(0,4,7,8,39,40,encoded.lastIndex).distinct()){
                val bad=encoded.clone().also{it[index]=(it[index].toInt() xor 1).toByte()}
                assertTrue(runCatching{BackupPayload.decode(bad){it.readBytes()}}.isFailure)
            }
            assertTrue(runCatching{BackupPayload.decode(encoded.copyOf(encoded.size-1)){it.readBytes()}}.isFailure)
            assertTrue(runCatching{BackupPayload.decode(encoded+byteArrayOf(1)){it.readBytes()}}.isFailure)
            assertTrue(runCatching{BackupPayload.decode(encoded){0}}.isFailure)
        }
    }

    @Test fun expandedPayloadIsStreamedAndBounded(){
        val row=ByteArray(8192){(it%127).toByte()}
        val large=BackupPayload.encode{out->repeat(9000){out.write(row)}}
        val total=BackupPayload.decode(large){input->
            val buf=ByteArray(16384);var offset=0
            while(true){val n=input.read(buf);if(n<0)break;for(i in 0 until n)check(buf[i]==row[(offset+i)%row.size]);offset+=n}
            offset
        }
        assertEquals(9000*8192,total)
        assertTrue(large.size<BackupPayload.MAX_BYTES)
        val bad=large.clone().also{ByteBuffer.wrap(it,4,4).putInt(BackupPayload.MAX_EXPANDED+1)}
        assertTrue(runCatching{BackupPayload.decode(bad){it.readBytes()}}.isFailure)
        assertTrue(runCatching{BackupPayload.encode{out->repeat(BackupPayload.MAX_EXPANDED/row.size+1){out.write(row)}}}.isFailure)
    }
}
