package ru.epbloger.zaranee.domain

object TaskStateBounds{
    fun validate(rule:Rule,due:String?,closed:Boolean,counterStep:Long?,originalDue:String?){
        DataBounds.date(rule.anchor)
        DataBounds.optional(due)
        DataBounds.optional(originalDue)
        require(originalDue==null||due!=null)
        require(counterStep==null||rule.mode!=Mode.ONCE)
        when{
            closed->require(rule.mode==Mode.ONCE&&due==null)
            rule.mode==Mode.UNSCHEDULED->require(due==null)
            else->{
                require(due!=null)
                requireNotNull(Schedule.first(rule)).let(DataBounds::date)
            }
        }
    }
}
