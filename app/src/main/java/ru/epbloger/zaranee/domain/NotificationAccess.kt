package ru.epbloger.zaranee.domain

/** A missing channel is not reported as enabled. Android creates channels at startup. */
enum class NotificationState { ENABLED, BLOCKED, NOT_READY }

data class NotificationAccess(val appEnabled:Boolean,val daily:NotificationState,val personal:NotificationState) {
    val dailyAllowed get()=appEnabled&&daily==NotificationState.ENABLED
    val personalAllowed get()=appEnabled&&personal==NotificationState.ENABLED
    val canTest get()=dailyAllowed||personalAllowed
}
