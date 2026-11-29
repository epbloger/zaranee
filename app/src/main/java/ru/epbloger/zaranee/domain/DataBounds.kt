package ru.epbloger.zaranee.domain

import java.time.LocalDate

/** Persisted ISO dates must sort chronologically in SQLite and be safe for the UI. */
object DataBounds {
    val earliest:LocalDate=LocalDate.of(1900,1,1)
    val latest:LocalDate=LocalDate.of(9999,12,31)
    fun date(value:LocalDate):LocalDate{
        require(value in earliest..latest){"Дата вне допустимого диапазона"}
        return value
    }
    fun parse(value:String):LocalDate= date(LocalDate.parse(value)).also{require(it.toString()==value)}
    fun optional(value:String?){value?.let(::parse)}
    fun revision(value:Long):Long{require(value>=0);return Math.addExact(value,1)}
    fun counter(base:Long,step:Long):Long{require(base>=0&&step>0);return Math.addExact(base,step)}
}
