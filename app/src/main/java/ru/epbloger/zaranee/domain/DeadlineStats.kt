package ru.epbloger.zaranee.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit

object DeadlineStats {
    data class Sample(val scheduled:LocalDate,val completed:LocalDate)
    data class Result(val onTime:Int,val late:Int,val averageLateDays:Double)
    fun calculate(samples:List<Sample>):Result{
        val delays=samples.map{ChronoUnit.DAYS.between(it.scheduled,it.completed)}.filter{it>0}
        return Result(samples.size-delays.size,delays.size,delays.average().takeIf{it.isFinite()}?:0.0)
    }
}
