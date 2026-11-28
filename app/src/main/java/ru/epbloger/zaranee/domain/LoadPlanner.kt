package ru.epbloger.zaranee.domain

import java.time.LocalDate

data class PlanningItem(val id:String,val revision:Long,val date:LocalDate,val original:LocalDate= date,val minutes:Int,val priority:Int=1,val flexibleDays:Int=0,val locked:Boolean=false)
data class PlannedMove(val id:String,val revision:Long,val from:LocalDate,val to:LocalDate)
data class PlanningResult(val moves:List<PlannedMove>,val before:Map<LocalDate,Int>,val after:Map<LocalDate,Int>)
object LoadPlanner{
    fun plan(today:LocalDate,capacity:Int,items:List<PlanningItem>):PlanningResult{
        DataBounds.date(today)
        require(capacity in 5..1440)
        require(items.map{it.id}.distinct().size==items.size)
        require(items.all{it.minutes in 1..1440&&it.priority in 0..2&&it.flexibleDays in 0..30})
        val dates=(0L..6L).map{today.plusDays(it)}.filter{it<=DataBounds.latest}
        val load=dates.associateWith{0}.toMutableMap()
        for(item in items){load[item.date]?.let{load[item.date]=Math.addExact(it,item.minutes)}}
        val before=load.toMap()
        val moves=mutableListOf<PlannedMove>()
        val movable=items.filter{!it.locked&&it.flexibleDays>0&&it.date in dates&&it.revision in 0 until Long.MAX_VALUE}
            .sortedWith(compareBy<PlanningItem>{it.priority}.thenByDescending{before[it.date]?:0}.thenByDescending{it.minutes}.thenBy{it.id})
        for(item in movable){
            val source=load.getValue(item.date)
            if(source<=capacity)continue
            val candidates=dates.filter{it!=item.date&&it>=item.original.minusDays(item.flexibleDays.toLong())&&it<=item.original.plusDays(item.flexibleDays.toLong())&&load.getValue(it)<=capacity-item.minutes}
            val target=candidates.minWithOrNull(compareBy<LocalDate>{load.getValue(it)}.thenBy{kotlin.math.abs(java.time.temporal.ChronoUnit.DAYS.between(item.date,it))}.thenBy{it})?:continue
            if(load.getValue(target)+item.minutes>=source)continue
            load[item.date]=source-item.minutes
            load[target]=load.getValue(target)+item.minutes
            moves+=PlannedMove(item.id,item.revision,item.date,target)
        }
        return PlanningResult(moves,before,load)
    }
}
