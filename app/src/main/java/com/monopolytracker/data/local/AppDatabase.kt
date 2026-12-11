package com.monopolytracker.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        GameEntity::class,
        PlayerEntity::class,
        PropertyStateEntity::class,
        TransactionEntity::class,
        GameEventEntity::class,
        UndoEntryEntity::class
    ],
    version = 1,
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
        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "monopoly_tracker.db"
            ).build().also { instance = it }
        }
    }
}
