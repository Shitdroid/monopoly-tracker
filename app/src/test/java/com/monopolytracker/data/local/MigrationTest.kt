package com.monopolytracker.data.local

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class MigrationTest {

    private val context get() = RuntimeEnvironment.getApplication()
    private var database: AppDatabase? = null
    private var dbName = ""

    @Before
    fun setUp() {
        dbName = "migration-test-${System.nanoTime()}.db"
    }

    @After
    fun tearDown() {
        database?.close()
        context.deleteDatabase(dbName)
    }

    private fun createVersion1Database(name: String) {
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        val db = SQLiteDatabase.openOrCreateDatabase(file, null)
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `games` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, `boardId` TEXT NOT NULL, `boardDataVersion` INTEGER NOT NULL, " +
                "`status` TEXT NOT NULL, `currentPlayerId` INTEGER, `freeParkingEnabled` INTEGER NOT NULL, " +
                "`freeParkingPot` INTEGER NOT NULL, `enforceInventory` INTEGER NOT NULL, " +
                "`housesInBank` INTEGER NOT NULL, `hotelsInBank` INTEGER NOT NULL, `digitStyle` TEXT NOT NULL, " +
                "`turnNumber` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `players` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`gameId` INTEGER NOT NULL, `seatIndex` INTEGER NOT NULL, `name` TEXT NOT NULL, " +
                "`tokenColor` TEXT NOT NULL, `cash` INTEGER NOT NULL, `position` INTEGER NOT NULL, " +
                "`inJail` INTEGER NOT NULL, `jailTurns` INTEGER NOT NULL, `jailCards` INTEGER NOT NULL, " +
                "`bankrupt` INTEGER NOT NULL)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `property_states` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`gameId` INTEGER NOT NULL, `spaceId` TEXT NOT NULL, `ownerId` INTEGER, " +
                "`mortgaged` INTEGER NOT NULL, `houses` INTEGER NOT NULL, `hotel` INTEGER NOT NULL)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `transactions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`gameId` INTEGER NOT NULL, `groupId` TEXT NOT NULL, `type` TEXT NOT NULL, " +
                "`fromPlayerId` INTEGER, `toPlayerId` INTEGER, `amount` INTEGER NOT NULL, " +
                "`spaceId` TEXT, `note` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `game_events` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`gameId` INTEGER NOT NULL, `groupId` TEXT NOT NULL, `type` TEXT NOT NULL, " +
                "`playerId` INTEGER, `spaceId` TEXT, `detail` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `undo_entries` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`gameId` INTEGER NOT NULL, `groupId` TEXT NOT NULL, `label` TEXT NOT NULL, " +
                "`snapshot` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)"
        )
        db.execSQL(
            "INSERT INTO `games` (id, name, boardId, boardDataVersion, status, currentPlayerId, " +
                "freeParkingEnabled, freeParkingPot, enforceInventory, housesInBank, hotelsInBank, " +
                "digitStyle, turnNumber, createdAt, updatedAt) " +
                "VALUES (1, 'Old game', 'english_monopoly_classic_v1', 1, 'ACTIVE', 1, 0, 0, 0, 32, 12, " +
                "'WESTERN', 4, 10, 10)"
        )
        db.execSQL(
            "INSERT INTO `players` (id, gameId, seatIndex, name, tokenColor, cash, position, inJail, " +
                "jailTurns, jailCards, bankrupt) VALUES (1, 1, 0, 'Alice', 'RED', 1200, 5, 0, 0, 0, 0)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_players_gameId` ON `players` (`gameId`)")
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_property_states_gameId_spaceId` " +
                "ON `property_states` (`gameId`, `spaceId`)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_gameId` ON `transactions` (`gameId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_groupId` ON `transactions` (`groupId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_game_events_gameId` ON `game_events` (`gameId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_game_events_groupId` ON `game_events` (`groupId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_undo_entries_gameId` ON `undo_entries` (`gameId`)")
        db.version = 1
        db.close()
    }

    private fun openMigrated(): AppDatabase {
        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(*AppDatabase.MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        database = db
        return db
    }

    @Test
    fun `migration from version 1 to 3 keeps data and adds the missing parts`() {
        createVersion1Database(dbName)
        val db = openMigrated()

        val game = runBlocking { db.gameDao().get(1L) }
        assertNotNull(game)
        assertEquals("Old game", game!!.name)
        assertEquals(4, game.turnNumber)
        // Added by migration 1 to 2.
        assertEquals(false, game.houseSaleFullPrice)
        val players = runBlocking { db.playerDao().getForGame(1L) }
        assertEquals(1, players.size)
        assertEquals("Alice", players.first().name)

        // Added by migration 2 to 3: the debts table works.
        val debtId = runBlocking {
            db.debtDao().insert(
                DebtEntity(gameId = 1L, creditorId = 1L, debtorId = 2L, amount = 50, createdAt = 1L)
            )
        }
        val debts = runBlocking { db.debtDao().getForGame(1L) }
        assertEquals(1, debts.size)
        assertTrue(debtId > 0)
        assertEquals(50L, debts.first().amount)

        val version = db.openHelper.readableDatabase.version
        assertEquals(3, version)
    }

    @Test
    fun `migration from version 2 to 3 adds debts and keeps the sale setting`() {
        createVersion1Database(dbName)
        // Move the file to version 2 with the house sale column, as migration 1 to 2 does.
        val file = context.getDatabasePath(dbName)
        val raw = SQLiteDatabase.openOrCreateDatabase(file, null)
        raw.execSQL("ALTER TABLE games ADD COLUMN houseSaleFullPrice INTEGER NOT NULL DEFAULT 0")
        raw.execSQL("UPDATE games SET houseSaleFullPrice = 1 WHERE id = 1")
        raw.version = 2
        raw.close()

        val db = openMigrated()

        val game = runBlocking { db.gameDao().get(1L) }
        assertEquals(true, game!!.houseSaleFullPrice)
        val debtId = runBlocking {
            db.debtDao().insert(
                DebtEntity(gameId = 1L, creditorId = 1L, debtorId = 1L, amount = 10, createdAt = 1L)
            )
        }
        assertTrue(debtId > 0)
        assertEquals(3, db.openHelper.readableDatabase.version)
    }
}
