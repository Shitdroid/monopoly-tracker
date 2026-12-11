package com.monopolytracker.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        GameEntity::class,
        PlayerEntity::class,
        PropertyStateEntity::class,
        TransactionEntity::class,
        GameEventEntity::class,
        UndoEntryEntity::class
    ],
    version = 2,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun gameDao(): GameDao
    abstract fun playerDao(): PlayerDao
    abstract fun propertyStateDao(): PropertyStateDao
    abstract fun transactionDao(): TransactionDao
    abstract fun gameEventDao(): GameEventDao
    abstract fun undoDao(): UndoDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE games ADD COLUMN houseSaleFullPrice INTEGER NOT NULL DEFAULT 0")
            }
        }

        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "monopoly_tracker.db"
            ).addMigrations(MIGRATION_1_2).build().also { instance = it }
        }
    }
}
