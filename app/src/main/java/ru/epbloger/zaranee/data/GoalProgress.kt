package ru.epbloger.zaranee.data

import java.time.LocalDate
import java.time.LocalTime

internal fun currentLocalMinute():Int=LocalTime.now().let{it.hour*60+it.minute}

internal fun Task.goalProgress(day:LocalDate,history:List<Completion>):Int{
    val target=goalTarget?:return 0
    if(day.toString()<anchor)return 0
    val period=goalPeriod(day)
    return history.asSequence().filter{it.taskId==id&&it.goalAmount!=null&&!it.skipped&&it.goalLabel==goalLabel&&it.goalPeriodUnit==unit&&it.scheduled==period.end.toString()&&it.completed>=period.start.toString()&&it.completed<=day.toString()}.sumOf{requireNotNull(it.goalAmount).toLong()}.coerceIn(0,target.toLong()).toInt()
}
