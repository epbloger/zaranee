package ru.epbloger.zaranee

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.json.JSONObject
import ru.epbloger.zaranee.data.*
import ru.epbloger.zaranee.backup.BackupCodec
import ru.epbloger.zaranee.domain.Mode
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ReminderMigrationTest{
    @Test fun upgradeActualVersionOneSchemaWithoutLosingRecords():Unit=upgrade(1)
    @Test fun upgradeActualVersionTwoSchemaWithoutLosingRecords():Unit=upgrade(2)
    @Test fun upgradeActualVersionThreeSchemaWithoutLosingRecords():Unit=upgrade(3)
    @Test fun upgradeActualVersionFourSchemaWithoutLosingRecords():Unit=upgrade(4)
    private fun upgrade(version:Int):Unit=runBlocking{
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val context=instrumentation.targetContext
        val name="migration-"+UUID.randomUUID()+".db"
        val path=context.getDatabasePath(name)
        requireNotNull(path.parentFile).mkdirs()
        val schema=instrumentation.context.assets.open("ru.epbloger.zaranee.data.ZaraneeDb/"+version+".json").bufferedReader().use{JSONObject(it.readText()).getJSONObject("database")}
        val old=Task(id="existing-task",title="Фильтр",mode=Mode.RELATIVE.name,anchor="2024-02-01",interval=30,unit="DAY",due="2024-03-02",category="Дом",reminderMinute=510,reminderLeadDays=7,revision=1,occurrence=1,assetId="existing-asset",notes="Старые данные")
        try{
            SQLiteDatabase.openOrCreateDatabase(path,null).use{db->
                val entities=schema.getJSONArray("entities")
                for(i in 0 until entities.length()){
                    val entity=entities.getJSONObject(i)
                    val table=entity.getString("tableName")
                    db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}",table))
                    entity.optJSONArray("indices")?.let{indices->
                        for(j in 0 until indices.length())db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}",table))
                    }
                }
                val setup=schema.getJSONArray("setupQueries")
                for(i in 0 until setup.length())db.execSQL(setup.getString(i))
                db.execSQL("INSERT INTO assets (id,title,model,counterUnit,archived,revision,serial,notes) VALUES ('existing-asset','Кувшин','','',0,0,'','')")
                val row=ContentValues().apply{
                    put("id",old.id);put("title",old.title);put("mode",old.mode);put("anchor",old.anchor);put("interval",old.interval);put("unit",old.unit);put("due",old.due);put("category",old.category);put("minutes",old.minutes);put("revision",old.revision);put("deleted",0);put("closed",0);put("weekdays","");put("assetId",old.assetId);put("paused",0);put("reminderMinute",510);put("reminderLeadDays",7);put("priority",1);put("strictDeadline",0);put("flexDays",0);put("notes",old.notes);put("checklist","");put("checkedMask",0L);put("occurrence",1L)
                }
                db.insertOrThrow("tasks",null,row)
                db.execSQL("INSERT INTO completions (id,taskId,title,completed,scheduled,nextDue,previousClosed,revision,minutes,category,assetId,skipped,note,checklist,previousCheckedMask) VALUES ('old-completion','existing-task','Фильтр','2024-02-01','2024-02-01','2024-03-02',0,1,10,'Дом','existing-asset',0,'','',0)")
                db.version=version
            }
            val db=Room.databaseBuilder(context,ZaraneeDb::class.java,name).addMigrations(MIGRATION_1_2,MIGRATION_2_3,MIGRATION_3_4,MIGRATION_4_5).build()
            try{
                val dao=db.tasks()
                assertEquals(old,dao.get(old.id))
                assertEquals("Кувшин",dao.getAsset("existing-asset")?.title)
                assertEquals("old-completion",dao.snapshot().completions.single().id)
                assertTrue(dao.snapshot().personalTemplates.isEmpty())
                val changed=old.copy(reminderExtraDays="30,0",followUpTitle="Купить новый фильтр",followUpDays=3)
                assertTrue(dao.edit(changed,1))
                val snapshot=dao.snapshot().normalized()
                assertEquals("30,0",snapshot.tasks.single().reminderExtraDays)
                assertEquals("Купить новый фильтр",snapshot.tasks.single().followUpTitle)
                assertEquals(3,snapshot.tasks.single().followUpDays)
                assertEquals(snapshot,BackupCodec.decode(BackupCodec.encode(snapshot)).normalized())
            }finally{db.close()}
        }finally{context.deleteDatabase(name)}
    }
}
