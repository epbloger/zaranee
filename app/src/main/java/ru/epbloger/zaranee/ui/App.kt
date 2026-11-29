package ru.epbloger.zaranee.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import java.time.YearMonth
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.os.Build
import ru.epbloger.zaranee.notifications.Reminders
import ru.epbloger.zaranee.backup.BackupReminderStore
import ru.epbloger.zaranee.backup.rememberBackupReminder
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import ru.epbloger.zaranee.data.*
import ru.epbloger.zaranee.domain.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val fmt=DateTimeFormatter.ofPattern("d MMMM yyyy",Locale.forLanguageTag("ru"))
private fun label(date:String?):String= date?.let{LocalDate.parse(it).format(fmt)} ?: "Без срока"
private fun status(t:Task,today:LocalDate):String = when {
    t.paused -> "На паузе"
    t.closed -> "Завершено"
    t.due!=null -> TaskTiming.dueText(LocalDate.parse(t.due),today){it.format(fmt)}
    t.counterStep!=null -> "По показаниям счётчика"
    else -> "Без срока"
}
@OptIn(ExperimentalMaterial3Api::class,ExperimentalLayoutApi::class)
@Composable fun ZaraneeApp(dao:TaskDao,onLockChanged:()->Unit={},onDataChanged:()->Unit={},showAds:Boolean=false,incomingText:String?=null,onIncomingConsumed:()->Unit={},onVoice:(()->Unit)?=null,onNotificationAccessRequest:(()->Unit)?=null,notificationPermissionVersion:Int=0){
    ZaraneeTheme{
        val backupSession:ru.epbloger.zaranee.backup.BackupSession=androidx.lifecycle.viewmodel.compose.viewModel()
        val backupBusy=backupSession.busy
        val tasks by remember(dao){dao.observe()}.collectAsStateWithLifecycle(initialValue=emptyList())
        val trash by remember(dao){dao.trash()}.collectAsStateWithLifecycle(initialValue=emptyList())
        val history by remember(dao){dao.history()}.collectAsStateWithLifecycle(initialValue=emptyList())
        val assets by remember(dao){dao.assets()}.collectAsStateWithLifecycle(initialValue=emptyList())
        val personalTemplates by remember(dao){dao.observePersonalTemplates()}.collectAsStateWithLifecycle(initialValue=emptyList())
        val usedCategories by remember(dao){dao.usedCategories()}.collectAsStateWithLifecycle(initialValue=emptyList())
        val managedCategories=remember(usedCategories,personalTemplates){
            (usedCategories+personalTemplates.map{it.validatedSeed().category}).filter{it.isNotBlank()&&it!="Без категории"}.distinct().sortedWith(compareBy<String>{TaskSearchIndex.normalize(it)}.thenBy{it})
        }
        var newAssetId by rememberSaveable{mutableStateOf<String?>(null)}
        var templateId by rememberSaveable{mutableStateOf<String?>(null)}
        var addingTemplates by remember{mutableStateOf(false)}
        var detailRevision by rememberSaveable{mutableLongStateOf(-1L)}
        var freeTime by rememberSaveable{mutableStateOf(false)}
        var skipId by rememberSaveable{mutableStateOf<String?>(null)}
        var detailsId by rememberSaveable{mutableStateOf<String?>(null)}
        var planDialog by rememberSaveable{mutableStateOf(false)}
        var confirmChecklistId by rememberSaveable{mutableStateOf<String?>(null)}
        var historyId by rememberSaveable{mutableStateOf<String?>(null)}
        var undoHistoryId by rememberSaveable{mutableStateOf<String?>(null)}
        var copyId by rememberSaveable{mutableStateOf<String?>(null)}
        var copyRevision by rememberSaveable{mutableLongStateOf(-1L)}
        var copyEpoch by rememberSaveable{mutableLongStateOf(-1L)}
        var copying by remember{mutableStateOf(false)}
        var undoHistoryEpoch by rememberSaveable{mutableLongStateOf(-1L)}
        val drawerState=rememberDrawerState(DrawerValue.Closed)
        val more=drawerState.isOpen||drawerState.targetValue==DrawerValue.Open
        val contextTips=remember{contextTipKeys()}
        val context=LocalContext.current
        val templates=remember{TemplateCatalog.load(context)}
        val completedHistory=remember(history){history.filter{!it.skipped&&it.goalAmount==null}}
        val lastByTask=remember(history){TaskTiming.latestByTask(history.filter{it.goalAmount==null},Completion::taskId,Completion::completed,Completion::skipped)}
        LaunchedEffect(tasks,assets){kotlinx.coroutines.delay(200);onDataChanged()}
        val prefs=remember{context.getSharedPreferences("tutorial",0)}
        var guide by rememberSaveable{mutableIntStateOf(if(prefs.getBoolean("done",false)) -1 else prefs.getInt("step",0).coerceIn(0,7))}
        fun changeGuide(step:Int){guide=step;prefs.edit().putInt("step",step).putBoolean("done",step<0).apply()}
        var reminderDialog by rememberSaveable{mutableStateOf(false)}
        var permissionRefresh by remember{mutableIntStateOf(0)}
        val permissionLauncher=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){Reminders.schedule(context);permissionRefresh++}
        var tab by rememberSaveable{mutableIntStateOf(0)}
        val mainNotificationAccess=remember(notificationPermissionVersion,permissionRefresh){Reminders.access(context)}
        var editor by rememberSaveable{mutableStateOf(false)}
        var incomingDraft by rememberSaveable{mutableStateOf<String?>(null)}
        var incomingConfirm by rememberSaveable{mutableStateOf(false)}
        var editId by rememberSaveable{mutableStateOf<String?>(null)}
        var query by rememberSaveable{mutableStateOf("")}
        var planningExpanded by rememberSaveable{mutableStateOf(false)}
        var filter by rememberSaveable{mutableStateOf("Все")}
        var dayView by rememberSaveable{mutableIntStateOf(0)}
        var categoryFilter by rememberSaveable{mutableStateOf<String?>(null)}
        var bulkOpen by remember{mutableStateOf(false)}
        var bulkBusy by remember{mutableStateOf(false)}
        var bulkEpoch by remember{mutableLongStateOf(-1L)}
        var deleteId by rememberSaveable{mutableStateOf<String?>(null)}
        var deleteRevision by rememberSaveable{mutableLongStateOf(-1L)}
        var deleteEpoch by rememberSaveable{mutableLongStateOf(-1L)}
        var skipEpoch by rememberSaveable{mutableLongStateOf(-1L)}
        var detailEpoch by rememberSaveable{mutableLongStateOf(-1L)}
        var checklistEpoch by rememberSaveable{mutableLongStateOf(-1L)}
        var planEpoch by rememberSaveable{mutableLongStateOf(-1L)}
        var moveRevision by rememberSaveable{mutableLongStateOf(-1L)}
        var moveEpoch by rememberSaveable{mutableLongStateOf(-1L)}
        var skipRevision by rememberSaveable{mutableLongStateOf(-1L)}
        var checklistRevision by rememberSaveable{mutableLongStateOf(-1L)}
        var savingTask by remember{mutableStateOf(false)}
        var taskSaveError by rememberSaveable{mutableStateOf<String?>(null)}
        LaunchedEffect(editor){if(!editor)taskSaveError=null}
        var editEpoch by rememberSaveable{mutableLongStateOf(-1L)}
        var moveId by rememberSaveable{mutableStateOf<String?>(null)}
        var today by remember{mutableStateOf(LocalDate.now())}
        val backupReminder=rememberBackupReminder(context)
        val hasBackupData=tasks.isNotEmpty()||trash.isNotEmpty()||assets.isNotEmpty()||history.isNotEmpty()||personalTemplates.isNotEmpty()
        LaunchedEffect(today,hasBackupData,backupReminder.firstSeen,backupBusy){if(hasBackupData&&!backupBusy)BackupReminderStore.observeData(context,today)}
        LaunchedEffect(Unit){while(true){today=LocalDate.now();kotlinx.coroutines.delay(30_000)}}
        LaunchedEffect(today,backupBusy,guide){if(!backupBusy&&guide<0){try{Reminders.withDataLock{dao.rolloverIntraday(today)}}catch(e:kotlinx.coroutines.CancellationException){throw e}catch(_:Exception){}}}
        val assetsById=remember(assets){assets.associateBy{it.id}}
        val tasksById=remember(tasks){tasks.associateBy{it.id}}
        val pinnedTasks=TaskPinStore.rememberPins(context)
        val todayIntradayMarks=remember(history,today){history.filter{it.scheduledMinute!=null&&it.scheduled==today.toString()}.groupBy{it.taskId}}
        val activeGoalMarks=remember(history,today){history.filter{it.goalAmount!=null&&it.scheduled?.let{d->d>=today.toString()}==true}.groupBy{it.taskId}}
        val searchIndex=remember(tasks,assetsById,today,pinnedTasks,todayIntradayMarks,activeGoalMarks){TaskSearchIndex(tasks.map{t->SearchTask(t.id,t.title,t.category,t.notes,when{t.goalTarget!=null->goalDisplayDate(t,today,activeGoalMarks[t.id].orEmpty());t.intradayTimes!=null->intradayDisplayDate(t,today,todayIntradayMarks[t.id].orEmpty());else->t.due},t.priority,t.closed,t.paused,counterDue(t,t.assetId?.let{assetsById[it]}))},today.toString(),pinnedTasks)}
        val visible=remember(searchIndex,query,filter,categoryFilter,tasksById){searchIndex.find(query,filter,categoryFilter).mapNotNull{tasksById[it]}}
        val listStates=List(11){index->key(index){rememberLazyListState()}}
        val listState=listStates[tab.coerceIn(0,listStates.lastIndex)]
        val scope=rememberCoroutineScope()
        val snack=remember{SnackbarHostState()}
        fun drawerAction(action:()->Unit){scope.launch{drawerState.close();action()}}
        val incomingAvailable=incomingText!=null&&guide<0&&tab==0&&!backupBusy&&!editor&&!bulkOpen&&!reminderDialog&&!more&&!planDialog&&!freeTime&&deleteId==null&&moveId==null&&skipId==null&&detailsId==null&&confirmChecklistId==null&&copyId==null&&undoHistoryId==null
        // Never place the external-text confirmation over an editor or settings/restore dialog.
        LaunchedEffect(incomingAvailable,incomingText){if(incomingAvailable)incomingConfirm=true}
        if(incomingConfirm&&incomingAvailable)AlertDialog(onDismissRequest={incomingConfirm=false;onIncomingConsumed()},title={Text("Добавить полученный текст?")},text={Text(SharedTaskInput.title(requireNotNull(incomingText)))},confirmButton={Button(onClick={incomingDraft=incomingText;incomingConfirm=false;onIncomingConsumed();editId=null;newAssetId=null;templateId=null;editEpoch=Reminders.epoch(context);tab=0;editor=true},modifier=Modifier.heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Открыть дело")}},dismissButton={TextButton(onClick={incomingConfirm=false;onIncomingConsumed()}){Text("Отмена")}})
        BackHandler(enabled=!backupBusy&&!more&&guide<0&&tab!=0&&!editor&&deleteId==null&&moveId==null&&detailsId==null&&skipId==null&&confirmChecklistId==null&&!planDialog&&!freeTime&&!reminderDialog&&undoHistoryId==null&&copyId==null){tab=if(tab==11)9 else 0}
        BackHandler(enabled=more&&!backupBusy){scope.launch{drawerState.close()}}
        BackHandler(enabled=backupBusy){}
        fun runAction(action:suspend ()->Unit){scope.launch{try{action()}catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){snack.showSnackbar("Не удалось сохранить изменения. Попробуй ещё раз.")}}}
        suspend fun undoCompletion(id:String,epoch:Long):Boolean=Reminders.withDataLock{
            Reminders.epoch(context)==epoch&&dao.undo(id)
        }
        fun finishTask(t:Task,allowIncomplete:Boolean=false,epoch:Long=Reminders.epoch(context)){
            runAction{
                val id=Reminders.withDataLock{if(Reminders.epoch(context)==epoch)dao.complete(t.id,t.revision,today,allowIncomplete=allowIncomplete)else null}
                if(id==null)snack.showSnackbar("Дело уже изменилось. Попробуй ещё раз.")
                else if(snack.showSnackbar(if(t.followUpTitle!=null)"Выполнено. Следующее дело добавлено." else "Выполнено",actionLabel="Отменить",duration=SnackbarDuration.Long)==SnackbarResult.ActionPerformed&&!undoCompletion(id,epoch))snack.showSnackbar("Дело уже изменено. Отмена недоступна.")
            }
        }
        var pendingSpecial by remember{mutableStateOf<Map<String,String?>>(emptyMap())}
        LaunchedEffect(backupBusy){if(backupBusy)pendingSpecial=emptyMap()}
        LaunchedEffect(history,pendingSpecial){
            if(pendingSpecial.isNotEmpty()){
                val confirmed=history.asSequence().map{it.id}.toHashSet()
                val remaining=pendingSpecial.filterValues{it==null||it !in confirmed}
                if(remaining!=pendingSpecial)pendingSpecial=remaining
            }
        }
        fun specialWrite(t:Task,success:String,write:suspend ()->String?){
            if(pendingSpecial.containsKey(t.id))return
            pendingSpecial=pendingSpecial+(t.id to null)
            val epoch=Reminders.epoch(context)
            scope.launch{
                val id=try{Reminders.withDataLock{if(Reminders.epoch(context)==epoch)write()else null}}
                catch(e:kotlinx.coroutines.CancellationException){pendingSpecial=pendingSpecial-t.id;throw e}
                catch(_:Exception){null}
                if(id==null){pendingSpecial=pendingSpecial-t.id;snack.showSnackbar("Дело изменилось или запись не сохранена. Попробуй снова.")}
                else{
                    if(Reminders.epoch(context)!=epoch){pendingSpecial=pendingSpecial-t.id;return@launch}
                    pendingSpecial=pendingSpecial+(t.id to id)
                    onDataChanged()
                    if(snack.showSnackbar(success,actionLabel="Отменить",duration=SnackbarDuration.Long)==SnackbarResult.ActionPerformed&&!undoCompletion(id,epoch))snack.showSnackbar("Дело уже изменено. Отмена недоступна.")
                }
            }
        }
        fun markDaily(t:Task,minute:Int,skipped:Boolean){
            val day=today
            specialWrite(t,if(skipped)"Пропущено" else "Выполнено"){dao.markIntraday(t.id,t.revision,day,minute,skipped)}
        }
        fun addGoal(t:Task,amount:Int){
            val day=today
            specialWrite(t,"Прогресс добавлен"){dao.addGoalProgress(t.id,t.revision,day,amount)}
        }
        if(guide>=0){Tutorial(guide,::changeGuide)}else{
        ModalNavigationDrawer(drawerState=drawerState,gesturesEnabled=more&&!backupBusy,drawerContent={
            ModalDrawerSheet(Modifier.widthIn(max=320.dp)){
                if(more)LazyColumn(Modifier.fillMaxHeight().testTag("side-menu"),contentPadding=PaddingValues(UiSpacing.screen),verticalArrangement=Arrangement.spacedBy(UiSpacing.tiny)){
                    item{Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(UiSpacing.normal)){
                        androidx.compose.foundation.Image(painter=androidx.compose.ui.res.painterResource(ru.epbloger.zaranee.R.drawable.ic_brand_logo),contentDescription=null,modifier=Modifier.size(UiSpacing.brand))
                        Column{Text("ЗАРАНЕЕ.",style=MaterialTheme.typography.titleLarge);Text("Всё важное — вовремя",style=MaterialTheme.typography.bodySmall)}
                    };HorizontalDivider(Modifier.padding(vertical=UiSpacing.small))}
                    val entries=listOf(Triple(4,"История",Icons.Default.History),Triple(5,"Корзина",Icons.Default.DeleteOutline),Triple(7,"Шаблоны",Icons.Default.ContentCopy),Triple(6,"Резервные копии",Icons.Default.Backup),Triple(9,"Настройки",Icons.Default.Settings),Triple(8,"Защита",Icons.Default.Lock),Triple(10,"О приложении",Icons.Default.Info))
                    items(entries,key={it.first}){(id,name,icon)->NavigationDrawerItem(label={Text(name)},selected=tab==id,onClick={drawerAction{if(id==4)historyId=null;tab=id}},icon={Icon(icon,null)},modifier=Modifier.heightIn(min=UiSpacing.touch).testTag("drawer-"+id))}
                    item{HorizontalDivider(Modifier.padding(vertical=UiSpacing.small))}
                    if(onVoice!=null)item{NavigationDrawerItem(label={Text("Добавить голосом")},selected=false,onClick={drawerAction{tab=0;onVoice()}},icon={Icon(Icons.Default.Mic,null)})}
                    item{NavigationDrawerItem(label={Text("Обучение")},selected=false,onClick={drawerAction{changeGuide(0)}},icon={Icon(Icons.Default.School,null)})}
                }
            }
        }){
        Scaffold(topBar={TopAppBar(title={Text("ЗАРАНЕЕ.")},navigationIcon={IconButton(enabled=!backupBusy,onClick={scope.launch{drawerState.open()}},modifier=Modifier.testTag("main-menu")){Icon(Icons.Default.Menu,"Меню")}},actions={IconButton(enabled=!backupBusy,onClick={reminderDialog=true},modifier=Modifier.testTag("main-reminders")){Icon(Icons.Default.Notifications,"Напоминания")}})},bottomBar={Column{
            // Reserve real layout space for the undo message and primary action. Neither may
            // intercept touches on list content, even at a large font scale or near the viewport edge.
            SnackbarHost(snack)
            if(tab==0&&!backupBusy)Surface(color=MaterialTheme.colorScheme.surface){
                Button(modifier=Modifier.fillMaxWidth().padding(horizontal=UiSpacing.screen,vertical=UiSpacing.small).heightIn(min=UiSpacing.touch).testTag("main-add-task").semantics{contentDescription="Добавить дело"},shape=UiSpacing.buttonShape,
                    onClick={dayView=0;editId=null;newAssetId=null;templateId=null;editEpoch=Reminders.epoch(context);editor=true}){
                    Icon(Icons.Default.Add,null);Spacer(Modifier.width(UiSpacing.small));Text("Добавить дело")
                }
            }
            if(showAds&&(tab==0||tab==3)&&!editor&&deleteId==null&&moveId==null&&skipId==null&&detailsId==null&&confirmChecklistId==null&&!planDialog&&!freeTime&&!reminderDialog&&!more&&copyId==null&&!bulkOpen)ru.epbloger.zaranee.ads.ZaraneeAdBanner();NavigationBar { listOf("Дела","Календарь","Вещи","Статистика").forEachIndexed{i,s->NavigationBarItem(selected=tab==i,enabled=!backupBusy,onClick={tab=i},modifier=Modifier.testTag("main-nav-"+i),icon={Icon(listOf(Icons.Default.Checklist,Icons.Default.Event,Icons.Default.Inventory2,Icons.Default.BarChart)[i],null)},label={Text(s)})} }}}){inset->
            LazyColumn(Modifier.fillMaxSize().padding(inset).testTag("main-list"),state=listState,contentPadding=PaddingValues(UiSpacing.screen),verticalArrangement=Arrangement.spacedBy(UiSpacing.normal)){
                if(tab in contextTips)item{ContextHint(tab)}
                when(tab){
                    10->{item{AboutPanel()}}
                    9->{item{SettingsPanel(onBackup={tab=6},onLock={tab=8},onReminders={reminderDialog=true},onTutorial={changeGuide(0)},onCategories={tab=11})}}
                    11->{item{Text("Категории",style=MaterialTheme.typography.headlineMedium);Text("Свои категории создавай при добавлении или редактировании дела. Здесь можно изменить название или удалить категорию без удаления дел.")}
                        if(managedCategories.isEmpty())item{Text("Пока нет используемых категорий.")}
                        items(managedCategories,key={it}){name->CategoryManagementRow(name,managedCategories,dao){if(categoryFilter==name)categoryFilter=null;onDataChanged()}}
                    }
                    8->{item{ru.epbloger.zaranee.security.LockSettingsPanel(onLockChanged)}}
                    7->{item{TemplatePanel(templates,onPick={templateId=it.id;editId=null;newAssetId=null;editEpoch=Reminders.epoch(context);editor=true},onBulk={selected->if(!addingTemplates){addingTemplates=true;val epoch=Reminders.epoch(context);runAction{try{Reminders.withDataLock{require(Reminders.epoch(context)==epoch);dao.insertMany(selected.map{it.toTask(today)})};tab=0;snack.showSnackbar("Дела добавлены")}finally{addingTemplates=false}}}},personalContent={
                        PersonalTemplatePanel(personalTemplates,enabled=!backupBusy,onUse={row->templateId="my:"+row.id;editId=null;newAssetId=null;editEpoch=Reminders.epoch(context);editor=true},onDelete={row,epoch->runAction{val removed=Reminders.withDataLock{Reminders.epoch(context)==epoch&&dao.deletePersonalTemplate(row.id)};snack.showSnackbar(if(removed)"Шаблон удалён. Дела не изменены." else "Шаблон уже изменился.")}})
                    })}}
                    6->{item{ru.epbloger.zaranee.backup.BackupPanel(dao,backupSession)}}
                    1->{item{CalendarPanel(tasks,assets,today,dao){id->editId=id;newAssetId=null;templateId=null;editEpoch=Reminders.epoch(context);editor=true}}}
                    2->{item{AssetsPanel(assets,tasks,dao,today,onNewTask={id->newAssetId=id;editId=null;templateId=null;editEpoch=Reminders.epoch(context);editor=true},onTask={id->editId=id;newAssetId=null;templateId=null;editEpoch=Reminders.epoch(context);editor=true})}}
                    0->{
                        item{Text("Мои дела",style=MaterialTheme.typography.headlineMedium);Text(today.plusDays(dayView.toLong()).format(fmt),color=MaterialTheme.colorScheme.onSurfaceVariant);DaySwitch(dayView){dayView=it}}
                        if(dayView!=0)item{DayPreview(tasks,history,today,today.plusDays(dayView.toLong()))}
                        else{
                        item{
                            val late=searchIndex.overdueCount
                            val soon=searchIndex.soonCount
                            val due=searchIndex.dueCount;val done=completedHistory.count{it.completed==today.toString()}
                            ElevatedCard{Column(Modifier.fillMaxWidth().padding(UiSpacing.card),verticalArrangement=Arrangement.spacedBy(UiSpacing.small)){
                                Text("Ближайшие дела",style=MaterialTheme.typography.titleLarge)
                                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(UiSpacing.small)){
                                    DeadlineTile("Требуют внимания",due,MaterialTheme.colorScheme.errorContainer,MaterialTheme.colorScheme.onErrorContainer,Modifier.weight(1f)){filter="Сегодня"}
                                    DeadlineTile("В течение 7 дней",soon,MaterialTheme.colorScheme.tertiaryContainer,MaterialTheme.colorScheme.onTertiaryContainer,Modifier.weight(1f)){filter="Скоро"}
                                }
                                Text("Просрочено: $late  ·  Выполнено сегодня: $done",style=MaterialTheme.typography.bodySmall)
                            }}
                        }
                        if(onNotificationAccessRequest!=null&&!mainNotificationAccess.appEnabled)item{OutlinedCard{Column(Modifier.fillMaxWidth().padding(UiSpacing.card),verticalArrangement=Arrangement.spacedBy(UiSpacing.small)){
                            Text("Включи уведомления",style=MaterialTheme.typography.titleMedium)
                            Text("Чтобы не пропускать сроки, разреши напоминания.",style=MaterialTheme.typography.bodySmall)
                            Button(onClick=onNotificationAccessRequest,modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Разрешить уведомления")}
                        }}}
                        if(incomingText!=null&&!incomingConfirm&&!editor)item{TextButton(onClick={incomingConfirm=true}){Text("Открыть полученный текст")}}
                        if(backupReminder.due(today,hasBackupData))item{
                            OutlinedCard{Column(Modifier.fillMaxWidth().padding(UiSpacing.card),verticalArrangement=Arrangement.spacedBy(UiSpacing.tiny)){
                                Text("Пора сохранить резервную копию",style=MaterialTheme.typography.titleSmall)
                                Text("Сохрани дела и историю на случай потери телефона.",style=MaterialTheme.typography.bodySmall)
                                FlowRow(horizontalArrangement=Arrangement.spacedBy(UiSpacing.small)){
                                    TextButton(onClick={tab=6}){Text("Создать копию")}
                                    TextButton(onClick={BackupReminderStore.postpone(context,today)}){Text("Через неделю")}
                                }
                            }}
                        }
                        item{
                            OutlinedButton(onClick={planningExpanded=!planningExpanded},modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){
                                Icon(Icons.Default.EventNote,null);Spacer(Modifier.width(UiSpacing.small));Text("Планирование и шаблоны",Modifier.weight(1f));Icon(if(planningExpanded)Icons.Default.ExpandLess else Icons.Default.ExpandMore,null)
                            }
                            if(planningExpanded)Column(Modifier.fillMaxWidth().padding(top=UiSpacing.small),verticalArrangement=Arrangement.spacedBy(UiSpacing.small)){
                                FilledTonalButton(onClick={tab=7},modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Шаблоны")}
                                FilledTonalButton(onClick={freeTime=true},modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Есть время")}
                                FilledTonalButton(onClick={planEpoch=Reminders.epoch(context);planDialog=true},modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch).semantics{contentDescription="Распределить дела на неделю"},shape=UiSpacing.buttonShape){Text("План недели")}
                            }
                        }
                        item{OutlinedTextField(query,{query=it.take(200)},label={Text("Поиск дел")},leadingIcon={Icon(Icons.Default.Search,null)},modifier=Modifier.fillMaxWidth(),singleLine=true)}
                        item{FlowRow(horizontalArrangement=Arrangement.spacedBy(UiSpacing.small)){listOf("Все","Сегодня","Скоро","Просрочено","Готово","Пауза").forEach{v->FilterChip(selected=filter==v,onClick={filter=v},label={Text(if(v=="Сегодня")"К выполнению" else v)})}}}
                        if(searchIndex.categories.size>1||categoryFilter!=null)item{CategoryFilterSelector(searchIndex.categories,categoryFilter){categoryFilter=it}}
                        if(visible.count{!it.specialSchedule()}>=2&&filter!="Готово"&&filter!="Пауза")item{TextButton(enabled=!backupBusy&&!bulkBusy,onClick={bulkEpoch=Reminders.epoch(context);bulkOpen=true},modifier=Modifier.fillMaxWidth().testTag("batch-open")){Text("Выбрать несколько дел")}}
                        if(visible.isEmpty())item{
                            Text(if(tasks.isEmpty())"Добавь первое дело — например, замену фильтра." else "Здесь пока нет дел.")
                            if(query.isNotBlank()||categoryFilter!=null||filter!="Все")TextButton(onClick={query="";categoryFilter=null;filter="Все"}){Text("Сбросить фильтры")}
                        }
                        items(visible,key={it.id}){t->TaskCard(t,today,goalMarks=activeGoalMarks[t.id].orEmpty(),specialBusy=t.id in pendingSpecial,onGoalAdd=if(t.id in pendingSpecial)null else {{amount->addGoal(t,amount)}},intradayMarks=todayIntradayMarks[t.id].orEmpty(),onIntradayMark=if(t.id in pendingSpecial)null else {{minute,skipped->markDaily(t,minute,skipped)}},asset=t.assetId?.let{assetsById[it]},lastCompleted=lastByTask[t.id],pinned=t.id in pinnedTasks,onPin={TaskPinStore.toggle(context,t.id)},onDone={if(t.checklistComplete())finishTask(t)else {checklistRevision=t.revision;checklistEpoch=Reminders.epoch(context);confirmChecklistId=t.id}},onToggleStep={index->val epoch=Reminders.epoch(context);runAction{val ok=Reminders.withDataLock{Reminders.epoch(context)==epoch&&dao.toggleStep(t.id,t.revision,index)};if(!ok)snack.showSnackbar("Дело уже изменилось.")}},onMove={moveRevision=t.revision;moveEpoch=Reminders.epoch(context);moveId=t.id},onEdit={editId=t.id;newAssetId=null;templateId=null;editEpoch=Reminders.epoch(context);editor=true},onCopy={if(!copying){copyId=t.id;copyRevision=t.revision;copyEpoch=Reminders.epoch(context)}},onSaveTemplate={val epoch=Reminders.epoch(context);runAction{val saved=Reminders.withDataLock{Reminders.epoch(context)==epoch&&dao.savePersonalTemplate(t.id,t.revision)};snack.showSnackbar(if(saved)"Сохранено в «Мои шаблоны»" else "Шаблон не сохранён: дело изменилось или достигнут лимит 200.")}},onDelete={deleteRevision=t.revision;deleteEpoch=Reminders.epoch(context);deleteId=t.id},onDetails=if(!t.specialSchedule()&&!t.closed&&!t.paused){{detailRevision=t.revision;detailEpoch=Reminders.epoch(context);detailsId=t.id}}else null,onHistory={historyId=t.id;tab=4},onPause={val epoch=Reminders.epoch(context);runAction{val ok=Reminders.withDataLock{Reminders.epoch(context)==epoch&&dao.setPaused(t.id,t.revision,!t.paused)};if(!ok)snack.showSnackbar("Дело уже изменилось.")}},onSkip=if(!t.specialSchedule()&&t.due!=null&&t.counterStep==null&&!t.closed&&!t.paused){{skipRevision=t.revision;skipEpoch=Reminders.epoch(context);skipId=t.id}}else null)}
                        }
                    }
                    4->{item{Text("История",style=MaterialTheme.typography.headlineMedium);if(historyId!=null)TextButton(onClick={historyId=null}){Text("Показать всю историю")}};val shown=history.filter{historyId==null||it.taskId==historyId};if(historyId!=null)item{TaskActivitySummary(tasksById[historyId]?.title,shown,today)};item{HistoryExport(dao,historyId,shown.isNotEmpty())};if(shown.isEmpty())item{Text("Здесь появятся выполненные дела.")};items(shown,key={it.id}){c->
                        HistoryCard(c,c.assetId?.let{assetsById[it]},onUndo=if(tasksById[c.taskId]?.canUndoWithFollowUp(c,c.createdFollowUpId?.let{tasksById[it]})==true){{undoHistoryEpoch=Reminders.epoch(context);undoHistoryId=c.id}}else null)
                    }}
                    3->{item{StatisticsPanel(history,assets,today,tasks)}}
                    5->{item{Text("Корзина",style=MaterialTheme.typography.headlineMedium);Text("Верни дело или удали его и его историю окончательно. Остальные данные не изменятся.")}
                        if(trash.isEmpty())item{Text("Корзина пуста.")}
                        items(trash,key={it.id}){t->TrashTaskRow(t,dao,onChanged=onDataChanged)}
                    }
                }
            }
        }
        }
        if(bulkOpen)BatchTaskDialog(visible.filter{!it.specialSchedule()},today,bulkBusy,onClose={bulkOpen=false},onApply={refs,action,target->
            if(!bulkBusy){
                bulkBusy=true
                val epoch=bulkEpoch
                scope.launch{
                    val receipt=try{
                        Reminders.withDataLock{
                            require(Reminders.epoch(context)==epoch)
                            dao.applyBatch(refs,action,target)
                        }
                    }catch(e:kotlinx.coroutines.CancellationException){throw e}catch(_:Exception){null}finally{bulkBusy=false;bulkOpen=false}
                    if(receipt==null)snack.showSnackbar("Ничего не изменено. Проверь выбранные дела.")
                    else{
                        runCatching{Reminders.refresh(context)}
                        val message=if(action==BatchAction.COMPLETE)"Выполнено дел: " else "Перенесено дел: "
                        if(snack.showSnackbar(message+refs.size,actionLabel="Отменить",duration=SnackbarDuration.Long)==SnackbarResult.ActionPerformed){
                            val undone=try{Reminders.withDataLock{require(Reminders.epoch(context)==epoch);dao.undoBatch(receipt)};true}
                                catch(e:kotlinx.coroutines.CancellationException){throw e}catch(_:Exception){false}
                            if(undone){runCatching{Reminders.refresh(context)};snack.showSnackbar("Все изменения отменены.")}
                            else snack.showSnackbar("Дела уже изменились. Ничего не отменено.")
                        }
                    }
                }
            }
        })
        val editing=tasks.firstOrNull{it.id==editId}
        val template=remember(templateId,personalTemplates,today){if(templateId?.startsWith("my:")==true)personalTemplates.firstOrNull{it.id==templateId?.removePrefix("my:")}?.toDraft(today) else templates.firstOrNull{it.id==templateId}?.toTask(today)}
        if(editor && (editId==null || editing!=null) && (templateId==null || template!=null))key(editId,templateId){TaskEditor(initial=editing?:template,creating=editing==null,assets=assets,categories=managedCategories,defaultAssetId=newAssetId,saving=savingTask,prefill=incomingDraft,saveError=taskSaveError,onClose={editor=false;incomingDraft=null;taskSaveError=null},onSave={t->if(!savingTask){savingTask=true;taskSaveError=null;scope.launch{try{val saved=Reminders.withDataLock{
                    if(Reminders.epoch(context)!=editEpoch)false
                    else if(editing==null){dao.insert(t);true}else dao.edit(t,t.revision)
                };if(!saved){taskSaveError="Данные изменились. Закрой редактор и открой дело заново.";return@launch};editor=false;incomingDraft=null;scope.launch{onDataChanged();snack.showSnackbar("Дело сохранено")}}catch(e:kotlinx.coroutines.CancellationException){throw e}catch(_:Exception){taskSaveError="Не удалось сохранить дело. Проверь настройки и попробуй ещё раз."}finally{savingTask=false}}}})}
        val deleting=tasks.firstOrNull{it.id==deleteId}
        if(deleting!=null)AlertDialog(onDismissRequest={deleteId=null},title={Text("Переместить в корзину?")},text={Text("«${deleting.title}». История сохранится, дело можно восстановить.")},confirmButton={Button(onClick={val epoch=deleteEpoch;val revision=deleteRevision;deleteId=null;runAction{val ok=Reminders.withDataLock{Reminders.epoch(context)==epoch&&dao.setDeleted(deleting.id,revision,true)};if(!ok)snack.showSnackbar("Дело уже изменилось. Попробуй ещё раз.")}},colors=ButtonDefaults.buttonColors(containerColor=MaterialTheme.colorScheme.error,contentColor=MaterialTheme.colorScheme.onError),modifier=Modifier.heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Удалить")}},dismissButton={TextButton(onClick={deleteId=null}){Text("Отмена")}})
        val moving=tasks.firstOrNull{it.id==moveId}
        if(moving!=null)key(moving.id){
            MoveDateDialog(moving,today,onClose={moveId=null},onSave={date->
                val revision=moveRevision
                val epoch=moveEpoch
                moveId=null
                runAction{
                    val receipt=Reminders.withDataLock{
                        if(Reminders.epoch(context)==epoch)dao.moveWithUndo(moving.id,revision,date) else null
                    }
                    if(receipt==null)snack.showSnackbar("Дело уже изменилось. Открой его заново.")
                    else if(snack.showSnackbar("Срок изменён",actionLabel="Отменить",duration=SnackbarDuration.Long)==SnackbarResult.ActionPerformed){
                        val undone=Reminders.withDataLock{
                            Reminders.epoch(context)==epoch&&dao.undoMove(receipt)
                        }
                        if(!undone)snack.showSnackbar("Дело уже изменено. Отмена недоступна.")
                        else snack.showSnackbar("Прежний срок восстановлен.")
                    }
                }
            })
        }
        if(copyId!=null){
            val task=copyId?.let{tasksById[it]}
            val canCopy=task!=null&&task.revision==copyRevision&&copyEpoch==Reminders.epoch(context)
            val message=if(!canCopy)"Дело уже изменилось. Открой его заново."
                else if(task?.closed==true)"Будет создано отдельное дело на сегодня. История и отметки чек-листа не копируются."
                else if(task?.counterStep!=null)"Скопируются настройки и ближайший срок. Отсчёт счётчика начнётся с текущего показания. История и отметки чек-листа не копируются."
                else "Скопируются настройки и ближайший срок. История и отметки чек-листа не копируются. Копия будет активна."
            AlertDialog(onDismissRequest={if(!copying)copyId=null},title={Text("Создать копию дела?")},text={Text(message)},confirmButton={
                if(canCopy&&task!=null)Button(enabled=!copying,modifier=(Modifier.testTag("task-copy-confirm")).heightIn(min=UiSpacing.touch),onClick={
                    if(!copying){
                        val revision=copyRevision;val epoch=copyEpoch
                        copying=true
                        copyId=null
                        runAction{
                            try{
                                val result=Reminders.withDataLock{
                                    if(Reminders.epoch(context)==epoch)dao.duplicateTask(task.id,revision,LocalDate.now())else null
                                }
                                if(result==null)snack.showSnackbar("Дело уже изменилось. Попробуй ещё раз.")
                                else snack.showSnackbar("Копия создана.")
                            }finally{copying=false}
                        }
                    }
                },shape=UiSpacing.buttonShape){Text("Создать копию")}
                else TextButton(onClick={copyId=null}){Text("Понятно")}
            },dismissButton={TextButton(enabled=!copying,onClick={copyId=null}){Text("Отмена")}})
        }
        if(undoHistoryId!=null){
            val entry=history.firstOrNull{it.id==undoHistoryId}
            val canUndo=entry!=null&&tasksById[entry.taskId]?.canUndoWithFollowUp(entry,entry.createdFollowUpId?.let{tasksById[it]})==true&&undoHistoryEpoch==Reminders.epoch(context)
            AlertDialog(onDismissRequest={undoHistoryId=null},title={Text(if(entry?.skipped==true)"Отменить пропуск?" else "Отменить выполнение?")},text={Text(if(canUndo)if(entry?.createdFollowUpId!=null)"Прежний срок восстановится. Неизменённое следующее дело и запись о выполнении будут удалены." else "Прежний срок и состояние дела восстановятся. Эта запись будет удалена из истории." else "Дело уже изменилось. Эту запись нельзя безопасно отменить.")},confirmButton={
                if(canUndo&&entry!=null)Button(modifier=(Modifier.testTag("history-undo-confirm")).heightIn(min=UiSpacing.touch),onClick={
                    val epoch=undoHistoryEpoch
                    undoHistoryId=null
                    runAction{if(undoCompletion(entry.id,epoch))snack.showSnackbar("Прежнее состояние дела восстановлено.")else snack.showSnackbar("Дело уже изменено. Отмена недоступна.")}
                },shape=UiSpacing.buttonShape){Text("Подтвердить")}
                else TextButton(onClick={undoHistoryId=null}){Text("Понятно")}
            },dismissButton={TextButton(onClick={undoHistoryId=null}){Text("Назад")}})
        }
        val skipping=tasks.firstOrNull{it.id==skipId}
        if(skipping!=null)AlertDialog(onDismissRequest={skipId=null},title={Text("Пропустить выполнение?")},text={Text("Это дело не будет считаться выполненным. Следующий срок рассчитается по расписанию.")},confirmButton={Button(onClick={val epoch=skipEpoch;val revision=skipRevision;skipId=null;runAction{val id=Reminders.withDataLock{if(Reminders.epoch(context)==epoch)dao.skip(skipping.id,revision,today)else null};if(id==null)snack.showSnackbar("Дело уже изменилось. Попробуй ещё раз.")else if(snack.showSnackbar("Выполнение пропущено",actionLabel="Отменить",duration=SnackbarDuration.Long)==SnackbarResult.ActionPerformed&&!undoCompletion(id,epoch))snack.showSnackbar("Дело уже изменено. Отмена недоступна.")}},modifier=Modifier.heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Пропустить")}},dismissButton={TextButton(onClick={skipId=null}){Text("Отмена")}})
        val checklistTask=tasks.firstOrNull{it.id==confirmChecklistId}
        if(checklistTask!=null)AlertDialog(onDismissRequest={confirmChecklistId=null},title={Text("Выполнить всё дело?")},text={Text("В чек-листе остались неотмеченные пункты. Если всё уже сделано, можно завершить дело.")},confirmButton={Button(onClick={confirmChecklistId=null;if(checklistTask.revision==checklistRevision&&checklistEpoch==Reminders.epoch(context))finishTask(checklistTask,true,checklistEpoch)else runAction{snack.showSnackbar("Дело уже изменилось. Открой его заново.")}},modifier=Modifier.heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Выполнено всё")}},dismissButton={TextButton(onClick={confirmChecklistId=null}){Text("Назад")}})
        if(planDialog)PlanningDialog(tasks,today,onClose={planDialog=false},onApply={moves->val epoch=planEpoch;runAction{val applied=Reminders.withDataLock{Reminders.epoch(context)==epoch&&dao.applyPlan(moves,today)};if(applied){planDialog=false;onDataChanged();snack.showSnackbar("Расписание обновлено")}else snack.showSnackbar("Дела изменились. Проверь новый план.")}})
        val detailed=tasks.firstOrNull{it.id==detailsId}
        if(detailed!=null)CompletionEditor(detailed,today,lastByTask[detailed.id],onClose={detailsId=null},onSave={date,cost,minutes,note->val epoch=detailEpoch;val revision=detailRevision;runAction{val id=Reminders.withDataLock{if(Reminders.epoch(context)==epoch)dao.complete(detailed.id,revision,date,cost,minutes,note,allowIncomplete=true)else null};detailsId=null;if(id==null)snack.showSnackbar("Дело уже изменилось. Открой его заново.")else if(snack.showSnackbar("Выполнено",actionLabel="Отменить",duration=SnackbarDuration.Long)==SnackbarResult.ActionPerformed&&!undoCompletion(id,epoch))snack.showSnackbar("Дело уже изменено. Отмена недоступна.")}})
        if(freeTime)FreeTimeDialog(tasks.filter{!it.specialSchedule()},assets,today,onClose={freeTime=false},onTask={id->freeTime=false;editId=id;templateId=null;newAssetId=null;editEpoch=Reminders.epoch(context);editor=true})
        if(reminderDialog){
            var enabled by remember{mutableStateOf(Reminders.enabled(context))}
            var access by remember(permissionRefresh,notificationPermissionVersion){mutableStateOf(Reminders.access(context))}
            var testMessage by remember{mutableStateOf<String?>(null)}
            var exact by remember{mutableStateOf(Reminders.exactAllowed(context))}
            var dailyTime by rememberSaveable{mutableStateOf(Reminders.dailyMinute(context).let{String.format(Locale.ROOT,"%02d:%02d",it/60,it%60)})}
            val dailyParsed=ReminderPolicy.parseTime(dailyTime)
            var savedMinute by remember{mutableIntStateOf(Reminders.dailyMinute(context))}
            var savingTime by remember{mutableStateOf(false)}
            LifecycleResumeEffect(Unit){access=Reminders.access(context);exact=Reminders.exactAllowed(context);onPauseOrDispose{}}
            fun channelLabel(state:NotificationState)=when{
                !access.appEnabled->"Отключено"
                state==NotificationState.ENABLED->"Разрешено"
                state==NotificationState.BLOCKED->"Отключено в Android"
                else->"Канал ещё не создан"
            }
            val locked=ru.epbloger.zaranee.security.LockStore.enabled(context)
            var hideDetails by remember{mutableStateOf(Reminders.hideDetails(context))}
            AlertDialog(onDismissRequest={reminderDialog=false},title={Text("Напоминания")},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(UiSpacing.small)){
                Text("Ежедневная сводка и личные напоминания. Android может задерживать доставку из-за ограничений телефона.")
                Text(if(access.appEnabled)"Уведомления приложения разрешены" else "Уведомления приложения отключены",color=if(access.appEnabled)MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error)
                Text("Ежедневная сводка: "+channelLabel(access.daily),color=if(access.dailyAllowed)MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
                Text("Личные напоминания: "+channelLabel(access.personal),color=if(access.personalAllowed)MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
                Row(verticalAlignment=Alignment.CenterVertically){Text("Ежедневная сводка",Modifier.weight(1f));Switch(checked=enabled,onCheckedChange={enabled=it;scope.launch{Reminders.setEnabled(context,it)}})}
                if(enabled){
                    OutlinedTextField(dailyTime,{dailyTime=it.take(5)},enabled=!savingTime,label={Text("Время ежедневной сводки")},singleLine=true,isError=dailyParsed==null,supportingText={Text(if(dailyParsed==null)"Укажи время в формате ЧЧ:ММ, например 08:30." else "ЧЧ:ММ, например 08:30")},modifier=Modifier.fillMaxWidth().testTag("daily-reminder-time"))
                    Button(enabled=dailyParsed!=null&&dailyParsed!=savedMinute&&!savingTime,onClick={
                        val value=requireNotNull(dailyParsed)
                        savingTime=true
                        scope.launch{
                            try{Reminders.setDailyMinute(context,value);savedMinute=value}
                            catch(e:kotlinx.coroutines.CancellationException){throw e}catch(_:Exception){testMessage="Не удалось сохранить время."}
                            finally{savingTime=false}
                        }
                    },modifier=(Modifier.fillMaxWidth().testTag("daily-reminder-save")).heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Сохранить время")}
                }
                VacationPanel(today,onError={testMessage=it})
                if(!exact&&Build.VERSION.SDK_INT>=31){
                    Text("Для более точной доставки можно дать дополнительное разрешение Android. Обычные уведомления работают и без него.",style=MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick={if(!Reminders.requestExact(context))testMessage="Открой в настройках Android раздел «Будильники и напоминания»."},modifier=(Modifier.fillMaxWidth()).heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Повысить точность напоминаний")}
                }
                Row(verticalAlignment=Alignment.CenterVertically){Text(if(locked)"Названия скрыты защитой PIN" else "Скрывать названия в уведомлениях",Modifier.weight(1f));Switch(checked=hideDetails,enabled=!locked,onCheckedChange={hideDetails=it;scope.launch{Reminders.setHideDetails(context,it)}})}
                if(!access.appEnabled)Button(onClick={if(onNotificationAccessRequest!=null)onNotificationAccessRequest() else if(Build.VERSION.SDK_INT>=33&&context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)permissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)else Reminders.openSettings(context)},modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Разрешить уведомления")}
                OutlinedButton(onClick={Reminders.openSettings(context)},modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Настройки телефона")}
                OutlinedButton(enabled=access.canTest,modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape,onClick={
                    val current=Reminders.access(context)
                    access=current
                    val personal=current.personalAllowed
                    testMessage=if(current.canTest&&Reminders.test(context,personal))
                        "Тест отправлен в канал «"+(if(personal)"Личные напоминания" else "Ежедневная сводка")+"». Проверь шторку уведомлений."
                    else "Не удалось отправить тест. Проверь разрешения в настройках телефона."
                }){Text("Проверить уведомление")}
                testMessage?.let{Text(it,style=MaterialTheme.typography.bodySmall)}
                if(!access.dailyAllowed||!access.personalAllowed)Text("В настройках телефона можно включить каждый канал отдельно.",style=MaterialTheme.typography.bodySmall)
            }},confirmButton={TextButton(onClick={reminderDialog=false}){Text("Готово")}})
        }
        }
    }
}
@Composable private fun TaskCard(t:Task,today:LocalDate,asset:Asset?=null,lastCompleted:String?=null,onDone:()->Unit,onMove:()->Unit,onEdit:()->Unit,onDelete:()->Unit,onPause:(()->Unit)?=null,onSkip:(()->Unit)?=null,onDetails:(()->Unit)?=null,onHistory:(()->Unit)?=null,onToggleStep:((Int)->Unit)?=null,onCopy:(()->Unit)?=null,onSaveTemplate:(()->Unit)?=null,pinned:Boolean=false,onPin:(()->Unit)?=null,intradayMarks:List<Completion> = emptyList(),onIntradayMark:((Int,Boolean)->Unit)?=null,goalMarks:List<Completion> = emptyList(),onGoalAdd:((Int)->Unit)?=null,specialBusy:Boolean=false){
    val indicator=if(t.closed||t.paused||t.specialSchedule())null else TaskProgress.nearest(TaskProgress.date(lastCompleted?.let(LocalDate::parse),t.due?.let(LocalDate::parse),today),TaskProgress.counter(t.counterBase,t.counterStep,asset?.reading))
    val completeAction by rememberUpdatedState(onDone)
    val moveAction by rememberUpdatedState(onMove)
    val canSwipe=onHistory!=null&&!t.closed&&!t.paused&&!t.specialSchedule()
    val canMove=canSwipe&&!t.strictDeadline&&t.due!=null
    val swipe=if(canSwipe)Modifier.pointerInput(t.id,t.revision,canMove){
        var distance=0f
        detectHorizontalDragGestures(onDragStart={distance=0f},onDragCancel={distance=0f},onDragEnd={val threshold=96.dp.toPx();if(distance>=threshold)completeAction()else if(distance<=-threshold&&canMove)moveAction();distance=0f}){change,amount->change.consume();distance+=amount}
    }else Modifier
    Card(modifier=swipe.testTag("task-card-"+t.id),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){Column(Modifier.fillMaxWidth().padding(UiSpacing.card),verticalArrangement=Arrangement.spacedBy(UiSpacing.small)){
        if(pinned&&onPin!=null)AssistChip(onClick=onPin,label={Text("Закреплено")},leadingIcon={Icon(Icons.Default.PushPin,null)},modifier=Modifier.heightIn(min=UiSpacing.touch).testTag("task-pinned").semantics{contentDescription="Открепить дело"})
        else if(pinned)Text("Закреплено",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary)
        Text(t.title,style=MaterialTheme.typography.titleLarge);when{t.goalTarget!=null->GoalCard(t,today,goalMarks,onGoalAdd);t.intradayTimes!=null->IntradayCard(t,today,intradayMarks,onIntradayMark);else->TaskDeadline(t,today,asset)};Text(if(t.category=="Без категории")"${t.minutes} мин" else "${t.category} · ${t.minutes} мин",style=MaterialTheme.typography.bodySmall)
        if(specialBusy)Text("Сохраняем отметку…",style=MaterialTheme.typography.bodySmall)
        if(lastCompleted!=null)Text(TaskTiming.lastText(LocalDate.parse(lastCompleted),today){it.format(fmt)},modifier=Modifier.testTag("task-last-completed"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        if(asset!=null){Text(asset.title,style=MaterialTheme.typography.bodySmall);counterLabel(t,asset)?.let{Text(it,color=if(!t.closed&&!t.paused&&counterDue(t,asset))MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)}}
        indicator?.let{progress->
            val tint=when{
                progress.fraction>=1f->MaterialTheme.colorScheme.error
                progress.fraction>=0.8f->MaterialTheme.colorScheme.tertiary
                else->MaterialTheme.colorScheme.primary
            }
            Text(if(progress.basis==TaskProgress.Basis.COUNTER)"Интервал по счётчику" else "Интервал с прошлого выполнения",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            LinearProgressIndicator(progress={progress.fraction},modifier=Modifier.fillMaxWidth().testTag("task-interval-progress"),color=tint)
        }
        if(t.strictDeadline)Text("Строгий срок",color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.labelMedium)
        if(t.priority==2)Text("Высокий приоритет",style=MaterialTheme.typography.labelMedium)
        if(t.notes.isNotBlank())Text(t.notes,maxLines=2,style=MaterialTheme.typography.bodySmall)
        if(!t.closed&&t.followUpTitle!=null)Text("После выполнения: "+t.followUpTitle,style=MaterialTheme.typography.bodySmall,maxLines=2)
        if(t.steps().isNotEmpty()&&!t.closed&&!t.paused&&onToggleStep!=null){
            var showSteps by rememberSaveable{mutableStateOf(false)}
            TextButton(onClick={showSteps=!showSteps}){Text("Чек-лист · "+java.lang.Long.bitCount(t.checkedMask)+" из "+t.steps().size)}
            if(showSteps)t.steps().forEachIndexed{index,step->Row(verticalAlignment=Alignment.CenterVertically){Checkbox(checked=t.checkedMask and (1L shl index)!=0L,onCheckedChange={onToggleStep(index)});Text(step)}}
        }
        if(!t.specialSchedule()&&!t.closed&&!t.paused){Button(onClick=onDone,modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch).testTag("task-done"),shape=UiSpacing.buttonShape,colors=ButtonDefaults.buttonColors(containerColor=MaterialTheme.colorScheme.primary,contentColor=MaterialTheme.colorScheme.onPrimary)){Icon(Icons.Default.Check,null);Spacer(Modifier.width(UiSpacing.small));Text("Выполнено")}}
        var actions by remember{mutableStateOf(false)}
        if(!t.specialSchedule()&&!t.closed&&!t.paused&&!t.strictDeadline&&t.due!=null)FilledTonalButton(onClick=onMove,modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape,colors=ButtonDefaults.filledTonalButtonColors(containerColor=MaterialTheme.colorScheme.tertiaryContainer,contentColor=MaterialTheme.colorScheme.onTertiaryContainer)){Text("Перенести")}
            else if(t.paused&&onPause!=null)FilledTonalButton(onClick=onPause,modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Возобновить")}
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End){
            Box{
                TextButton(onClick={actions=true},modifier=Modifier.heightIn(min=UiSpacing.touch).semantics{contentDescription="Другие действия"}){Text("Действия");Spacer(Modifier.width(UiSpacing.tiny));Icon(Icons.Default.ExpandMore,null)}
                DropdownMenu(expanded=actions,onDismissRequest={actions=false}){
                    if(onDetails!=null)DropdownMenuItem(text={Text("Выполнить с деталями")},leadingIcon={Icon(Icons.Default.Check,null)},onClick={actions=false;onDetails()})
                    if(onHistory!=null)DropdownMenuItem(text={Text("История дела")},leadingIcon={Icon(Icons.Default.History,null)},onClick={actions=false;onHistory()})
                    DropdownMenuItem(text={Text("Редактировать")},leadingIcon={Icon(Icons.Default.Edit,null)},onClick={actions=false;onEdit()})
                    if(onPin!=null)DropdownMenuItem(text={Text(if(pinned)"Открепить" else "Закрепить")},leadingIcon={Icon(Icons.Default.PushPin,null)},onClick={actions=false;onPin()})
                    if(onCopy!=null)DropdownMenuItem(text={Text("Создать копию")},leadingIcon={Icon(Icons.Default.ContentCopy,null)},onClick={actions=false;onCopy()})
                    if(onSaveTemplate!=null)DropdownMenuItem(text={Text("Сохранить как шаблон")},onClick={actions=false;onSaveTemplate()})
                    if(!t.closed&&!t.paused&&onPause!=null)DropdownMenuItem(text={Text("Приостановить")},leadingIcon={Icon(Icons.Default.Pause,null)},onClick={actions=false;onPause()})
                    if(onSkip!=null)DropdownMenuItem(text={Text("Пропустить")},leadingIcon={Icon(Icons.Default.SkipNext,null)},onClick={actions=false;onSkip()})
                    DropdownMenuItem(text={Text("Удалить",color=MaterialTheme.colorScheme.error)},leadingIcon={Icon(Icons.Default.DeleteOutline,null,tint=MaterialTheme.colorScheme.error)},onClick={actions=false;onDelete()})
                }
            }
        }
    }}
}
@OptIn(ExperimentalLayoutApi::class,ExperimentalMaterial3Api::class)
@Composable private fun TaskEditor(initial:Task?,creating:Boolean=initial==null,assets:List<Asset> = emptyList(),categories:List<String> = emptyList(),defaultAssetId:String?=null,saving:Boolean=false,prefill:String?=null,saveError:String?=null,allowIntraday:Boolean=true,onClose:()->Unit,onSave:(Task)->Unit){
    val draftId=rememberSaveable{if(creating)java.util.UUID.randomUUID().toString() else requireNotNull(initial).id}
    val draftRevision=rememberSaveable{if(creating)0L else requireNotNull(initial).revision}
    var suggestedDue by rememberSaveable{mutableStateOf<String?>(null)}
    var intraday by rememberSaveable{mutableStateOf(initial?.intradayTimes!=null)}
    var goal by rememberSaveable{mutableStateOf(initial?.goalTarget!=null)}
    var goalTarget by rememberSaveable{mutableStateOf(initial?.goalTarget?.toString()?:"3")}
    var goalLabel by rememberSaveable{mutableStateOf(initial?.goalLabel?:"раз")}
    val target=goalTarget.toIntOrNull()?.takeIf{it in 1..GoalPeriod.MAX_TARGET}
    val encodedGoal=if(goal)target else null
    var slotText by rememberSaveable{mutableStateOf(initial?.dailySlots()?.takeIf{it.isNotEmpty()}?.joinToString(", ",transform=::intradayTime)?:"08:00, 14:00, 20:00")}
    var hourly by rememberSaveable{mutableStateOf(false)}
    var firstTime by rememberSaveable{mutableStateOf("08:00")}
    var hours by rememberSaveable{mutableStateOf("4")}
    val slots=remember(slotText,hourly,firstTime,hours){if(hourly)runCatching{IntradaySchedule.everyHours(requireNotNull(IntradaySchedule.parseTime(firstTime)),requireNotNull(hours.toIntOrNull()))}.getOrNull()else IntradaySchedule.parseTimes(slotText.split(',').map(String::trim))}
    val encodedSlots=if(intraday)slots?.let(IntradaySchedule::encode)else null
    var title by rememberSaveable{mutableStateOf(initial?.title?:prefill?.let(SharedTaskInput::title).orEmpty())}
    var count by rememberSaveable{mutableStateOf(initial?.interval?.toString()?:"7")}
    var mode by rememberSaveable{mutableStateOf(initial?.mode?:Mode.RELATIVE.name)}
    var unit by rememberSaveable{mutableStateOf(initial?.unit?:UnitOfTime.DAY.name)}
    var date by rememberSaveable{mutableStateOf(initial?.anchor?:LocalDate.now().toString())}
    var category by rememberSaveable{mutableStateOf(initial?.category?:"")}
    var minutes by rememberSaveable{mutableStateOf(initial?.minutes?.toString()?:"10")}
    var days by rememberSaveable{mutableStateOf(initial?.weekdays.orEmpty())}
    var assetId by rememberSaveable{mutableStateOf(initial?.assetId?:defaultAssetId)}
    var counterStep by rememberSaveable{mutableStateOf(initial?.counterStep?.toString().orEmpty())}
    val asset=assets.firstOrNull{it.id==assetId}
    val counter=counterStep.toLongOrNull()
    val baseline=if(initial?.assetId==assetId&&initial?.counterStep==counter)initial?.counterBase else asset?.reading
    val counterValid=counterStep.isBlank()||(counter!=null&&counter>0&&baseline!=null&&asset?.reading!=null&&mode!=Mode.ONCE.name&&runCatching{Math.addExact(baseline,counter)}.isSuccess)
    var reminderOn by rememberSaveable{mutableStateOf(initial?.reminderMinute!=null)}
    var reminderTime by rememberSaveable{mutableStateOf(initial?.reminderMinute?.let{String.format(Locale.ROOT,"%02d:%02d",it/60,it%60)}?:"09:00")}
    var reminderLead by rememberSaveable{mutableStateOf((initial?.reminderLeadDays?:0).toString())}
    var reminderExtras by rememberSaveable{mutableStateOf(initial?.reminderExtraDays.orEmpty())}
    var showExtraReminders by rememberSaveable{mutableStateOf(reminderExtras.isNotEmpty())}
    val reminderMinute=ru.epbloger.zaranee.domain.ReminderPolicy.parseTime(reminderTime)
    val lead=reminderLead.toIntOrNull()
    var strict by rememberSaveable{mutableStateOf(initial?.strictDeadline?:false)}
    var priority by rememberSaveable{mutableIntStateOf(initial?.priority?:1)}
    var flexible by rememberSaveable{mutableStateOf((initial?.flexDays?:0).toString())}
    var notes by rememberSaveable{mutableStateOf(initial?.notes?:prefill?.let(SharedTaskInput::notes).orEmpty())}
    var checklist by rememberSaveable{mutableStateOf(initial?.checklist.orEmpty())}
    var followTitle by rememberSaveable{mutableStateOf(initial?.followUpTitle.orEmpty())}
    var followDays by rememberSaveable{mutableStateOf((initial?.followUpDays?:0).toString())}
    var showFollow by rememberSaveable{mutableStateOf(initial?.followUpTitle!=null)}
    val followValid=if(followTitle.isBlank())true else followTitle.trim().length<=200&&followDays.toIntOrNull() in 0..365
    val steps=checklist.lines().map{it.trim()}.filter{it.isNotEmpty()}
    val flex=flexible.toIntOrNull()
    val extrasValid=(strict||flex!=null&&flex in 0..30)&&notes.length<=2000&&checklist.length<=2500&&steps.size<=20&&steps.all{it.length<=120}&&followValid
    val extraLeads=reminderExtras.split(",").mapNotNull{it.toIntOrNull()}.filter{it!=lead}.distinct()
    val extraEncoded=lead?.takeIf{it in 0..365}?.let{ReminderStages.encode(it,extraLeads)}
    val reminderValid=goal||intraday||!reminderOn||mode==Mode.UNSCHEDULED.name||(reminderMinute!=null&&lead!=null&&lead in 0..365)
    var advanced by rememberSaveable{mutableStateOf(defaultAssetId!=null||initial?.followUpTitle!=null)}
    var modeMenu by remember{mutableStateOf(false)}
    var customSchedule by rememberSaveable{mutableStateOf(false)}
    var picker by rememberSaveable{mutableStateOf(false)}
    val parsed=runCatching{LocalDate.parse(date)}.getOrNull()
    val n=count.toIntOrNull();val m=minutes.toIntOrNull()
    val weekdays=days.split(",").mapNotNull{it.toIntOrNull()}.toSet()
    val repeating=mode==Mode.RELATIVE.name||mode==Mode.FIXED.name
    val ruleCandidate=remember(mode,parsed,n,unit,weekdays){runCatching{Rule(Mode.valueOf(mode),requireNotNull(parsed),if(repeating)requireNotNull(n) else 1,UnitOfTime.valueOf(unit),weekdays)}.getOrNull()}
    val scheduleValid=ruleCandidate?.let{r->runCatching{DataBounds.date(r.anchor);Schedule.first(r)?.let(DataBounds::date)}.isSuccess}==true&&(!intraday||encodedSlots!=null)&&(!goal||encodedGoal!=null&&goalLabel.isNotBlank()&&goalLabel.length<=40)
    val inputToday=LocalDate.now()
    val suggestion=remember(creating,title,inputToday){if(creating)QuickTaskInput.parse(title,inputToday)else null}
    val preset=QuickSchedule.matching(ruleCandidate)
    val showCustomSchedule=!goal&&!intraday&&(customSchedule||preset==null)
    val monthlyWeekday=mode==Mode.MONTH_NTH_WEEKDAY.name||mode==Mode.MONTH_LAST_WEEKDAY.name
    val effectiveSuggestedDue=suggestedDue?.let{d->ruleCandidate?.let{r->if(r.mode==Mode.MONTH_DAY&&d>=inputToday.toString()&&runCatching{Schedule.fixedAfter(r,inputToday.minusDays(1)).toString()==d}.getOrDefault(false))d else null}}
    val nextDuePreview=remember(initial,ruleCandidate,scheduleValid,effectiveSuggestedDue,intraday,encodedSlots,inputToday,goal,encodedGoal){
        if(!scheduleValid)null else ruleCandidate?.let{r->if(goal)GoalPeriod.of(r.anchor,inputToday,r.unit).end.toString()else if(intraday)(IntradaySchedule.nextDay(r.anchor,inputToday,r.weekdays)?:DataBounds.latest).toString()else if(initial?.rule()==r&&initial?.intradayTimes==encodedSlots)initial?.due else effectiveSuggestedDue?:Schedule.first(r)?.toString()}
    }
    val intradayCompatible=(!intraday&&!goal)||(counterStep.isBlank()&&checklist.isBlank()&&followTitle.isBlank()&&(strict||flex==0))
    val valid=intradayCompatible&&title.isNotBlank()&&title.length<=200&&category.length<=100&&(assetId==null||asset!=null)&&scheduleValid&&m!=null&&m in 1..1440&&counterValid&&reminderValid&&extrasValid
    val draft=draftFingerprint(title,count,mode,unit,date,category,minutes,days,assetId,counterStep,reminderOn,reminderTime,reminderLead,reminderExtras,strict,priority,flexible,notes,checklist,followTitle,followDays,suggestedDue,intraday,slotText,hourly,firstTime,hours,goal,goalTarget,goalLabel)
    val initialDraft=rememberSaveable{draft}
    var discard by rememberSaveable{mutableStateOf(false)}
    val dismiss={if(!saving){if(draft!=initialDraft)discard=true else onClose()}}
    var page by rememberSaveable{mutableIntStateOf(0)}
    val basicValid=title.isNotBlank()&&title.length<=200&&category.length<=100
    val validationMessage=when{
        title.isBlank()->"Укажи название дела."
        title.length>200->"Название: не более 200 символов."
        category.length>100->"Категория: не более 100 символов."
        !scheduleValid->when{goal&&target==null->"Укажи количество от 1 до "+GoalPeriod.MAX_TARGET;goal&&(goalLabel.isBlank()||goalLabel.length>40)->"Укажи единицу измерения (до 40 символов).";intraday&&slots==null->"Укажи от 2 до 24 разных времён в пределах суток.";else->"Проверь дату и периодичность повторения."}
        assetId!=null&&asset==null->"Выбранная вещь недоступна. Выбери другую."
        !intradayCompatible->"Для этого расписания убери счётчик, чек-лист, перенос и следующее дело."
        m==null||m !in 1..1440->"Длительность: укажи от 1 до 1440 минут."
        !counterValid->"Проверь интервал счётчика и показания связанной вещи."
        !reminderValid->"Проверь время напоминания и число дней (от 0 до 365)."
        !extrasValid->"Проверь дополнительные поля: перенос, заметки, чек-лист или следующее дело."
        else->null
    }
    val saveTask:()->Unit={if(valid){val r=requireNotNull(ruleCandidate);val same=initial?.rule()==r&&initial?.intradayTimes==encodedSlots&&initial?.goalTarget==encodedGoal&&initial?.goalLabel==goalLabel.trim().takeIf{goal};val due=if(same)initial?.due else if(goal)GoalPeriod.of(r.anchor,inputToday,r.unit).end.toString()else if(intraday)(IntradaySchedule.nextDay(r.anchor,inputToday,r.weekdays)?:DataBounds.latest).toString()else effectiveSuggestedDue?:Schedule.first(r)?.toString();val base=initial?.copy(id=draftId,revision=draftRevision)?:Task(id=draftId,title=title,mode=mode,anchor=date,interval=r.interval,unit=unit,due=due);onSave(base.copy(title=title.trim(),mode=mode,anchor=date,interval=r.interval,unit=unit,due=due,category=category.trim().ifBlank{"Без категории"},minutes=m!!,weekdays=days,closed=if(same)base.closed else false,assetId=assetId,counterStep=counter,counterBase=if(counter!=null)baseline else null,reminderMinute=if(goal)null else if(intraday){if(reminderOn)slots!!.first()else null}else if(reminderOn&&mode!=Mode.UNSCHEDULED.name)reminderMinute else null,reminderLeadDays=if(!goal&&!intraday&&reminderOn&&mode!=Mode.UNSCHEDULED.name)lead!! else 0,reminderExtraDays=if(!goal&&!intraday&&reminderOn&&mode!=Mode.UNSCHEDULED.name)extraEncoded else null,priority=priority,strictDeadline=strict,flexDays=if(strict)0 else flex!!,originalDue=if(same)base.originalDue else null,notes=notes.trim(),checklist=steps.joinToString("\n"),checkedMask=if(same&&base.steps()==steps)base.checkedMask else 0,followUpTitle=followTitle.trim().ifBlank{null},followUpDays=if(followTitle.isBlank())null else followDays.toInt(),intradayTimes=encodedSlots,goalTarget=encodedGoal,goalLabel=goalLabel.trim().takeIf{goal}))}}
    Dialog(onDismissRequest={if(!saving){if(page>0)page-- else dismiss()}},properties=DialogProperties(usePlatformDefaultWidth=false,dismissOnClickOutside=false)){
        // A Dialog owns a separate focus tree; use its controller, not the activity controller.
        val dialogFocus=LocalFocusManager.current
        val keyboard=LocalSoftwareKeyboardController.current
        fun goTo(step:Int){dialogFocus.clearFocus(force=true);keyboard?.hide();page=step}
        Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background){
            Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal=UiSpacing.screen,vertical=UiSpacing.small),verticalArrangement=Arrangement.spacedBy(UiSpacing.small)){
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Text(if(creating)"Новое дело" else "Редактировать дело",Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
                    IconButton(enabled=!saving,onClick=dismiss){Icon(Icons.Default.Close,"Закрыть редактор")}
                }
                Text("Шаг "+(page+1)+" из 3",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary)
                LinearProgressIndicator(progress={(page+1)/3f},modifier=Modifier.fillMaxWidth())
                Text(listOf("Что нужно сделать?","Когда выполнять?","Напоминания и детали")[page],style=MaterialTheme.typography.titleLarge,modifier=Modifier.testTag("task-step-"+page))
                key(page){LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("task-editor-list"),verticalArrangement=Arrangement.spacedBy(UiSpacing.normal),contentPadding=PaddingValues(bottom=UiSpacing.normal)){
        if(page==0){
        item{OutlinedTextField(title,{title=it.take(201)},label={Text("Название")},modifier=Modifier.fillMaxWidth().testTag("task-title"),singleLine=true,keyboardOptions=KeyboardOptions(imeAction=ImeAction.Next),keyboardActions=KeyboardActions(onNext={if(basicValid&&!saving)goTo(1)}),isError=title.isBlank()||title.length>200,supportingText={Text(if(title.isBlank())"Обязательное поле" else if(title.length>200)"Не более 200 символов." else "Обязательное поле") })
            if(prefill!=null&&SharedTaskInput.notes(prefill).isNotBlank())Text(if(prefill.length>2000)"Название сокращено, первые 2000 символов сохранены в заметках." else "Полный полученный текст — в заметках.",style=MaterialTheme.typography.bodySmall)
            suggestion?.let{proposal->
                TextButton(onClick={title=proposal.title;intraday=false;goal=false;mode=proposal.rule.mode.name;count=proposal.rule.interval.toString();unit=proposal.rule.unit.name;date=proposal.rule.anchor.toString();suggestedDue=proposal.firstDue?.toString();days="";customSchedule=false},modifier=Modifier.fillMaxWidth().testTag("task-apply-suggestion")){Text("Применить: "+proposal.caption)}
            }
        }
        item{TaskCategoryPicker(category,categories){category=it}}
        item{Text("Категория — по желанию.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
        }
        if(page==1){
        item{
            Text("Периодичность",style=MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement=Arrangement.spacedBy(UiSpacing.tiny)){
                listOf(QuickSchedule.ONCE to "Один раз",QuickSchedule.DAILY to "Каждый день",QuickSchedule.WEEKLY to "Раз в неделю",QuickSchedule.MONTHLY to "Раз в месяц",QuickSchedule.ANYTIME to "Без срока").forEach{(choice,caption)->
                    FilterChip(selected=!goal&&!intraday&&preset==choice,onClick={
                        if(goal||intraday||preset!=choice){
                            intraday=false;goal=false
                            mode=choice.mode.name;count=choice.interval.toString();unit=choice.unit.name;days="";suggestedDue=null
                        }
                        customSchedule=false
                    },label={Text(caption)},modifier=Modifier.testTag("task-preset-"+choice.name.lowercase(Locale.ROOT)))
                }
                if(allowIntraday)FilterChip(selected=intraday,onClick={if(!intraday){intraday=true;goal=false;mode=Mode.FIXED.name;count="1";unit=UnitOfTime.DAY.name;days="";suggestedDue=null;customSchedule=false;reminderOn=true}},label={Text("Несколько раз в день")},modifier=Modifier.testTag("task-preset-intraday"))
                if(allowIntraday)FilterChip(selected=goal,onClick={if(!goal){goal=true;intraday=false;mode=Mode.FIXED.name;count="1";unit=UnitOfTime.WEEK.name;days="";suggestedDue=null;customSchedule=false}},label={Text("Цель за период")},modifier=Modifier.testTag("task-preset-goal"))
            }
            if(!goal&&!intraday&&(!showCustomSchedule||preset!=null))TextButton(onClick={customSchedule=!showCustomSchedule},modifier=Modifier.testTag("task-custom-schedule")){Text(if(showCustomSchedule)"Скрыть точную настройку" else "Другие варианты повторения")}
            if(!goal&&!intraday&&!showCustomSchedule&&preset in listOf(QuickSchedule.DAILY,QuickSchedule.WEEKLY,QuickSchedule.MONTHLY))Text("Следующий срок — от фактического выполнения.",style=MaterialTheme.typography.bodySmall)
        }
        if(goal)item{GoalEditorFields(goalTarget,{goalTarget=it},goalLabel,{goalLabel=it},unit,{unit=it});if(!intradayCompatible)Text("Убери счётчик, чек-лист, перенос и следующее дело в деталях.",color=MaterialTheme.colorScheme.error)}
        if(intraday)item{
            Column(verticalArrangement=Arrangement.spacedBy(UiSpacing.small)){
                Text("Время выполнения",style=MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement=Arrangement.spacedBy(UiSpacing.small)){
                    FilterChip(selected=!hourly,onClick={if(hourly){slots?.let{slotText=it.joinToString(", ",transform=::intradayTime)};hourly=false}},label={Text("По времени")})
                    FilterChip(selected=hourly,onClick={hourly=true},label={Text("Каждые N часов")})
                }
                if(hourly){
                    VisualTimeField(firstTime,{firstTime=it},"Первое время","intraday-first-time")
                    OutlinedTextField(hours,{hours=it.take(2)},label={Text("Интервал, часов")},modifier=Modifier.fillMaxWidth().testTag("intraday-hours"),singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),isError=hours.toIntOrNull() !in 1..23,supportingText={if(hours.toIntOrNull() !in 1..23)Text("Укажи интервал от 1 до 23 часов.")})
                }else TimeSlotsEditor(slotText,{slotText=it},slots)
                Text("Дни повторения",style=MaterialTheme.typography.titleSmall)
                FilterChip(selected=weekdays.isEmpty(),onClick={days=""},label={Text("Каждый день")})
                FlowRow(horizontalArrangement=Arrangement.spacedBy(UiSpacing.tiny)){listOf("Пн","Вт","Ср","Чт","Пт","Сб","Вс").forEachIndexed{i,d->FilterChip(selected=i+1 in weekdays,onClick={days=(if(i+1 in weekdays)weekdays-(i+1)else weekdays+(i+1)).sorted().joinToString(",")},label={Text(d)},modifier=Modifier.testTag("intraday-weekday-"+(i+1)))}}
                if(slots==null)Text("Укажи от 2 до 24 разных времён в пределах суток.",color=MaterialTheme.colorScheme.error)
                else Text((if(weekdays.isEmpty())"Каждый день: " else "В выбранные дни: ")+slots.joinToString(" · ",transform=::intradayTime),style=MaterialTheme.typography.bodySmall)
                Row(verticalAlignment=Alignment.CenterVertically){Text("Уведомление в каждое время",Modifier.weight(1f));Switch(checked=reminderOn,onCheckedChange={reminderOn=it},modifier=Modifier.testTag("intraday-reminders"))}
                Text("Каждое выполнение отмечается отдельно. В следующий выбранный день появится новый список. Пропуски последнего отслеживаемого дня попадут в историю.",style=MaterialTheme.typography.bodySmall)
                if(!intradayCompatible)Text("Убери перенос в днях, счётчик, чек-лист и следующее дело в деталях, чтобы включить этот режим.",color=MaterialTheme.colorScheme.error)
            }
        }
        if(showCustomSchedule)item{
            Text("Точное правило повторения")
            val modes=listOf(Mode.RELATIVE to "После выполнения",Mode.FIXED to "По расписанию",Mode.ONCE to "Один раз",Mode.UNSCHEDULED to "Без срока",Mode.WEEKDAYS to "По дням недели",Mode.MONTH_DAY to "В определённый день месяца",Mode.MONTH_END to "В последний день месяца",Mode.MONTH_NTH_WEEKDAY to "В определённую неделю месяца",Mode.MONTH_LAST_WEEKDAY to "В последний день недели месяца",Mode.YEARLY to "Каждый год")
            Box{OutlinedButton(onClick={modeMenu=true},modifier=(Modifier.fillMaxWidth()).heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text(modes.first{it.first.name==mode}.second,Modifier.weight(1f));Icon(Icons.Default.ArrowDropDown,null)};DropdownMenu(expanded=modeMenu,onDismissRequest={modeMenu=false}){modes.forEach{(m,s)->DropdownMenuItem(text={Text(s)},onClick={mode=m.name;suggestedDue=null;if(m==Mode.MONTH_END||Schedule.isMonthlyWeekday(m)){unit=UnitOfTime.MONTH.name;count="1";days="";if(Schedule.isMonthlyWeekday(m)){val a=parsed?:inputToday;date=Schedule.monthlyWeekday(YearMonth.from(a),a.dayOfWeek.value,if(m==Mode.MONTH_LAST_WEEKDAY)null else Schedule.ordinal(a)).toString()}};modeMenu=false})}
                DropdownMenuItem(text={Text("Каждые 3 месяца (сезон)")},onClick={mode=Mode.FIXED.name;count="3";unit=UnitOfTime.MONTH.name;days="";modeMenu=false})
                DropdownMenuItem(text={Text("Каждые полгода")},onClick={mode=Mode.FIXED.name;count="6";unit=UnitOfTime.MONTH.name;days="";modeMenu=false})
            }}
            Text(when(mode){Mode.RELATIVE.name->"Следующий срок отсчитывается от выполнения.";Mode.FIXED.name->"Даты не сдвигаются из-за позднего выполнения.";Mode.MONTH_END.name->"Срок — последний день выбранного месяца и каждого следующего.";Mode.MONTH_NTH_WEEKDAY.name,Mode.MONTH_LAST_WEEKDAY.name->"Выбери неделю и день недели. Повторение каждый месяц.";Mode.ONCE.name->"Напоминание на одну дату.";Mode.UNSCHEDULED.name->"Можно записывать выполнение в любое время.";else->"Выбери первый срок и параметры."},style=MaterialTheme.typography.bodySmall)
        }
        if(showCustomSchedule&&repeating){item{OutlinedTextField(count,{count=it.take(12)},label={Text("Интервал")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true,isError=n==null||n !in 1..3650,supportingText={if(n==null||n !in 1..3650)Text("Введи число от 1 до 3650")});FlowRow(horizontalArrangement=Arrangement.spacedBy(UiSpacing.tiny)){listOf(UnitOfTime.DAY to "Дни",UnitOfTime.WEEK to "Недели",UnitOfTime.MONTH to "Месяцы",UnitOfTime.YEAR to "Годы").forEach{(v,s)->FilterChip(selected=unit==v.name,onClick={unit=v.name},label={Text(s)})}}}}
        if(showCustomSchedule&&monthlyWeekday&&parsed!=null)item{
            val last=mode==Mode.MONTH_LAST_WEEKDAY.name
            if(!last)FlowRow(horizontalArrangement=Arrangement.spacedBy(UiSpacing.tiny)){
                (1..4).forEach{ordinal->FilterChip(selected=Schedule.ordinal(parsed)==ordinal,onClick={date=Schedule.monthlyWeekday(YearMonth.from(parsed),parsed.dayOfWeek.value,ordinal).toString()},label={Text("$ordinal-я нед.")})}
            }
            FlowRow(horizontalArrangement=Arrangement.spacedBy(UiSpacing.tiny)){
                listOf("Пн","Вт","Ср","Чт","Пт","Сб","Вс").forEachIndexed{i,s->FilterChip(selected=parsed.dayOfWeek.value==i+1,onClick={date=Schedule.monthlyWeekday(YearMonth.from(parsed),i+1,if(last)null else Schedule.ordinal(parsed)).toString()},label={Text(s)})}
            }
        }
        if(showCustomSchedule&&mode==Mode.WEEKDAYS.name)item{FlowRow(horizontalArrangement=Arrangement.spacedBy(UiSpacing.tiny)){listOf("Пн","Вт","Ср","Чт","Пт","Сб","Вс").forEachIndexed{i,s->FilterChip(selected=i+1 in weekdays,onClick={days=(if(i+1 in weekdays)weekdays-(i+1) else weekdays+(i+1)).sorted().joinToString(",")},label={Text(s)})}}}
        if(!goal&&!intraday&&!scheduleValid&&parsed!=null&&(!repeating||n!=null&&n in 1..3650)&&(mode!=Mode.WEEKDAYS.name||weekdays.isNotEmpty()))item{Text("Выбери срок в допустимом диапазоне.",color=MaterialTheme.colorScheme.error)}
        if(mode!=Mode.UNSCHEDULED.name)item{OutlinedButton(onClick={picker=true},modifier=(Modifier.fillMaxWidth()).heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Icon(Icons.Default.Event,null);Spacer(Modifier.width(UiSpacing.small));Text(if(monthlyWeekday)"Месяц начала: "+(parsed?.format(DateTimeFormatter.ofPattern("LLLL yyyy",Locale.forLanguageTag("ru"))).orEmpty()) else if(mode==Mode.MONTH_END.name)"Начать с: "+label(date) else if(nextDuePreview!=null&&nextDuePreview!=date&&mode in listOf(Mode.FIXED.name,Mode.MONTH_DAY.name,Mode.YEARLY.name))"Дата расписания: "+label(date) else "Первый срок: "+label(date))};nextDuePreview?.takeIf{monthlyWeekday||it!=date}?.let{Text("Ближайшее выполнение: "+label(it),style=MaterialTheme.typography.bodySmall)}}
        }
        if(page==2){
        item{Text("Настрой только то, что нужно. Остальное необязательно.",style=MaterialTheme.typography.bodyMedium)}
        if(assetId!=null&&asset==null)item{Text("Связанная вещь больше недоступна.",color=MaterialTheme.colorScheme.error);OutlinedButton(onClick={assetId=null;counterStep=""},modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text("Убрать связь с вещью")}}
        if(!goal&&!intraday&&mode!=Mode.UNSCHEDULED.name)item{Row(verticalAlignment=Alignment.CenterVertically){Text("Личное напоминание",Modifier.weight(1f));Switch(checked=reminderOn,onCheckedChange={reminderOn=it})};if(reminderOn){VisualTimeField(reminderTime,{reminderTime=it},"Время напоминания","personal-reminder-time");OutlinedTextField(reminderLead,{reminderLead=it.take(12)},label={Text("За сколько дней до срока")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),isError=lead==null||lead !in 0..365,supportingText={Text(if(lead==null||lead !in 0..365)"Укажи целое число от 0 до 365." else "0 — в день выполнения")})
            TextButton(onClick={showExtraReminders=!showExtraReminders},modifier=Modifier.testTag("extra-reminders")){Text(if(showExtraReminders)"Скрыть дополнительные" else "Дополнительные напоминания"+if(extraLeads.isNotEmpty())" ("+extraLeads.size+")" else "")}
            if(showExtraReminders){
                Text("До двух дополнительных предупреждений в то же время.",style=MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement=Arrangement.spacedBy(UiSpacing.tiny)){
                    (ReminderStages.presets+extraLeads).distinct().sortedDescending().filter{it!=lead}.forEach{daysBefore->
                        val selected=daysBefore in extraLeads
                        FilterChip(selected=selected,enabled=selected||extraLeads.size<2,onClick={
                            val next=if(selected)extraLeads-daysBefore else extraLeads+daysBefore
                            reminderExtras=next.sortedDescending().joinToString(",")
                        },label={Text(if(daysBefore==0)"В день срока" else "За "+TaskTiming.days(daysBefore.toLong()))},modifier=Modifier.testTag("reminder-extra-"+daysBefore))
                    }
                }
            }
        }}
        item{TextButton(onClick={advanced=!advanced},modifier=Modifier.testTag("task-advanced")){Text(if(!counterValid||!extrasValid)"Исправь дополнительные настройки" else if(advanced)"Скрыть детали" else "Добавить детали")};if(!advanced&&counterValid&&extrasValid)Text("Важность, длительность, вещь, чек-лист, заметки и следующее дело",style=MaterialTheme.typography.bodySmall)}
        if(advanced||!counterValid||!extrasValid||!intradayCompatible||m==null||m !in 1..1440||assetId!=null&&asset==null){item{
            TextButton(onClick={showFollow=!showFollow},modifier=Modifier.testTag("task-follow-up")){Text(if(showFollow)"Скрыть следующее дело" else "Следующее дело")}
            if(showFollow||!followValid){
                OutlinedTextField(followTitle,{followTitle=it.take(201)},label={Text("Что сделать после выполнения?")},modifier=Modifier.fillMaxWidth().testTag("follow-up-title"),singleLine=true,isError=followTitle.trim().length>200,supportingText={Text(if(followTitle.trim().length>200)"Не более 200 символов." else "Необязательно. После выполнения создастся новое разовое дело.")})
                if(followTitle.isNotBlank())OutlinedTextField(followDays,{followDays=it.take(4)},label={Text("Через сколько дней")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true,isError=followDays.toIntOrNull() !in 0..365,supportingText={Text(if(followDays.toIntOrNull() !in 0..365)"Укажи целое число от 0 до 365." else "0 — в тот же день")})
            }
        };item{Text("Важность");FlowRow(horizontalArrangement=Arrangement.spacedBy(UiSpacing.tiny)){listOf("Низкая","Обычная","Высокая").forEachIndexed{i,label->FilterChip(selected=priority==i,onClick={priority=i},label={Text(label)})}};Row(verticalAlignment=Alignment.CenterVertically){Text("Строгий срок",Modifier.weight(1f));Switch(checked=strict,onCheckedChange={strict=it})};if(!strict)OutlinedTextField(flexible,{flexible=it.take(12)},label={Text("Допустимый перенос, дней")},supportingText={Text(if(flex==null||flex !in 0..30)"Укажи целое число от 0 до 30." else "0 — не переносить автоматически.")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true,isError=flex==null||flex !in 0..30)};item{OutlinedTextField(notes,{notes=it.take(2001)},label={Text("Заметки")},minLines=2,maxLines=4,isError=notes.length>2000,supportingText={if(notes.length>2000)Text("Не более 2000 символов.")})};item{OutlinedTextField(checklist,{checklist=it.take(2501)},label={Text("Чек-лист")},minLines=2,maxLines=5,supportingText={Text(when{steps.size>20->"Не более 20 пунктов.";steps.any{it.length>120}->"Каждый пункт — не более 120 символов.";checklist.length>2500->"Не более 2500 символов.";else->"Каждый пункт с новой строки. До 20 пунктов."})},isError=steps.size>20||steps.any{it.length>120}||checklist.length>2500)};if(assets.isNotEmpty())item{Text("Связать с вещью");AssetSelector(assets,assetId){id->if(id!=assetId){assetId=id;counterStep=""}};if(asset?.reading!=null){OutlinedTextField(counterStep,{counterStep=it.take(24)},label={Text("Повторять через, "+asset.counterUnit)},supportingText={Text(if(!counterValid)"Укажи положительное число и проверь показания вещи." else "Необязательно. Оставь пустым для расписания по дате.")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),isError=!counterValid,singleLine=true)}};item{OutlinedTextField(minutes,{minutes=it.take(12)},label={Text("Примерно минут")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true,isError=m==null||m !in 1..1440,supportingText={if(m==null||m !in 1..1440)Text("Укажи от 1 до 1440 минут.")})}}
        }
                }}
                HorizontalDivider()
                if(saveError!=null)Text(saveError,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error,modifier=Modifier.testTag("task-save-error"))
                if(page==1)OutlinedButton(enabled=scheduleValid&&!saving,onClick={goTo(2)},modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch).testTag("task-details"),shape=UiSpacing.buttonShape){Text("Напоминания и детали");Spacer(Modifier.width(UiSpacing.small));Icon(Icons.Default.ChevronRight,null)}
                if(!saving&&validationMessage!=null&&((page==0&&!basicValid)||(page>0&&!valid)))Text(validationMessage,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error,modifier=Modifier.testTag("task-validation-message"))
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(UiSpacing.small)){
                    OutlinedButton(enabled=!saving,onClick={if(page==0)dismiss()else goTo(page-1)},modifier=Modifier.weight(1f).heightIn(min=UiSpacing.touch).testTag("task-back"),shape=UiSpacing.buttonShape){Text(if(page==0)"Отмена" else "Назад")}
                    if(page==0)Button(enabled=basicValid&&!saving,onClick={goTo(1)},modifier=Modifier.weight(1f).heightIn(min=UiSpacing.touch).testTag("task-next"),shape=UiSpacing.buttonShape){Text("Далее")}
                    else Button(enabled=valid&&!saving,onClick=saveTask,modifier=Modifier.weight(1f).heightIn(min=UiSpacing.touch).testTag("task-save"),shape=UiSpacing.buttonShape){Text(if(saving)"Сохраняем…" else "Сохранить")}
                }
            }
        }
    }
    if(discard)DiscardDraftDialog(onKeep={discard=false},onDiscard={discard=false;onClose()})
    if(picker){
        val state=rememberDatePickerState(initialSelectedDateMillis=parsed?.atStartOfDay(java.time.ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),yearRange=1900..9999)
        DatePickerDialog(onDismissRequest={picker=false},confirmButton={TextButton(enabled=state.selectedDateMillis!=null,onClick={state.selectedDateMillis?.let{val chosen=java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneOffset.UTC).toLocalDate();suggestedDue=null;date=if(monthlyWeekday&&parsed!=null)Schedule.monthlyWeekday(YearMonth.from(chosen),parsed.dayOfWeek.value,if(mode==Mode.MONTH_LAST_WEEKDAY.name)null else Schedule.ordinal(parsed)).toString() else chosen.toString()};picker=false}){Text("Выбрать")}},dismissButton={TextButton(onClick={picker=false}){Text("Отмена")}}){DatePicker(state)}
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun Tutorial(step:Int,onStep:(Int)->Unit){
    val context=LocalContext.current
    val prefs=remember{context.getSharedPreferences("tutorial",0)}
    var editor by rememberSaveable{mutableStateOf(false)}
    val demo=Task(id="tutorial",title=prefs.getString("demo_title","Заменить фильтр воды")?:"Заменить фильтр воды",mode=prefs.getString("demo_mode",Mode.RELATIVE.name)!!,anchor=prefs.getString("demo_anchor",LocalDate.now().toString())!!,interval=prefs.getInt("demo_interval",7),unit=prefs.getString("demo_unit",UnitOfTime.DAY.name)!!,due=if(prefs.getBoolean("demo_without_due",false))null else prefs.getString("demo_due",LocalDate.now().toString()),weekdays=prefs.getString("demo_days","").orEmpty())
    val primary=MaterialTheme.colorScheme.primary
    val practice=step>=4
    val tutorialList=rememberLazyListState()
    LaunchedEffect(step){tutorialList.scrollToItem(0)}
    var checkedFirst by rememberSaveable{mutableStateOf(false)}
    var checkedSecond by rememberSaveable{mutableStateOf(false)}
    var reading by rememberSaveable{mutableIntStateOf(0)}
    var backupChoice by rememberSaveable{mutableIntStateOf(0)}
    val canContinue=when(step){4->checkedFirst&&checkedSecond;5->reading==1500;6->backupChoice==2;else->true}
    Scaffold(topBar={TopAppBar(title={Text("Обучение")},actions={TextButton(onClick={onStep(-1)}){Text("Пропустить")}})},bottomBar={Surface{Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal=UiSpacing.screen,vertical=UiSpacing.small),verticalArrangement=Arrangement.spacedBy(UiSpacing.tiny)){
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
            TextButton(enabled=step>0,onClick={onStep(step-1)}){Text("Назад")}
            Text(if(practice)"Практика · "+(step-3)+" из 4" else "Основы · "+(step+1)+" из 4",style=MaterialTheme.typography.labelLarge)
        }
        if(step==0||step>=3)Button(enabled=canContinue,onClick={onStep(if(step==3||step==7)-1 else step+1)},modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch),shape=UiSpacing.buttonShape){Text(if(step==3||step==7)"Начать" else "Далее")}
    }}}){inset->
        LazyColumn(Modifier.fillMaxSize().padding(inset).testTag("tutorial-list"),state=tutorialList,contentPadding=PaddingValues(UiSpacing.screen),verticalArrangement=Arrangement.spacedBy(UiSpacing.normal)){
            item{LinearProgressIndicator(progress={if(practice)(step-3)/4f else (step+1)/4f},modifier=Modifier.fillMaxWidth())}
            when(step){
                0->item{Text("Всё важное — вовремя",style=MaterialTheme.typography.headlineMedium);Spacer(Modifier.height(UiSpacing.normal));Text("Попробуй создать и выполнить тренировочное дело. Тренировка не попадёт в твои данные.")}
                1->{
                    item{Text("Создай первое дело",style=MaterialTheme.typography.headlineMedium);Text("Нажми на выделенную кнопку, укажи название и периодичность.")}
                    item{Card(border=BorderStroke(UiSpacing.hairline,primary)){Box(Modifier.fillMaxWidth().padding(UiSpacing.card),contentAlignment=Alignment.Center){ExtendedFloatingActionButton(modifier=Modifier.testTag("tutorial-add-task").semantics{contentDescription="Добавить дело"},onClick={editor=true},icon={Icon(Icons.Default.Add,null)},text={Text("Добавить дело")})}}}
                }
                2->{
                    item{Text("Отметь выполнение",style=MaterialTheme.typography.headlineMedium);Text("Нажми «Выполнено». Следующая дата рассчитается автоматически.")}
                    item{Card(border=BorderStroke(UiSpacing.hairline,primary)){TaskCard(demo,LocalDate.now(),onDone={onStep(3)},onMove={onStep(1)},onEdit={editor=true},onDelete={onStep(1)})}}
                }
                3->item{Text("Получилось!",style=MaterialTheme.typography.headlineMedium);Text("Дело выполнено. В настоящем приложении результат появится в истории, а новый срок — в списке дел.");Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.secondaryContainer)){Column(Modifier.fillMaxWidth().padding(UiSpacing.card)){Text(demo.title,style=MaterialTheme.typography.titleMedium);Text("Выполнено сегодня");val next=runCatching{Schedule.next(demo.rule(),demo.due?.let(LocalDate::parse),LocalDate.now())?.let(DataBounds::date)}.getOrNull();Text(if(next==null)"Дело отмечено в истории" else "Следующее выполнение: "+label(next.toString()))}};Text("Обучение можно повторить в боковом меню или настройках.");OutlinedButton(onClick={onStep(4)},modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch).testTag("tutorial-more"),shape=UiSpacing.buttonShape){Text("Попробовать другие функции")}}
                4->{
                    item{Text("Чек-лист внутри дела",style=MaterialTheme.typography.headlineMedium);Text("Например, уборка кухни состоит из нескольких действий. Отметь оба пункта, чтобы завершить тренировку.")}
                    item{Card(border=BorderStroke(UiSpacing.hairline,primary)){Column(Modifier.fillMaxWidth().padding(UiSpacing.card)){
                        Text("Уборка кухни",style=MaterialTheme.typography.titleMedium)
                        Row(verticalAlignment=Alignment.CenterVertically){Checkbox(checked=checkedFirst,onCheckedChange={checkedFirst=it},modifier=Modifier.testTag("practice-check-first"));Text("Протереть стол",Modifier.weight(1f))}
                        Row(verticalAlignment=Alignment.CenterVertically){Checkbox(checked=checkedSecond,onCheckedChange={checkedSecond=it},modifier=Modifier.testTag("practice-check-second"));Text("Вымыть раковину",Modifier.weight(1f))}
                        Text("Отмечено: "+(if(checkedFirst)1 else 0).plus(if(checkedSecond)1 else 0)+" из 2")
                    }}}
                    item{Text("В настоящем деле чек-лист можно добавить в дополнительных настройках. После выполнения регулярного дела отметки сбрасываются.",style=MaterialTheme.typography.bodySmall)}
                }
                5->{
                    item{Text("Обслуживание по счётчику",style=MaterialTheme.typography.headlineMedium);Text("Фильтр меняют каждые 500 км. Последнее обслуживание было на 1 000 км. Выбери показание, при котором пора менять фильтр.")}
                    item{Card(border=BorderStroke(UiSpacing.hairline,primary)){Column(Modifier.fillMaxWidth().padding(UiSpacing.card),verticalArrangement=Arrangement.spacedBy(UiSpacing.small)){
                        listOf(1300,1499,1500).forEach{value->OutlinedButton(onClick={reading=value},modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch).testTag("practice-reading-"+value),shape=UiSpacing.buttonShape){Text((if(reading==value)"Выбрано: " else "")+value+" км")}}
                        if(reading!=0){val remaining=CounterRule(1000,500).remaining(reading.toLong());Text(if(remaining==0L)"Пора обслужить. Следующий срок будет рассчитан от нового показания." else "Ещё не пора: осталось "+remaining+" км.",color=if(remaining==0L)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)}
                    }}}
                    item{Text("Открой «Вещи», добавь объект со счётчиком, затем создай обслуживание. Можно сочетать срок и показание.",style=MaterialTheme.typography.bodySmall)}
                }
                6->{
                    item{Text("Сохранение данных",style=MaterialTheme.typography.headlineMedium);Text("Ты меняешь телефон. Как перенести дела, историю и документы? Выбери действие.")}
                    item{Card(border=BorderStroke(UiSpacing.hairline,primary)){Column(Modifier.fillMaxWidth().padding(UiSpacing.card),verticalArrangement=Arrangement.spacedBy(UiSpacing.small)){
                        OutlinedButton(onClick={backupChoice=1},modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch).testTag("practice-backup-wrong"),shape=UiSpacing.buttonShape){Text("Просто удалить приложение")}
                        OutlinedButton(onClick={backupChoice=2},modifier=Modifier.fillMaxWidth().heightIn(min=UiSpacing.touch).testTag("practice-backup-right"),shape=UiSpacing.buttonShape){Text("Создать защищённую резервную копию")}
                        if(backupChoice!=0)Text(if(backupChoice==2)"Верно. Сохрани файл вне приложения и запомни пароль. На новом телефоне выбери «Восстановить из файла»." else "При удалении приложения локальные данные исчезнут. Сначала нужна внешняя копия.",color=if(backupChoice==2)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                    }}}
                    item{Text("Это тренировочный пример. Файл не создаётся, реальные данные не меняются.",style=MaterialTheme.typography.bodySmall)}
                }
                7->item{Text("Можно начинать",style=MaterialTheme.typography.headlineMedium);Text("Теперь ты знаешь, как создавать дела, выполнять чек-листы, обслуживать вещи по счётчику и переносить данные.");Text("Подсказки в разделах помогут с календарём, гарантиями, статистикой и напоминаниями.");Text("Колокольчик — время ежедневной сводки и проверка уведомлений. В редакторе дела можно выбрать категорию и дополнительные предупреждения.",style=MaterialTheme.typography.bodyMedium);Text("Чтобы увидеть срок на рабочем столе, добавь виджет ЗАРАНЕЕ. через меню виджетов телефона. При PIN-защите названия скрываются.",style=MaterialTheme.typography.bodyMedium);Text("Быстрый ввод: напиши «Сменить фильтр каждые 30 дней» и примени предложенный срок. Личные шаблоны — в меню дела, следующее дело — в деталях редактора. Свайп вправо выполняет дело, влево открывает перенос. Отпуск — в настройках напоминаний.",style=MaterialTheme.typography.bodyMedium);Text("Обучение можно повторить в настройках.")}

            }
        }
    }
    if(editor)TaskEditor(initial=if(step==2)demo else null,allowIntraday=false,onClose={editor=false},onSave={task->prefs.edit().putString("demo_title",task.title).putString("demo_mode",task.mode).putString("demo_anchor",task.anchor).putInt("demo_interval",task.interval).putString("demo_unit",task.unit).putString("demo_due",task.due).putBoolean("demo_without_due",task.due==null).putString("demo_days",task.weekdays).apply();editor=false;onStep(2)})
}
