package ru.epbloger.zaranee.domain

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object BackupEncryption{
    private val magic=byteArrayOf(0x5A,0x41,0x52,0x01)
    private const val SALT=16
    private const val NONCE=12
    private const val HEADER=4+SALT+NONCE
    const val OVERHEAD=HEADER+16
    fun protected(bytes:ByteArray)=bytes.size>=magic.size&&bytes.copyOfRange(0,magic.size).contentEquals(magic)
    private fun key(password:CharArray,salt:ByteArray):ByteArray{
        require(password.size in 8..128)
        val spec=PBEKeySpec(password,salt,300000,256)
        return try{SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded}finally{spec.clearPassword()}
    }
    fun encrypt(plain:ByteArray,password:CharArray):ByteArray{
        require(plain.isNotEmpty())
        val random=SecureRandom()
        val salt=ByteArray(SALT).also{random.nextBytes(it)}
        val nonce=ByteArray(NONCE).also{random.nextBytes(it)}
        val header=magic+salt+nonce
        val k=key(password,salt)
        return try{
            val cipher=Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE,SecretKeySpec(k,"AES"),GCMParameterSpec(128,nonce))
            cipher.updateAAD(header)
            header+cipher.doFinal(plain)
        }finally{k.fill(0)}
    }
    fun decrypt(bytes:ByteArray,password:CharArray):ByteArray{
        require(protected(bytes)&&bytes.size>OVERHEAD)
        val salt=bytes.copyOfRange(4,4+SALT)
        val nonce=bytes.copyOfRange(4+SALT,HEADER)
        val k=key(password,salt)
        return try{
            val cipher=Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE,SecretKeySpec(k,"AES"),GCMParameterSpec(128,nonce))
            cipher.updateAAD(bytes,0,HEADER)
            cipher.doFinal(bytes,HEADER,bytes.size-HEADER)
        }finally{k.fill(0)}
    }
}
