package ru.epbloger.zaranee.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Preserve all existing records; old reminders retain their original single stage. */
val MIGRATION_1_2=object:Migration(1,2){
    override fun migrate(db:SupportSQLiteDatabase){
        db.execSQL("ALTER TABLE tasks ADD COLUMN reminderExtraDays TEXT")
    }
}
