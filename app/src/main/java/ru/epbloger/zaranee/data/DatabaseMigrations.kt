package ru.epbloger.zaranee.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Preserve all existing records; old reminders retain their original single stage. */
val MIGRATION_1_2=object:Migration(1,2){
    override fun migrate(db:SupportSQLiteDatabase){
        db.execSQL("ALTER TABLE tasks ADD COLUMN reminderExtraDays TEXT")
    }
}

/** Add independent reusable templates and completion-linked follow-up tasks. */
val MIGRATION_2_3=object:Migration(2,3){
    override fun migrate(db:SupportSQLiteDatabase){
        db.execSQL("ALTER TABLE tasks ADD COLUMN followUpTitle TEXT")
        db.execSQL("ALTER TABLE tasks ADD COLUMN followUpDays INTEGER")
        db.execSQL("ALTER TABLE completions ADD COLUMN createdFollowUpId TEXT")
        db.execSQL("CREATE TABLE IF NOT EXISTS `personal_templates` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `taskJson` TEXT NOT NULL, PRIMARY KEY(`id`))")
    }
}

/** Nullable columns preserve every older task and completion verbatim. */
val MIGRATION_3_4=object:Migration(3,4){
    override fun migrate(db:SupportSQLiteDatabase){
        db.execSQL("ALTER TABLE tasks ADD COLUMN intradayTimes TEXT")
        db.execSQL("ALTER TABLE completions ADD COLUMN scheduledMinute INTEGER")
    }
}

/** Add nullable goal, historical mark and asset metadata without changing existing records. */
val MIGRATION_4_5=object:Migration(4,5){
    override fun migrate(db:SupportSQLiteDatabase){
        db.execSQL("ALTER TABLE tasks ADD COLUMN goalTarget INTEGER")
        db.execSQL("ALTER TABLE tasks ADD COLUMN goalLabel TEXT")
        db.execSQL("ALTER TABLE completions ADD COLUMN goalAmount INTEGER")
        db.execSQL("ALTER TABLE completions ADD COLUMN goalLabel TEXT")
        db.execSQL("ALTER TABLE completions ADD COLUMN goalPeriodUnit TEXT")
        db.execSQL("ALTER TABLE completions ADD COLUMN markedMinute INTEGER")
        db.execSQL("ALTER TABLE assets ADD COLUMN storagePlace TEXT")
        db.execSQL("ALTER TABLE assets ADD COLUMN consumables TEXT")
        db.execSQL("ALTER TABLE assets ADD COLUMN partNumber TEXT")
    }
}
