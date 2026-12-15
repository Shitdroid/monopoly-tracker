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
        DebtEntity::class,
        UndoEntryEntity::class
    ],
    version = 3,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun gameDao(): GameDao
    abstract fun playerDao(): PlayerDao
    abstract fun propertyStateDao(): PropertyStateDao
    abstract fun transactionDao(): TransactionDao
    abstract fun gameEventDao(): GameEventDao
    abstract fun debtDao(): DebtDao
    abstract fun undoDao(): UndoDao

    companion object {
        internal val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE games ADD COLUMN houseSaleFullPrice INTEGER NOT NULL DEFAULT 0")
            }
        }

        internal val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS debts (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "gameId INTEGER NOT NULL, creditorId INTEGER NOT NULL, " +
                        "debtorId INTEGER NOT NULL, amount INTEGER NOT NULL, " +
                        "createdAt INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_debts_gameId ON debts (gameId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_debts_debtorId ON debts (debtorId)")
            }
        }

        internal val MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3)

        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "monopoly_tracker.db"
            ).addMigrations(*MIGRATIONS).build().also { instance = it }
        }
    }
}
