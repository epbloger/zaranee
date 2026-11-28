package ru.epbloger.zaranee.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit

object TaskTiming {
    fun days(n:Long):String {
        require(n>=0)
        val end=n%100
        val word=when {
            end in 11..14 -> "дней"
            n%10==1L -> "день"
            n%10 in 2..4 -> "дня"
            else -> "дней"
        }
        return "$n $word"
    }
    fun dueText(due:LocalDate,today:LocalDate,format:(LocalDate)->String):String {
        val delta=ChronoUnit.DAYS.between(today,due)
        return when {
            delta<0 -> "Просрочено на "+days(-delta)
            delta==0L -> "Сегодня"
            delta==1L -> "Завтра"
            delta<=30 -> "Через "+days(delta)+" · "+format(due)
            else -> format(due)
        }
    }
    fun lastText(completed:LocalDate,today:LocalDate,format:(LocalDate)->String):String {
        val delta=ChronoUnit.DAYS.between(completed,today)
        return "Последний раз: "+when {
            delta<0 -> format(completed)
            delta==0L -> "сегодня"
            delta==1L -> "вчера"
            delta<=30 -> days(delta)+" назад"
            else -> format(completed)
        }
    }
    /** ISO dates are canonical, so lexical ordering is chronological. */
    fun <T> latestByTask(rows:Iterable<T>,id:(T)->String,date:(T)->String,skipped:(T)->Boolean):Map<String,String> = buildMap {
        for(row in rows) {
            if(skipped(row))continue
            val key=id(row);val value=date(row)
            if(get(key)?.let{it>=value}!=true)put(key,value)
        }
    }
}
