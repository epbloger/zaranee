package ru.epbloger.zaranee.domain

import org.junit.Assert.*
import org.junit.Test

class NotificationAccessTest {
    @Test fun channelsAreIndependentAndMissingIsNotEnabled(){
        for(app in listOf(false,true))for(daily in NotificationState.entries)for(personal in NotificationState.entries){
            val access=NotificationAccess(app,daily,personal)
            assertEquals(app&&daily==NotificationState.ENABLED,access.dailyAllowed)
            assertEquals(app&&personal==NotificationState.ENABLED,access.personalAllowed)
            assertEquals(app&&(daily==NotificationState.ENABLED||personal==NotificationState.ENABLED),access.canTest)
        }
    }
}
