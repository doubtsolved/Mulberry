package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.local.dao.BookDao
import com.example.data.local.dao.ScheduleDao
import com.example.data.local.dao.SnipDao
import com.example.data.local.entities.BookEntity
import com.example.data.local.entities.DailyScheduleEntity
import com.example.data.local.entities.SnipEntity

@Database(
    entities = [
        BookEntity::class,
        DailyScheduleEntity::class,
        SnipEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class MulberryDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun scheduleDao(): ScheduleDao
    abstract fun snipDao(): SnipDao

    companion object {
        @Volatile
        private var INSTANCE: MulberryDatabase? = null

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE books ADD COLUMN previewUrlsCsv TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): MulberryDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    MulberryDatabase::class.java,
                    "mulberry_ephemeral_db.db"
                )
                    .addMigrations(MIGRATION_2_3)
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
