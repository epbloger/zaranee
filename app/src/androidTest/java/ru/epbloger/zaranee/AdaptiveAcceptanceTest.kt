package ru.epbloger.zaranee

import android.graphics.Bitmap
import android.util.Log
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import ru.epbloger.zaranee.data.*
import ru.epbloger.zaranee.ui.ZaraneeApp
import java.io.File
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class AdaptiveAcceptanceTest {
    private val compose=createComposeRule()
    private lateinit var db:ZaraneeDb
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val context get()=instrumentation.targetContext
    private val resource=object:org.junit.rules.ExternalResource(){
        override fun before(){
            context.getSharedPreferences("tutorial",0).edit().clear().putBoolean("done",true).commit()
            context.getSharedPreferences("context_tips",0).edit().clear().putBoolean("hide_all",true).commit()
            context.getSharedPreferences("appearance",0).edit().putString("theme","dark").commit()
            context.getSharedPreferences("task_pins",0).edit().clear().commit()
            db=Room.inMemoryDatabaseBuilder(context,ZaraneeDb::class.java).build()
        }
        override fun after(){
            db.close()
            for(name in listOf("tutorial","context_tips","appearance","task_pins"))context.getSharedPreferences(name,0).edit().clear().commit()
        }
    }
    @get:Rule val rules:org.junit.rules.RuleChain=org.junit.rules.RuleChain.outerRule(resource).around(compose)

    /** Save actual rendered screens when AGP provides the additional-test-output directory. */
    private fun capture(name:String){
        compose.waitForIdle()
        val dir=InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")?.takeIf{it.isNotBlank()}
        if(dir==null){Log.i("ZaraneeVisual","No additionalTestOutputDir supplied; semantic acceptance still executed");return}
        val folder=File(dir,"visual-acceptance").apply{mkdirs()}
        val bitmap=requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        try{File(folder,name+".png").outputStream().use{assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,it))}}finally{bitmap.recycle()}
    }
    @Test fun largeTextDarkAndLightMainFlows(){
        val today=LocalDate.now().toString()
        val a=Task(id="a",title="Заменить фильтр",mode="RELATIVE",anchor=today,interval=30,unit="DAY",due=today,category="Дом")
        val b=a.copy(id="b",title="Проверить автомобиль",category="Автомобиль")
        runBlocking{db.tasks().insertMany(listOf(a,b))}
        var large by mutableStateOf(true)
        compose.setContent{
            val density=LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density,if(large)1.5f else 1f)){ZaraneeApp(db.tasks())}
        }
        val listBounds=compose.onNodeWithTag("main-list").fetchSemanticsNode().boundsInRoot
        val addBounds=compose.onNodeWithTag("main-add-task").fetchSemanticsNode().boundsInRoot
        assertTrue("Primary action must not cover scrollable content",listBounds.bottom<=addBounds.top+1f)
        compose.onNodeWithTag("main-list").performScrollToNode(hasTestTag("batch-open"))
        compose.onNodeWithTag("batch-open").assertIsDisplayed().performClick()
        compose.onNodeWithTag("batch-list").performScrollToNode(hasTestTag("batch-row-a"))
        compose.onNodeWithTag("batch-row-a").assertIsDisplayed().performClick()
        compose.onNodeWithTag("batch-list").performScrollToNode(hasTestTag("batch-row-b"))
        compose.onNodeWithTag("batch-row-b").assertIsDisplayed().performClick()
        compose.onNodeWithTag("batch-confirm").assertIsEnabled().assertIsDisplayed()
        capture("large-dark-batch")
        compose.onNodeWithText("Отмена").performClick()
        assertTrue(runBlocking{db.tasks().snapshot().completions.isEmpty()})
        compose.onNodeWithTag("main-add-task").assertIsDisplayed().performClick()
        compose.onNodeWithTag("task-editor-list").performScrollToNode(hasTestTag("task-title"))
        compose.onNodeWithTag("task-title").performTextInput("Тест крупного шрифта")
        compose.onNodeWithTag("task-editor-list").performScrollToNode(hasTestTag("task-category-select"))
        compose.onNodeWithTag("task-category-select").assertIsDisplayed().performClick()
        compose.onNodeWithTag("category-editor-list").performScrollToNode(hasText("Дом"))
        compose.onNodeWithText("Дом",substring=false).assertIsDisplayed().performClick()
        capture("large-dark-editor-name")
        compose.onNodeWithTag("task-next").assertIsDisplayed().assertIsEnabled()
        val nextBounds=compose.onNodeWithTag("task-next").fetchSemanticsNode().boundsInRoot
        val backBounds=compose.onNodeWithTag("task-back").fetchSemanticsNode().boundsInRoot
        assertTrue("Editor navigation buttons must share their height",kotlin.math.abs(nextBounds.height-backBounds.height)<=1f)
        assertTrue("Editor navigation buttons must share their width",kotlin.math.abs(nextBounds.width-backBounds.width)<=1f)
        assertTrue("Primary action must have a 48dp minimum touch height",nextBounds.height+1f>=48f*context.resources.displayMetrics.density)
        compose.onNodeWithTag("task-next").performClick()
        compose.onNodeWithTag("task-save").assertIsDisplayed().assertIsEnabled()
        capture("large-dark-editor")
        compose.onNodeWithTag("task-details").performClick()
        capture("large-dark-editor-details")
        compose.onNodeWithTag("task-save").performClick()
        compose.waitUntil(5000){runBlocking{db.tasks().snapshot().tasks.size==3}}
        assertEquals("Дом",runBlocking{db.tasks().snapshot().tasks.single{it.title=="Тест крупного шрифта"}.category})
        compose.runOnIdle{large=false;context.getSharedPreferences("appearance",0).edit().putString("theme","light").apply()}
        for((tab,name) in listOf(0 to "Мои дела",1 to "Календарь",2 to "Мои вещи",3 to "Статистика")){
            compose.onNodeWithTag("main-nav-"+tab).assertIsDisplayed().performClick()
            compose.onNodeWithTag("main-list").performScrollToIndex(0)
            compose.onAllNodesWithText(name,substring=false).onFirst().assertIsDisplayed()
            capture("light-tab-"+tab)
        }
        compose.onNodeWithTag("main-reminders").assertIsDisplayed().performClick()
        compose.onNodeWithText("Ежедневная сводка",substring=false).assertExists()
        capture("light-reminders")
        compose.onNodeWithText("Готово",substring=false).performClick()
    }
}
