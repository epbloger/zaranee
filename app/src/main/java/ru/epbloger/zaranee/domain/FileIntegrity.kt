package ru.epbloger.zaranee.domain

import java.io.InputStream
import java.io.ByteArrayOutputStream

object FileIntegrity {
    /** Compare the persisted file against the exact bytes without allocating a second copy. */
    fun matches(input:InputStream,expected:ByteArray):Boolean{
        val buffer=ByteArray(8192)
        var offset=0
        while(offset<expected.size){
            val n=input.read(buffer,0,minOf(buffer.size,expected.size-offset))
            if(n<0)return false
            if(n==0){
                val one=input.read()
                if(one<0||one!=(expected[offset].toInt() and 255))return false
                offset++
            }else{
                for(i in 0 until n)if(buffer[i]!=expected[offset+i])return false
                offset+=n
            }
        }
        return input.read()==-1
    }
    fun readBounded(input:InputStream,maxBytes:Int):ByteArray{
        require(maxBytes>=0)
        val output=ByteArrayOutputStream(minOf(maxBytes,8192))
        val buffer=ByteArray(8192)
        while(true){
            val n=input.read(buffer)
            if(n<0)break
            if(n==0){
                val one=input.read()
                if(one<0)break
                require(output.size()<maxBytes){"File exceeds size limit"}
                output.write(one)
            }else{
                require(n<=maxBytes-output.size()){"File exceeds size limit"}
                output.write(buffer,0,n)
            }
        }
        return output.toByteArray()
    }
}
