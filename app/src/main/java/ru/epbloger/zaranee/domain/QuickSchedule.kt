package ru.epbloger.zaranee.domain

/** Common shortcuts. Selecting an already matching shortcut never changes a saved rule. */
enum class QuickSchedule(val mode: Mode, val interval: Int, val unit: UnitOfTime) {
    ONCE(Mode.ONCE, 1, UnitOfTime.DAY),
    DAILY(Mode.RELATIVE, 1, UnitOfTime.DAY),
    WEEKLY(Mode.RELATIVE, 7, UnitOfTime.DAY),
    MONTHLY(Mode.RELATIVE, 1, UnitOfTime.MONTH),
    ANYTIME(Mode.UNSCHEDULED, 1, UnitOfTime.DAY);

    fun matches(rule: Rule): Boolean {
        if (rule.mode != mode) return false
        return when (this) {
            ONCE, ANYTIME -> true
            WEEKLY -> (rule.interval == 7 && rule.unit == UnitOfTime.DAY) ||
                (rule.interval == 1 && rule.unit == UnitOfTime.WEEK)
            else -> rule.interval == interval && rule.unit == unit
        }
    }

    companion object {
        fun matching(rule: Rule?): QuickSchedule? = rule?.let { candidate ->
            entries.firstOrNull { it.matches(candidate) }
        }
    }
}
