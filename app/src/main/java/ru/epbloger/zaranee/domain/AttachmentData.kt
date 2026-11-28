package ru.epbloger.zaranee.domain

import ru.epbloger.zaranee.data.Attachment
import ru.epbloger.zaranee.data.AttachmentChunk
import java.io.InputStream
import java.security.MessageDigest
import java.util.Base64
import java.util.UUID

object AttachmentData{
    const val MAX_FILE=8*1024*1024
    const val MAX_TOTAL=20L*1024*1024
    private const val CHUNK=128*1024
    val types=listOf("application/pdf","image/jpeg","image/png","image/webp")
    private fun hex(data:ByteArray)=data.joinToString(""){"%02x".format(it.toInt() and 255)}
    private fun hash(data:ByteArray)=hex(MessageDigest.getInstance("SHA-256").digest(data))
    fun read(input:InputStream):ByteArray=FileIntegrity.readBounded(input,MAX_FILE)
    private fun type(data:ByteArray):String?{
        fun starts(vararg values:Int)=data.size>=values.size&&values.indices.all{(data[it].toInt() and 255)==values[it]}
        return when{
            starts(0x25,0x50,0x44,0x46,0x2D)->"application/pdf"
            starts(0xFF,0xD8,0xFF)->"image/jpeg"
            starts(0x89,0x50,0x4E,0x47,0x0D,0x0A,0x1A,0x0A)->"image/png"
            starts(0x52,0x49,0x46,0x46)&&data.size>=12&&data.copyOfRange(8,12).contentEquals("WEBP".toByteArray())->"image/webp"
            else->null
        }
    }
    fun make(assetId:String,name:String,data:ByteArray):Pair<Attachment,List<AttachmentChunk>>{
        require(data.size in 1..MAX_FILE)
        val mime=requireNotNull(type(data))
        val id=UUID.randomUUID().toString()
        val clean=name.filter{!it.isISOControl()&&it!='/'&&it!='\\'}.trim().take(160).ifBlank{"Документ"}
        val file=Attachment(id,assetId,clean,mime,data.size,hash(data))
        val parts=(0 until data.size step CHUNK).mapIndexed{index,offset->AttachmentChunk(id,index,Base64.getEncoder().encodeToString(data.copyOfRange(offset,minOf(offset+CHUNK,data.size))))}
        return file to parts
    }
    private fun verify(file:Attachment,parts:List<AttachmentChunk>,consume:(ByteArray,Int)->Unit){
        require(file.size in 1..MAX_FILE&&file.mime in types)
        require(file.name.isNotBlank()&&file.name.length<=160&&file.name.none{it.isISOControl()||it=='/'||it=='\\'})
        require(parts.size==(file.size+CHUNK-1)/CHUNK)
        val digest=MessageDigest.getInstance("SHA-256")
        val decoder=Base64.getDecoder()
        parts.sortedBy{it.part}.forEachIndexed{i,part->
            require(part.attachmentId==file.id&&part.part==i&&part.encoded.length<=((CHUNK+2)/3)*4)
            val bytes=decoder.decode(part.encoded)
            require(bytes.size==minOf(CHUNK,file.size-i*CHUNK))
            if(i==0)require(type(bytes)==file.mime)
            digest.update(bytes)
            consume(bytes,i*CHUNK)
        }
        require(hex(digest.digest())==file.sha256)
    }
    /** Integrity checks do not allocate a full decoded attachment. */
    fun validate(file:Attachment,parts:List<AttachmentChunk>)=verify(file,parts){_,_->}
    fun decode(file:Attachment,parts:List<AttachmentChunk>):ByteArray{
        require(file.size in 1..MAX_FILE)
        val output=ByteArray(file.size)
        verify(file,parts){bytes,offset->bytes.copyInto(output,offset)}
        return output
    }
    fun extension(mime:String)=when(mime){"application/pdf"->"pdf";"image/jpeg"->"jpg";"image/png"->"png";"image/webp"->"webp";else->error("Unsupported type")}
}
