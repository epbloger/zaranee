package ru.epbloger.zaranee.domain

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.zip.DeflaterOutputStream
import java.util.zip.Inflater

/** ZRB2: magic, big-endian expanded length, SHA-256 of JSON, one zlib stream. */
object BackupPayload {
    private val magic=byteArrayOf(0x5a,0x52,0x42,0x32)
    private const val HEADER=40
    const val MAX_BYTES=32*1024*1024
    const val MAX_EXPANDED=128*1024*1024
    fun matches(bytes:ByteArray)=bytes.size>=4&&magic.indices.all{bytes[it]==magic[it]}

    fun encode(write:(OutputStream)->Unit):ByteArray {
        val buffer=ByteArrayOutputStream()
        buffer.write(ByteArray(HEADER))
        val bounded=object:OutputStream(){
            override fun write(b:Int){require(buffer.size()<MAX_BYTES);buffer.write(b)}
            override fun write(b:ByteArray,off:Int,len:Int){require(len<=MAX_BYTES-buffer.size());buffer.write(b,off,len)}
        }
        val hash=MessageDigest.getInstance("SHA-256")
        var size=0
        DeflaterOutputStream(bounded).use{zip->
            val plain=object:OutputStream(){
                override fun write(b:Int){require(size<MAX_EXPANDED);zip.write(b);hash.update(b.toByte());size++}
                override fun write(b:ByteArray,off:Int,len:Int){require(len<=MAX_EXPANDED-size);zip.write(b,off,len);hash.update(b,off,len);size+=len}
                override fun flush(){zip.flush()}
            }
            write(plain)
        }
        require(size>0)
        return buffer.toByteArray().also{ByteBuffer.wrap(it).put(magic).putInt(size).put(hash.digest())}
    }

    fun <T> decode(bytes:ByteArray,read:(InputStream)->T):T {
        require(matches(bytes)&&bytes.size in (HEADER+1)..MAX_BYTES)
        val size=ByteBuffer.wrap(bytes,4,4).int
        require(size in 1..MAX_EXPANDED)
        val expected=bytes.copyOfRange(8,HEADER)
        val inflater=Inflater()
        try {
            inflater.setInput(bytes,HEADER,bytes.size-HEADER)
            val hash=MessageDigest.getInstance("SHA-256")
            var count=0
            var finished=false
            val plain=object:InputStream(){
                private val single=ByteArray(1)
                override fun read():Int=if(read(single,0,1)<0)-1 else single[0].toInt() and 255
                override fun read(b:ByteArray,off:Int,len:Int):Int{
                    require(off>=0&&len>=0&&off<=b.size-len)
                    if(len==0)return 0
                    if(finished)return -1
                    val n=inflater.inflate(b,off,len)
                    if(n>0){require(n<=size-count);hash.update(b,off,n);count+=n;return n}
                    require(inflater.finished()&&inflater.remaining==0&&count==size&&MessageDigest.isEqual(hash.digest(),expected)){"Invalid backup payload"}
                    finished=true
                    return -1
                }
            }
            val result=read(plain)
            require(plain.read()==-1){"Unconsumed backup payload"}
            return result
        } finally {inflater.end()}
    }
}
