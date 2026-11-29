package ru.epbloger.zaranee

import androidx.compose.ui.test.*
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import ru.epbloger.zaranee.data.ZaraneeDb
import ru.epbloger.zaranee.ui.ZaraneeApp

@RunWith(AndroidJUnit4::class)
class UserFlowTest{
    private val compose=createComposeRule()
    private lateinit var db:ZaraneeDb
    private val incoming=mutableStateOf<String?>(null)
    // The database must outlive the Compose rule, including disposal of Room Flow collectors.
    private val databaseResource=object:org.junit.rules.ExternalResource(){
        override fun before(){
            val context=InstrumentationRegistry.getInstrumentation().targetContext
            context.getSharedPreferences("tutorial",0).edit().clear().commit()
            context.getSharedPreferences("task_pins",0).edit().clear().commit()
            db=Room.inMemoryDatabaseBuilder(context,ZaraneeDb::class.java).build()
        }
        override fun after(){db.close()}
    }
    @get:Rule val rules:org.junit.rules.RuleChain=org.junit.rules.RuleChain.outerRule(databaseResource).around(compose)
    @Before fun setUp(){
        incoming.value=null
        compose.setContent{ZaraneeApp(db.tasks(),incomingText=incoming.value,onIncomingConsumed={incoming.value=null})}
    }
    private fun clickAdd(tag:String){
        compose.onNodeWithText("Добавить дело",useUnmergedTree=true).assertIsDisplayed()
        compose.onNodeWithTag(tag).assertIsDisplayed().assertHasClickAction().assertContentDescriptionEquals("Добавить дело").performClick()
    }
    @Test fun guidedPracticeNeverPersistsDemoData(){
        compose.onNodeWithText("Далее").performClick()
        compose.onNodeWithText("Создай первое дело").assertIsDisplayed()
        clickAdd("tutorial-add-task")
        compose.onNodeWithTag("task-title").performTextInput("Тренировочное дело")
        compose.onNodeWithTag("task-next").assertIsEnabled().performClick()
        compose.onNodeWithTag("task-save").performClick()
        compose.onNodeWithTag("task-done").performClick()
        compose.onNodeWithText("Начать").performClick()
        compose.onNodeWithText("Мои дела").assertIsDisplayed()
        val snapshot=runBlocking{db.tasks().snapshot()}
        assertTrue(snapshot.tasks.isEmpty())
        assertTrue(snapshot.completions.isEmpty())
    }
    @Test fun skipGuideAndCreateRealTask(){
        compose.onNodeWithText("Пропустить").performClick()
        compose.onNodeWithText("Мои дела").assertIsDisplayed()
        clickAdd("main-add-task")
        compose.onNodeWithTag("task-next").assertIsNotEnabled()
        compose.onNodeWithTag("task-validation-message").assertTextContains("Укажи название дела.")
        assertTrue(runBlocking{db.tasks().snapshot().tasks.isEmpty()})
        compose.onNodeWithTag("task-title").performTextInput("Проверить фильтр")
        compose.onNodeWithTag("task-validation-message").assertDoesNotExist()
        compose.onNodeWithTag("task-next").assertIsEnabled().performClick()
        compose.onNodeWithTag("task-save").performClick()
        compose.waitUntil(5000){runBlocking{db.tasks().snapshot().tasks.size==1}}
        compose.onNodeWithTag("main-list").performScrollToNode(hasTestTag("task-done"))
        compose.onNodeWithTag("task-done").assertIsDisplayed().assertHasClickAction().performClick()
        compose.waitUntil(5000){runBlocking{db.tasks().snapshot().completions.size==1}}
        assertEquals("Проверить фильтр",runBlocking{db.tasks().snapshot().tasks.single().title})
        compose.onNodeWithTag("main-list").performScrollToNode(hasTestTag("task-last-completed"))
        compose.onNodeWithTag("task-last-completed").assertIsDisplayed().assertTextContains("Последний раз: сегодня")
    }

    @Test fun changedDraftRequiresExplicitDiscard(){
        compose.onNodeWithText("Пропустить").performClick()
        compose.onNodeWithText("Мои дела").assertIsDisplayed()
        clickAdd("main-add-task")
        compose.onNodeWithTag("task-title").performTextInput("Черновик")
        compose.onNodeWithText("Отмена").performClick()
        compose.onNodeWithText("Выйти без сохранения?").assertIsDisplayed()
        compose.onNodeWithText("Продолжить редактирование").performClick()
        compose.onNodeWithTag("task-title").assertTextContains("Черновик")
        compose.onNodeWithText("Отмена").performClick()
        compose.onNodeWithText("Не сохранять").performClick()
        compose.onNodeWithText("Мои дела").assertIsDisplayed()
        assertTrue(runBlocking{db.tasks().snapshot().tasks.isEmpty()})
    }

    @Test fun optionalPracticeRequiresCorrectActionsAndNeverWritesData(){
        compose.onNodeWithText("Далее").performClick()
        clickAdd("tutorial-add-task")
        compose.onNodeWithTag("task-title").performTextInput("Тренировочное дело")
        compose.onNodeWithTag("task-next").assertIsEnabled().performClick()
        compose.onNodeWithTag("task-save").performClick()
        compose.onNodeWithTag("task-done").performClick()
        compose.onNodeWithTag("tutorial-list").performScrollToNode(hasTestTag("tutorial-more"))
        compose.onNodeWithTag("tutorial-more").performClick()
        compose.onNodeWithText("Далее").assertIsNotEnabled()
        compose.onNodeWithTag("tutorial-list").performScrollToNode(hasTestTag("practice-check-first"))
        compose.onNodeWithTag("practice-check-first").assertIsDisplayed().assertHasClickAction().performClick()
        compose.onNodeWithText("Далее").assertIsNotEnabled()
        compose.onNodeWithTag("tutorial-list").performScrollToNode(hasTestTag("practice-check-second"))
        compose.onNodeWithTag("practice-check-second").assertIsDisplayed().assertHasClickAction().performClick()
        compose.onNodeWithText("Далее").assertIsEnabled().performClick()
        compose.onNodeWithTag("tutorial-list").performScrollToNode(hasTestTag("practice-reading-1499"))
        compose.onNodeWithTag("practice-reading-1499").assertIsDisplayed().assertHasClickAction().performClick()
        compose.onNodeWithText("Далее").assertIsNotEnabled()
        compose.onNodeWithTag("tutorial-list").performScrollToNode(hasTestTag("practice-reading-1500"))
        compose.onNodeWithTag("practice-reading-1500").assertIsDisplayed().assertHasClickAction().performClick()
        compose.onNodeWithText("Далее").assertIsEnabled().performClick()
        compose.onNodeWithTag("tutorial-list").performScrollToNode(hasTestTag("practice-backup-wrong"))
        compose.onNodeWithTag("practice-backup-wrong").assertIsDisplayed().assertHasClickAction().performClick()
        compose.onNodeWithText("Далее").assertIsNotEnabled()
        compose.onNodeWithTag("tutorial-list").performScrollToNode(hasTestTag("practice-backup-right"))
        compose.onNodeWithTag("practice-backup-right").assertIsDisplayed().assertHasClickAction().performClick()
        compose.onNodeWithText("Далее").assertIsEnabled().performClick()
        compose.onNodeWithText("Начать").performClick()
        compose.onNodeWithText("Мои дела").assertIsDisplayed()
        val snapshot=runBlocking{db.tasks().snapshot()}
        assertTrue(snapshot.tasks.isEmpty())
        assertTrue(snapshot.assets.isEmpty())
        assertTrue(snapshot.completions.isEmpty())
        assertTrue(snapshot.readings.isEmpty())
    }
    @Test fun activeHistoryAndTrashObserversSurviveUntilUiDisposal(){
        compose.onNodeWithText("Пропустить").performClick()
        clickAdd("main-add-task")
        compose.onNodeWithTag("task-title").performTextInput("Проверка наблюдателей")
        compose.onNodeWithTag("task-next").assertIsEnabled().performClick()
        compose.onNodeWithTag("task-save").performClick()
        compose.waitUntil(5000){runBlocking{db.tasks().snapshot().tasks.size==1}}
        compose.onNodeWithTag("main-list").performScrollToNode(hasTestTag("task-done"))
        compose.onNodeWithTag("task-done").performClick()
        compose.waitUntil(5000){runBlocking{db.tasks().snapshot().completions.size==1}}
        compose.onNodeWithContentDescription("Меню").performClick()
        compose.onNodeWithText("Корзина").performClick()
        compose.waitForIdle()
        assertEquals(1,runBlocking{db.tasks().snapshot().completions.size})
    }

    @Test fun quickPresetCreatesDailyTaskWithoutOpeningAdvancedSettings(){
        compose.onNodeWithText("Пропустить").performClick()
        clickAdd("main-add-task")
        compose.onNodeWithTag("task-title").performTextInput("Полить цветы")
        compose.onNodeWithTag("task-next").assertIsEnabled().performClick()
        compose.onNodeWithTag("task-editor-list").performScrollToNode(hasTestTag("task-preset-daily"))
        compose.onNodeWithTag("task-preset-daily").assertIsDisplayed().performClick()
        compose.onNodeWithTag("task-preset-daily").assertIsSelected()
        compose.onNodeWithTag("task-save").assertIsEnabled().performClick()
        compose.waitUntil(5000){runBlocking{db.tasks().snapshot().tasks.size==1}}
        val task=runBlocking{db.tasks().snapshot().tasks.single()}
        assertEquals("RELATIVE",task.mode)
        assertEquals(1,task.interval)
        assertEquals("DAY",task.unit)
        assertEquals(java.time.LocalDate.now().toString(),task.due)
    }

    @Test fun assetCanBeCreatedWithOnlyName(){
        compose.onNodeWithText("Пропустить").performClick()
        compose.onNodeWithText("Вещи").performClick()
        compose.onNodeWithTag("main-list").performScrollToNode(hasTestTag("asset-add"))
        compose.onNodeWithTag("asset-add").performClick()
        compose.onNodeWithTag("asset-save").assertIsNotEnabled()
        compose.onNodeWithText("Укажи название вещи.").assertExists()
        assertTrue(runBlocking{db.tasks().snapshot().assets.isEmpty()})
        compose.onNodeWithTag("asset-title").performTextInput("Кофемашина")
        compose.onNodeWithTag("asset-unit").assertDoesNotExist()
        compose.onNodeWithText("Серийный номер").assertDoesNotExist()
        compose.onNodeWithTag("asset-save").assertIsEnabled().performClick()
        compose.waitUntil(5000){runBlocking{db.tasks().snapshot().assets.size==1}}
        val asset=runBlocking{db.tasks().snapshot().assets.single()}
        assertEquals("Кофемашина",asset.title)
        assertNull(asset.reading)
        assertEquals("",asset.counterUnit)
    }

    @Test fun lastCompletionCanBeUndoneFromHistory(){
        compose.onNodeWithText("Пропустить").performClick()
        clickAdd("main-add-task")
        compose.onNodeWithTag("task-title").performTextInput("Проверить насос")
        compose.onNodeWithTag("task-next").assertIsEnabled().performClick()
        compose.onNodeWithTag("task-save").performClick()
        compose.waitUntil(5000){runBlocking{db.tasks().snapshot().tasks.size==1}}
        val original=runBlocking{db.tasks().snapshot().tasks.single()}
        compose.onNodeWithTag("main-list").performScrollToNode(hasTestTag("task-done"))
        compose.onNodeWithTag("task-done").performClick()
        compose.waitUntil(5000){runBlocking{db.tasks().snapshot().completions.size==1}}
        compose.onNodeWithContentDescription("Меню").performClick()
        compose.onNodeWithText("История").performClick()
        compose.onNodeWithTag("main-list").performScrollToNode(hasTestTag("history-undo"))
        compose.onNodeWithTag("history-undo").assertIsDisplayed().performClick()
        compose.onNodeWithTag("history-undo-confirm").assertIsEnabled().performClick()
        compose.waitUntil(5000){runBlocking{db.tasks().snapshot().completions.isEmpty()}}
        assertEquals(original.copy(revision=2,occurrence=2),runBlocking{db.tasks().snapshot().tasks.single()})
    }

    @Test fun copyExistingTaskWithoutEditingOriginal(){
        compose.onNodeWithText("Пропустить").performClick()
        clickAdd("main-add-task")
        compose.onNodeWithTag("task-title").performTextInput("Проверить пылесос")
        compose.onNodeWithTag("task-next").assertIsEnabled()
        // Advance through the editor IME action, avoiding a moving button while the IME settles.
        // The staged editor and other user flows still verify the actual Next button by touch.
        compose.onNodeWithTag("task-title").performImeAction()
        compose.waitUntil(5000){compose.onAllNodesWithTag("task-step-1").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag("task-save").assertIsDisplayed().assertIsEnabled().performClick()
        compose.waitUntil(5000){runBlocking{db.tasks().snapshot().tasks.size==1}}
        val original=runBlocking{db.tasks().snapshot().tasks.single()}
        compose.onNodeWithTag("main-list").performScrollToNode(hasContentDescription("Другие действия"))
        compose.onNodeWithContentDescription("Другие действия").performClick()
        compose.onNodeWithText("Создать копию").performClick()
        compose.onNodeWithTag("task-copy-confirm").assertIsEnabled().performClick()
        compose.waitUntil(5000){runBlocking{db.tasks().snapshot().tasks.size==2}}
        val snapshot=runBlocking{db.tasks().snapshot()}
        assertEquals(original,snapshot.tasks.first{it.id==original.id})
        assertEquals("Проверить пылесос (копия)",snapshot.tasks.first{it.id!=original.id}.title)
        assertTrue(snapshot.completions.isEmpty())
    }

    @Test fun quickTextSuggestionOnlyAppliesWhenTapped(){
        compose.onNodeWithText("Пропустить").performClick()
        clickAdd("main-add-task")
        compose.onNodeWithTag("task-title").performTextInput("Полить цветы каждый день")
        compose.onNodeWithTag("task-title").assertTextContains("Полить цветы каждый день")
        compose.onNodeWithTag("task-editor-list").performScrollToNode(hasTestTag("task-apply-suggestion"))
        compose.onNodeWithTag("task-apply-suggestion").performClick()
        compose.onNodeWithTag("task-title").assertTextContains("Полить цветы")
        compose.onNodeWithTag("task-next").assertIsEnabled().performClick()
        compose.onNodeWithTag("task-save").assertIsEnabled().performClick()
        compose.waitUntil(5000){runBlocking{db.tasks().snapshot().tasks.size==1}}
        val task=runBlocking{db.tasks().snapshot().tasks.single()}
        assertEquals("Полить цветы",task.title)
        assertEquals("RELATIVE",task.mode)
        assertEquals(1,task.interval)
        assertEquals("DAY",task.unit)
    }

    @Test fun pinAndUnpinDoesNotChangeTaskData(){
        compose.onNodeWithText("Пропустить").performClick()
        clickAdd("main-add-task")
        compose.onNodeWithTag("task-title").performTextInput("Важное дело")
        compose.onNodeWithTag("task-next").assertIsEnabled().performClick()
        compose.onNodeWithTag("task-save").performClick()
        compose.waitUntil(5000){runBlocking{db.tasks().snapshot().tasks.size==1}}
        val before=runBlocking{db.tasks().snapshot().normalized()}
        compose.onNodeWithTag("main-list").performScrollToNode(hasContentDescription("Другие действия"))
        compose.onNodeWithContentDescription("Другие действия").performClick()
        compose.onNodeWithText("Закрепить").performClick()
        compose.onNodeWithTag("main-list").performScrollToNode(hasTestTag("task-pinned"))
        compose.onNodeWithTag("task-pinned").assertIsDisplayed()
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals(setOf(before.tasks.single().id),ru.epbloger.zaranee.ui.TaskPinStore.read(context))
        compose.onNodeWithTag("main-list").performScrollToNode(hasTestTag("task-pinned"))
        compose.onNodeWithTag("task-pinned").assertHasClickAction().assertIsDisplayed().performClick()
        compose.waitUntil(5000){ru.epbloger.zaranee.ui.TaskPinStore.read(context).isEmpty()}
        compose.onNodeWithTag("task-pinned").assertDoesNotExist()
        assertTrue(ru.epbloger.zaranee.ui.TaskPinStore.read(context).isEmpty())
        assertEquals(before,runBlocking{db.tasks().snapshot().normalized()})
    }

    @Test fun batchCompletionRequiresSelectionAndConfirmation(){
        compose.onNodeWithText("Пропустить").performClick()
        val date=java.time.LocalDate.now().toString()
        val a=ru.epbloger.zaranee.data.Task(title="Первое дело",mode="RELATIVE",anchor=date,interval=7,unit="DAY",due=date)
        val b=a.copy(id=java.util.UUID.randomUUID().toString(),title="Второе дело")
        runBlocking{db.tasks().insertMany(listOf(a,b))}
        compose.waitUntil(5000){compose.onAllNodesWithTag("main-list").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag("main-list").performScrollToNode(hasTestTag("batch-open"))
        compose.onNodeWithTag("batch-open").performClick()
        compose.onNodeWithTag("batch-confirm").assertIsNotEnabled()
        compose.onNodeWithTag("batch-list").performScrollToNode(hasText("Выбери хотя бы одно дело."))
        compose.onNodeWithText("Выбери хотя бы одно дело.").assertIsDisplayed()
        compose.onNodeWithTag("batch-list").performScrollToNode(hasTestTag("batch-row-"+a.id))
        compose.onNodeWithTag("batch-row-"+a.id).performClick()
        compose.onNodeWithTag("batch-list").performScrollToNode(hasTestTag("batch-row-"+b.id))
        compose.onNodeWithTag("batch-row-"+b.id).performClick()
        assertTrue(runBlocking{db.tasks().snapshot().completions.isEmpty()})
        compose.onNodeWithTag("batch-confirm").assertIsEnabled().performClick()
        compose.waitUntil(5000){runBlocking{db.tasks().snapshot().completions.size==2}}
        assertEquals(setOf(a.id,b.id),runBlocking{db.tasks().snapshot().completions.map{it.taskId}.toSet()})
    }

    @Test fun chooseExistingCategoryWithoutTypingAgain(){
        compose.onNodeWithText("Пропустить").performClick()
        val date=java.time.LocalDate.now().toString()
        runBlocking{db.tasks().insert(ru.epbloger.zaranee.data.Task(title="Первое",mode="ONCE",anchor=date,interval=1,unit="DAY",due=date,category="Мастерская"))}
        clickAdd("main-add-task")
        compose.onNodeWithTag("task-title").performTextInput("Второе")
        compose.onNodeWithTag("task-editor-list").performScrollToNode(hasTestTag("task-category-select"))
        compose.onNodeWithTag("task-category-select").performClick()
        compose.onNodeWithTag("category-editor-query").performTextInput("Мастерская")
        compose.onNodeWithText("Выбрать название").performClick()
        compose.onNodeWithTag("task-next").assertIsEnabled().performClick()
        compose.onNodeWithTag("task-save").performClick()
        compose.waitUntil(5000){runBlocking{db.tasks().snapshot().tasks.size==2}}
        assertEquals(setOf("Мастерская"),runBlocking{db.tasks().snapshot().tasks.map{it.category}.toSet()})
    }
    @Test fun sharedTextRemainsDraftUntilExplicitSave(){
        compose.onNodeWithText("Пропустить").performClick()
        compose.runOnIdle{incoming.value="Заменить фильтр каждые 30 дней"}
        compose.onNodeWithText("Добавить полученный текст?").assertIsDisplayed()
        compose.onNodeWithText("Отмена",substring=false).performClick()
        assertTrue(runBlocking{db.tasks().snapshot().tasks.isEmpty()})
        compose.runOnIdle{incoming.value="Заменить фильтр каждые 30 дней"}
        compose.onNodeWithText("Открыть дело",substring=false).performClick()
        compose.onNodeWithTag("task-title").assertTextContains("Заменить фильтр каждые 30 дней")
        assertTrue(runBlocking{db.tasks().snapshot().tasks.isEmpty()})
        compose.onNodeWithTag("task-apply-suggestion").performClick()
        compose.onNodeWithTag("task-next").assertIsEnabled().performClick()
        compose.onNodeWithTag("task-save").assertIsEnabled().performClick()
        compose.waitUntil(5000){runBlocking{db.tasks().snapshot().tasks.size==1}}
        val task=runBlocking{db.tasks().snapshot().tasks.single()}
        assertEquals("Заменить фильтр",task.title)
        assertEquals(30,task.interval)
        assertEquals("DAY",task.unit)
        assertTrue(runBlocking{db.tasks().snapshot().completions.isEmpty()})
    }

    @Test fun stagedEditorRetainsDraftAndOnlySavesAfterConfirmation(){
        compose.onNodeWithText("Пропустить").performClick()
        clickAdd("main-add-task")
        compose.onNodeWithTag("task-next").assertIsNotEnabled()
        compose.onNodeWithTag("task-title").performTextInput("Проверка этапов")
        compose.onNodeWithTag("task-next").performClick()
        compose.onNodeWithTag("task-step-1").assertIsDisplayed()
        compose.onNodeWithTag("task-editor-list").performScrollToNode(hasTestTag("task-preset-daily"))
        compose.onNodeWithTag("task-preset-daily").performClick()
        compose.onNodeWithTag("task-details").performClick()
        compose.onNodeWithTag("task-step-2").assertIsDisplayed()
        compose.onNodeWithTag("task-back").performClick()
        compose.onNodeWithTag("task-editor-list").performScrollToNode(hasTestTag("task-preset-daily"))
        compose.onNodeWithTag("task-preset-daily").assertIsSelected()
        compose.onNodeWithTag("task-back").performClick()
        compose.onNodeWithTag("task-title").assertTextContains("Проверка этапов")
        assertTrue(runBlocking{db.tasks().snapshot().tasks.isEmpty()})
        compose.onNodeWithTag("task-next").performClick()
        compose.onNodeWithTag("task-save").performClick()
        compose.waitUntil(5000){runBlocking{db.tasks().snapshot().tasks.size==1}}
        assertEquals(1,runBlocking{db.tasks().snapshot().tasks.single().interval})
    }

    @Test fun aboutIsSeparateAndLegalDocumentsAreAvailableOffline(){
        compose.onNodeWithText("Пропустить").performClick()
        compose.onNodeWithTag("main-menu").performClick()
        compose.onNodeWithTag("side-menu").performScrollToNode(hasTestTag("drawer-10"))
        compose.onNodeWithTag("drawer-10").performClick()
        compose.onNodeWithTag("about-page").assertIsDisplayed()
        for(id in listOf("privacy","terms","ads","developer")){
            compose.onNodeWithTag("main-list").performScrollToNode(hasTestTag("legal-"+id))
            compose.onNodeWithTag("legal-"+id).performClick()
            compose.onNodeWithTag("legal-document").assertIsDisplayed()
            compose.onNodeWithText("Редакция от 29 ноября 2026 г.").assertIsDisplayed()
            compose.onNodeWithText("Закрыть").performClick()
        }
        compose.onNodeWithTag("main-list").performScrollToNode(hasTestTag("official-website"))
        compose.onNodeWithTag("official-website").assertHasClickAction().assertIsDisplayed()
        assertTrue(runBlocking{db.tasks().snapshot().tasks.isEmpty()})
    }

    @Test fun deadlinesAreVisibleAndUpcomingFilterDoesNotChangeData(){
        compose.onNodeWithText("Пропустить").performClick()
        val today=java.time.LocalDate.now()
        val first=ru.epbloger.zaranee.data.Task(id="soon",title="Замена фильтра",mode="ONCE",anchor=today.plusDays(3).toString(),interval=1,unit="DAY",due=today.plusDays(3).toString())
        val late=first.copy(id="late",title="Просроченное дело",anchor=today.minusDays(2).toString(),due=today.minusDays(2).toString())
        runBlocking{db.tasks().insertMany(listOf(first,late))}
        compose.onNodeWithTag("main-list").performScrollToNode(hasTestTag("deadline-late"))
        compose.onNodeWithTag("deadline-late").assertIsDisplayed().assertTextContains("Просрочено на 2 дня")
        compose.onNodeWithTag("main-list").performScrollToNode(hasTestTag("deadline-soon"))
        compose.onNodeWithTag("deadline-soon").assertIsDisplayed().assertTextContains("Осталось 3 дня")
        compose.onNodeWithTag("main-list").performScrollToNode(hasText("Скоро",substring=false))
        compose.onNodeWithText("Скоро",substring=false).performClick()
        compose.onNodeWithTag("main-list").performScrollToNode(hasTestTag("deadline-soon"))
        compose.onNodeWithTag("deadline-late").assertDoesNotExist()
        assertEquals(setOf(first,late),runBlocking{db.tasks().snapshot().tasks.toSet()})
    }

    @Test fun staleTaskEditShowsErrorInEditorAndKeepsNewerData(){
        compose.onNodeWithText("Пропустить").performClick()
        val today=java.time.LocalDate.now().toString()
        val task=ru.epbloger.zaranee.data.Task(id="stale-editor",title="Исходное дело",mode="ONCE",anchor=today,interval=1,unit="DAY",due=today)
        runBlocking{db.tasks().insert(task)}
        compose.onNodeWithTag("main-list").performScrollToNode(hasContentDescription("Другие действия"))
        compose.onNodeWithContentDescription("Другие действия").performClick()
        compose.onNodeWithText("Редактировать",substring=false).performClick()
        compose.onNodeWithTag("task-title").performTextReplacement("Устаревший черновик")
        compose.onNodeWithTag("task-next").performClick()
        assertTrue(runBlocking{db.tasks().edit(task.copy(title="Более свежие данные"),task.revision)})
        compose.onNodeWithTag("task-save").performClick()
        compose.waitUntil(5000){compose.onAllNodesWithTag("task-save-error").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag("task-save-error").assertIsDisplayed().assertTextContains("Данные изменились",substring=true)
        compose.onNodeWithTag("task-back").performClick()
        compose.onNodeWithTag("task-title").assertTextContains("Устаревший черновик")
        assertEquals("Более свежие данные",runBlocking{db.tasks().get(task.id)?.title})
        assertEquals(1L,runBlocking{db.tasks().get(task.id)?.revision})
    }

    @Test fun intradayEditorCreatesOneTaskAndIndependentChecks(){
        compose.onNodeWithText("Пропустить").performClick()
        clickAdd("main-add-task")
        compose.onNodeWithTag("task-title").performTextInput("Три проверки")
        compose.onNodeWithTag("task-next").performClick()
        compose.onNodeWithTag("task-editor-list").performScrollToNode(hasTestTag("task-preset-intraday"))
        compose.onNodeWithTag("task-preset-intraday").performClick()
        compose.onNodeWithTag("task-editor-list").performScrollToNode(hasTestTag("slots-manual"))
        compose.onNodeWithTag("slots-manual").performClick()
        compose.onNodeWithTag("task-editor-list").performScrollToNode(hasTestTag("intraday-times"))
        compose.onNodeWithTag("intraday-times").performTextReplacement("08:00, 14:00, 20:00")
        compose.onNodeWithTag("task-save").assertIsEnabled().performClick()
        compose.waitUntil(5000){runBlocking{db.tasks().snapshot().tasks.size==1}}
        val task=runBlocking{db.tasks().snapshot().tasks.single()}
        assertEquals("480,840,1200",task.intradayTimes)
        compose.onNodeWithTag("main-list").performScrollToNode(hasTestTag("intraday-check-480"))
        compose.onNodeWithTag("intraday-check-480").assertIsOff().performClick()
        compose.waitUntil(5000){runBlocking{db.tasks().snapshot().completions.size==1}}
        // Wait for the persisted mark to reach the UI. A completed checkbox must retain its toggle state even when disabled.
        compose.waitUntil(10000){compose.onAllNodes(hasTestTag("intraday-check-480") and isOn()).fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag("intraday-check-480").assertIsOn().assertIsNotEnabled()
        compose.onNodeWithTag("main-list").performScrollToNode(hasTestTag("intraday-progress"))
        compose.onNodeWithTag("intraday-progress").assertTextContains("Сегодня · 1 из 3 выполнено")
        compose.onNodeWithTag("main-list").performScrollToNode(hasTestTag("intraday-check-840"))
        compose.waitUntil(10000){compose.onAllNodes(hasTestTag("intraday-check-840") and isEnabled()).fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag("intraday-check-840").assertIsOff().assertIsEnabled()
        compose.onNodeWithTag("main-list").performScrollToNode(hasTestTag("intraday-check-1200"))
        compose.onNodeWithTag("intraday-check-1200").assertIsOff()
        assertEquals(task.id,runBlocking{db.tasks().snapshot().completions.single().taskId})
        assertEquals(480,runBlocking{db.tasks().snapshot().completions.single().scheduledMinute})
    }

    @Test fun flexibleGoalKeepsOneTaskAndUsesIndependentProgress(){
        compose.onNodeWithText("Пропустить").performClick()
        clickAdd("main-add-task")
        compose.onNodeWithTag("task-title").performTextInput("Три тренировки")
        compose.onNodeWithTag("task-next").performClick()
        compose.onNodeWithTag("task-editor-list").performScrollToNode(hasTestTag("task-preset-goal"))
        compose.onNodeWithTag("task-preset-goal").performClick()
        compose.onNodeWithTag("task-editor-list").performScrollToNode(hasTestTag("goal-target"))
        compose.onNodeWithTag("goal-target").performTextReplacement("0")
        compose.onNodeWithTag("task-save").assertIsNotEnabled()
        compose.onNodeWithTag("task-validation-message").assertTextContains("Укажи количество от 1 до 1000000")
        compose.onNodeWithTag("goal-target").performTextReplacement("3")
        compose.onNodeWithTag("task-editor-list").performScrollToNode(hasTestTag("goal-period-WEEK"))
        compose.onNodeWithTag("goal-period-WEEK").assertIsSelected()
        compose.onNodeWithTag("task-save").assertIsEnabled().performClick()
        compose.waitUntil(10000){runBlocking{db.tasks().snapshot().tasks.size==1}}
        compose.onNodeWithTag("main-list").performScrollToNode(hasTestTag("goal-add-one"))
        compose.onNodeWithTag("goal-add-one").assertIsDisplayed().performClick()
        compose.waitUntil(10000){runBlocking{db.tasks().snapshot().completions.singleOrNull()?.goalAmount==1}}
        compose.waitUntil(10000){compose.onAllNodes(hasTestTag("goal-progress") and hasText("1 из 3 раз")).fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithTag("goal-progress").assertTextContains("1 из 3 раз")
        assertEquals(1,runBlocking{db.tasks().snapshot().tasks.size})
        compose.onNodeWithTag("main-list").performScrollToNode(hasTestTag("day-view-1"))
        compose.onNodeWithTag("day-view-1").performClick()
        compose.onNodeWithText("План на завтра").assertExists()
        compose.onNodeWithTag("main-list").performScrollToNode(hasTestTag("day-view--1"))
        compose.onNodeWithTag("day-view--1").performClick()
        compose.onNodeWithText("Записи за день").assertExists()
        assertEquals(1,runBlocking{db.tasks().snapshot().completions.size})
    }

    @Test fun customCategoryCanBeRemovedWithoutDeletingItsTask(){
        compose.onNodeWithText("Пропустить").performClick()
        val day=java.time.LocalDate.now().toString()
        val t=ru.epbloger.zaranee.data.Task(title="Моё дело",mode="RELATIVE",anchor=day,interval=7,unit="DAY",due=day,category="Моя категория")
        runBlocking{db.tasks().insert(t)}
        compose.onNodeWithTag("main-menu").performClick()
        compose.onNodeWithTag("side-menu").performScrollToNode(hasTestTag("drawer-9"))
        compose.onNodeWithTag("drawer-9").performClick()
        compose.onNodeWithTag("main-list").performScrollToNode(hasTestTag("manage-categories"))
        compose.onNodeWithTag("manage-categories").performClick()
        compose.onNodeWithTag("main-list").performScrollToNode(hasTestTag("category-delete-Моя категория"))
        compose.onNodeWithTag("category-delete-Моя категория").performClick()
        compose.onNodeWithTag("category-confirm").assertIsEnabled().performClick()
        compose.waitUntil(10000){runBlocking{db.tasks().get(t.id)?.category=="Без категории"}}
        assertEquals(t.copy(category="Без категории",revision=1),runBlocking{db.tasks().get(t.id)})
    }

}
