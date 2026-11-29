package ru.epbloger.zaranee.security

import android.content.Context
import java.security.SecureRandom
import java.security.MessageDigest
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object LockStore{
    const val PREFS="app_lock"
    private fun prefs(c:Context)=c.getSharedPreferences(PREFS,Context.MODE_PRIVATE)
    fun enabled(c:Context)=prefs(c).contains("hash")
    fun biometric(c:Context)=enabled(c)&&prefs(c).getBoolean("biometric",false)
    fun valid(pin:String)=Regex("[0-9]{6}").matches(pin)
    private fun derive(pin:String,salt:ByteArray):ByteArray{
        val spec=PBEKeySpec(pin.toCharArray(),salt,200000,256)
        return try{SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded}finally{spec.clearPassword()}
    }
    fun remaining(c:Context):Long=((prefs(c).getLong("blocked_until",0)-System.currentTimeMillis()+999)/1000).coerceIn(0,60)
    @Synchronized fun verify(c:Context,pin:String):Boolean{
        val p=prefs(c)
        if(!enabled(c)||!valid(pin)||remaining(c)>0)return false
        val expected=Base64.getDecoder().decode(p.getString("hash",""))
        val salt=Base64.getDecoder().decode(p.getString("salt",""))
        val actual=derive(pin,salt)
        val ok=MessageDigest.isEqual(expected,actual)
        actual.fill(0)
        if(ok){p.edit().remove("failures").remove("blocked_until").commit();return true}
        val failures=p.getInt("failures",0)+1
        val editor=p.edit().putInt("failures",failures.coerceAtMost(10))
        if(failures>=5)editor.putLong("blocked_until",System.currentTimeMillis()+if(failures>=8)60000 else 30000)
        editor.commit()
        return false
    }
    @Synchronized fun configure(c:Context,old:String?,pin:String?,biometric:Boolean):Boolean{
        if(enabled(c)&&(old==null||!verify(c,old)))return false
        val p=prefs(c)
        if(pin==null)return p.edit().clear().commit()
        require(valid(pin))
        val salt=ByteArray(16).also{SecureRandom().nextBytes(it)}
        val hash=derive(pin,salt)
        return try{p.edit().putString("hash",Base64.getEncoder().encodeToString(hash)).putString("salt",Base64.getEncoder().encodeToString(salt)).putBoolean("biometric",biometric).remove("failures").remove("blocked_until").commit()}finally{hash.fill(0)}
    }
}
