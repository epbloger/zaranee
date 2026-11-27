package ru.epbloger.zaranee

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import ru.epbloger.zaranee.backup.BackupSession
import ru.epbloger.zaranee.backup.BackupSnapshot

@RunWith(AndroidJUnit4::class)
class BackupSessionTest {
    @Test fun sameEpochRetainsPendingImportAndConfirmation(){
        val session=BackupSession()
        session.resetIfStale(4)
        val pending=BackupSnapshot()
        val bytes=byteArrayOf(1,2,3)
        session.pending=pending;session.protectedInput=bytes
        session.clear=true;session.confirmText="УДАЛИТЬ"
        session.resetIfStale(4)
        assertSame(pending,session.pending)
        assertSame(bytes,session.protectedInput)
        assertTrue(session.clear)
        assertEquals("УДАЛИТЬ",session.confirmText)
    }
    @Test fun newEpochDiscardsStaleInputAndErasesSecrets(){
        val session=BackupSession()
        session.resetIfStale(1)
        val bytes=byteArrayOf(7,8,9)
        val password="test-password".toCharArray()
        session.protectedInput=bytes;session.exportPassword=password
        session.pending=BackupSnapshot();session.clear=true;session.confirmText="УДАЛИТЬ"
        session.resetIfStale(2)
        assertNull(session.pending);assertNull(session.protectedInput);assertNull(session.exportPassword)
        assertFalse(session.clear);assertEquals("",session.confirmText)
        assertArrayEquals(ByteArray(3),bytes)
        assertTrue(password.all{it==' '})
    }
    @Test fun busyOperationIsNotInvalidatedMidWrite(){
        val session=BackupSession()
        session.resetIfStale(1)
        session.pending=BackupSnapshot();session.busy=true
        session.resetIfStale(2)
        assertNotNull(session.pending)
        session.busy=false;session.resetIfStale(2)
        assertNull(session.pending)
    }
}
