package ru.epbloger.zaranee.domain

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Stage and verify on the same filesystem before replacing the previous recovery copy. */
object RecoveryFile {
    fun replace(file:File,bytes:ByteArray){
        val parent=requireNotNull(file.absoluteFile.parentFile)
        require(parent.isDirectory)
        val staged=File.createTempFile("recovery-",".tmp",parent)
        try{
            FileOutputStream(staged).use{out->out.write(bytes);out.fd.sync()}
            require(staged.inputStream().use{FileIntegrity.matches(it,bytes)}){"Recovery copy verification failed"}
            Files.move(staged.toPath(),file.absoluteFile.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING)
        }finally{staged.delete()}
    }
}
