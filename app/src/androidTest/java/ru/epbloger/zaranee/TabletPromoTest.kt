package ru.epbloger.zaranee

import android.graphics.Bitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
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
class TabletPromoTest {
    private val compose=createComposeRule()
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val context get()=instrumentation.targetContext
    private lateinit var db:ZaraneeDb
    private val resource=object:org.junit.rules.ExternalResource(){
        override fun before(){
            context.getSharedPreferences("tutorial",0).edit().clear().putBoolean("done",true).commit()
            context.getSharedPreferences("context_tips",0).edit().clear().putBoolean("hide_all",true).commit()
            context.getSharedPreferences("appearance",0).edit().putString("theme","light").commit()
            context.getSharedPreferences("task_pins",0).edit().clear().commit()
            db=Room.inMemoryDatabaseBuilder(context,ZaraneeDb::class.java).build()
        }
        override fun after(){db.close()}
    }
    @get:Rule val rules:org.junit.rules.RuleChain=org.junit.rules.RuleChain.outerRule(resource).around(compose)
    private fun capture(name:String){
        compose.waitForIdle()
        val dir=requireNotNull(InstrumentationRegistry.getArguments().getString("additionalTestOutputDir"))
        val folder=File(dir,"tablet-promo").apply{mkdirs()}
        val bitmap=requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        try{
            assertTrue("Landscape HD screenshot required: "+bitmap.width+"x"+bitmap.height,bitmap.width>=1920&&bitmap.height>=1080&&bitmap.width>bitmap.height)
            File(folder,name+".png").outputStream().use{assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,it))}
        }finally{bitmap.recycle()}
    }
    @Test fun captureActualTabletScreens(){
        val day=LocalDate.now()
        val today=day.toString()
        fun task(id:String,title:String,category:String,offset:Long,interval:Int=7,minutes:Int=15,assetId:String?=null)=
            Task(id=id,title=title,mode="RELATIVE",anchor=day.plusDays(offset).toString(),interval=interval,unit="DAY",due=day.plusDays(offset).toString(),category=category,minutes=minutes,assetId=assetId,reminderMinute=540)
        runBlocking{
            val dao=db.tasks()
            dao.insertAsset(Asset(id="car",title="Автомобиль",model="Семейный автомобиль",counterUnit="км",reading=48500L))
            dao.insertAsset(Asset(id="filter",title="Фильтр для воды",model="Кухня",purchaseDate=day.minusMonths(4).toString(),warrantyUntil=day.plusMonths(8).toString()))
            dao.insertAsset(Asset(id="laptop",title="Ноутбук",purchaseDate=day.minusMonths(7).toString(),warrantyUntil=day.plusMonths(5).toString()))
            dao.insertMany(listOf(
                task("a","Заменить фильтр","Дом",0,30,20,"filter"),
                task("b","Полить растения","Дом",0,3,10),
                task("c","Проверить автомобиль","Автомобиль",1,30,30,"car"),
                task("d","Разобрать документы","Личное",3,30,15),
                task("e","Проверить гарантию ноутбука","Техника",5,90,10,"laptop"),
                task("f","Уборка дома","Дом",-2,7,45),
                task("g","Проверить давление в шинах","Автомобиль",-1,14,15,"car")
            ))
            assertNotNull(dao.complete("f",0,day.minusDays(2),actualMinutes=45))
            assertNotNull(dao.complete("g",0,day.minusDays(1),actualMinutes=15))
        }
        var smallest=0
        var landscape=false
        compose.setContent{
            val config=LocalConfiguration.current
            androidx.compose.runtime.SideEffect {
                smallest=config.smallestScreenWidthDp
                landscape=config.screenWidthDp>config.screenHeightDp
            }
            ZaraneeApp(db.tasks())
        }
        compose.runOnIdle{assertTrue("Tablet configuration required, sw="+smallest,smallest>=600);assertTrue("Landscape configuration required",landscape)}
        for((tab,name,file) in listOf(Triple(0,"Мои дела","01-tasks"),Triple(1,"Календарь","02-calendar"),Triple(2,"Мои вещи","03-assets"),Triple(3,"Статистика","04-statistics"))){
            compose.onNodeWithTag("main-nav-"+tab).assertIsDisplayed().performClick()
            compose.onNodeWithTag("main-list").performScrollToIndex(0)
            compose.onAllNodesWithText(name,substring=false).onFirst().assertIsDisplayed()
            if(tab==0)compose.waitUntil(10000){compose.onAllNodesWithText("Заменить фильтр",substring=false).fetchSemanticsNodes().isNotEmpty()}
            if(tab==2)compose.waitUntil(10000){compose.onAllNodesWithText("Автомобиль",substring=false).fetchSemanticsNodes().isNotEmpty()}
            capture(file)
        }
        compose.onNodeWithTag("main-nav-0").performClick()
        compose.onNodeWithTag("main-add-task").assertIsDisplayed().performClick()
        compose.onNodeWithTag("task-title").performTextInput("Обслужить велосипед")
        compose.onNodeWithTag("task-title").performImeAction()
        compose.waitUntil(10000){compose.onAllNodesWithTag("task-step-1").fetchSemanticsNodes().isNotEmpty()}
        capture("05-schedule")
    }
}
