package ru.epbloger.zaranee.domain

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class BackupEncryptionTest{
    @Test fun encryptedCopyRoundTripAndWrongPasswordFails(){
        val plain="test private data".toByteArray()
        val password="long-test-password".toCharArray()
        val a=BackupEncryption.encrypt(plain,password)
        val b=BackupEncryption.encrypt(plain,password)
        assertTrue(BackupEncryption.protected(a));assertFalse(a.contentEquals(b))
        assertArrayEquals(plain,BackupEncryption.decrypt(a,password))
        assertTrue(runCatching{BackupEncryption.decrypt(a,"incorrect-password".toCharArray())}.isFailure)
        a[a.lastIndex]=(a.last().toInt() xor 1).toByte()
        assertTrue(runCatching{BackupEncryption.decrypt(a,password)}.isFailure)
    }
    @Test fun calendarPreviewKeepsCurrentAndLabelsFuture(){
        val d=LocalDate.parse("2026-11-28")
        val rule=Rule(Mode.RELATIVE,d,7)
        val rows=CalendarProjection.dates(rule,d,null,d,d,d.plusDays(15))
        assertEquals(listOf(CalendarOccurrence(d,false),CalendarOccurrence(d.plusDays(7),true),CalendarOccurrence(d.plusDays(14),true)),rows)
        assertEquals(listOf(CalendarOccurrence(d,false)),CalendarProjection.dates(rule,d,null,d.plusDays(1),d,d.plusDays(15)))
    }
}
