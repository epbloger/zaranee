package ru.epbloger.zaranee.domain

import java.time.LocalDate

object VacationPolicy {
    fun active(until:LocalDate?,today:LocalDate):Boolean=until!=null&&today<=until
    fun allows(until:LocalDate?,today:LocalDate,strict:Boolean,priority:Int):Boolean=
        !active(until,today)||strict||priority>=2
}
