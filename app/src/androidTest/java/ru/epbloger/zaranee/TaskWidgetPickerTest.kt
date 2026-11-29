package ru.epbloger.zaranee

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import ru.epbloger.zaranee.data.Task
import ru.epbloger.zaranee.widgets.TaskWidgetPicker
import ru.epbloger.zaranee.ui.ZaraneeTheme

@RunWith(AndroidJUnit4::class)
class TaskWidgetPickerTest{
    @get:Rule val compose=createComposeRule()
    @Test fun selectionAndPrivacyAreIndependentOfTaskRecords(){
        val a=Task(id="a",title="Масло",mode="ONCE",anchor="2026-11-28",interval=1,unit="DAY",due="2026-11-28",category="Автомобиль")
        val b=a.copy(id="b",title="Фильтр",category="Дом")
        val closed=a.copy(id="closed",title="Закрытое",closed=true,due=null)
        var locked by mutableStateOf(false)
        var picked:String?=null
        compose.setContent{ZaraneeTheme{TaskWidgetPicker(listOf(a,b,closed),locked,false,false,{},onPick={picked=it.id})}}
        compose.onNodeWithTag("widget-task-search").performTextInput("авто")
        compose.onNodeWithTag("widget-pick-a").assertIsDisplayed().performClick()
        assertEquals("a",picked)
        compose.onNodeWithTag("widget-pick-b").assertDoesNotExist()
        compose.onNodeWithTag("widget-pick-closed").assertDoesNotExist()
        compose.runOnIdle{locked=true}
        compose.onNodeWithTag("widget-task-search").assertDoesNotExist()
        compose.onNodeWithText("Масло").assertDoesNotExist()
        compose.onNodeWithTag("widget-pick-a").assertDoesNotExist()
    }
}
