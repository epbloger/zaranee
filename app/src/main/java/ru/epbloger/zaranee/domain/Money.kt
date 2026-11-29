package ru.epbloger.zaranee.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

object Money {
    const val MAX_MINOR=999999999999L
    fun parse(text:String):Long?{
        val clean=text.trim().replace(',','.')
        if(!Regex("[0-9]{1,10}(\\.[0-9]{1,2})?").matches(clean))return null
        return runCatching{BigDecimal(clean).movePointRight(2).longValueExact().takeIf{it in 0..MAX_MINOR}}.getOrNull()
    }
    fun rubles(minor:Long):String=NumberFormat.getNumberInstance(Locale.forLanguageTag("ru-RU")).apply{minimumFractionDigits=if(minor%100==0L)0 else 2;maximumFractionDigits=2}.format(BigDecimal.valueOf(minor,2))+" ₽"
}
