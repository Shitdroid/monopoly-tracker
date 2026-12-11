package com.monopolytracker.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface GameDao {
    @Insert
    suspend fun insert(entity: GameEntity): Long

    @Update
    suspend fun update(entity: GameEntity)

    @Query("SELECT * FROM games ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<GameEntity>>

    @Query("SELECT * FROM games WHERE id = :gameId")
    fun observe(gameId: Long): Flow<GameEntity?>

    @Query("SELECT * FROM games WHERE id = :gameId")
    suspend fun get(gameId: Long): GameEntity?

    @Query("DELETE FROM games WHERE id = :gameId")
    suspend fun delete(gameId: Long)
}

@Dao
interface PlayerDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(players: List<PlayerEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(player: PlayerEntity): Long

    @Query("SELECT * FROM players WHERE gameId = :gameId ORDER BY seatIndex")
    fun observeForGame(gameId: Long): Flow<List<PlayerEntity>>

    @Query("SELECT * FROM players WHERE gameId = :gameId ORDER BY seatIndex")
    suspend fun getForGame(gameId: Long): List<PlayerEntity>

    @Query("SELECT * FROM players WHERE id = :playerId")
    suspend fun get(playerId: Long): PlayerEntity?

    @Query("UPDATE players SET cash = :cash WHERE id = :playerId")
    suspend fun setCash(playerId: Long, cash: Long)

    @Query("UPDATE players SET position = :position WHERE id = :playerId")
    suspend fun setPosition(playerId: Long, position: Int)

    @Query("UPDATE players SET inJail = :inJail, jailTurns = :jailTurns WHERE id = :playerId")
    suspend fun setJail(playerId: Long, inJail: Boolean, jailTurns: Int)

    @Query("UPDATE players SET jailCards = :cards WHERE id = :playerId")
    suspend fun setJailCards(playerId: Long, cards: Int)

    @Query("UPDATE players SET bankrupt = :bankrupt WHERE id = :playerId")
    suspend fun setBankrupt(playerId: Long, bankrupt: Boolean)

    @Query("DELETE FROM players WHERE gameId = :gameId")
    suspend fun deleteForGame(gameId: Long)
}

@Dao
interface PropertyStateDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(properties: List<PropertyStateEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(property: PropertyStateEntity): Long

    @Query("SELECT * FROM property_states WHERE gameId = :gameId")
    fun observeForGame(gameId: Long): Flow<List<PropertyStateEntity>>

    @Query("SELECT * FROM property_states WHERE gameId = :gameId")
    suspend fun getForGame(gameId: Long): List<PropertyStateEntity>

    @Query(
        "UPDATE property_states SET ownerId = :ownerId, mortgaged = :mortgaged, houses = :houses, " +
            "hotel = :hotel WHERE gameId = :gameId AND spaceId = :spaceId"
    )
    suspend fun updateState(
        gameId: Long,
        spaceId: String,
        ownerId: Long?,
        mortgaged: Boolean,
        houses: Int,
        hotel: Boolean
    )

    @Query("DELETE FROM property_states WHERE gameId = :gameId")
    suspend fun deleteForGame(gameId: Long)
}

@Dao
interface TransactionDao {
    @Insert
    suspend fun insert(transaction: TransactionEntity): Long

    @Query("SELECT * FROM transactions WHERE gameId = :gameId ORDER BY id DESC LIMIT :limit")
    fun observeForGame(gameId: Long, limit: Int = 200): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE gameId = :gameId ORDER BY id DESC LIMIT :limit")
    suspend fun getForGame(gameId: Long, limit: Int = 200): List<TransactionEntity>

    @Query("DELETE FROM transactions WHERE groupId = :groupId")
    suspend fun deleteGroup(groupId: String)

    @Query("DELETE FROM transactions WHERE gameId = :gameId")
    suspend fun deleteForGame(gameId: Long)
}

@Dao
interface GameEventDao {
    @Insert
    suspend fun insert(event: GameEventEntity): Long

    @Query("SELECT * FROM game_events WHERE gameId = :gameId ORDER BY id DESC LIMIT 200")
    fun observeForGame(gameId: Long): Flow<List<GameEventEntity>>

    @Query("SELECT * FROM game_events WHERE gameId = :gameId ORDER BY id ASC LIMIT :limit")
    suspend fun getForGame(gameId: Long, limit: Int = 2000): List<GameEventEntity>

    @Query("DELETE FROM game_events WHERE groupId = :groupId")
    suspend fun deleteGroup(groupId: String)

    @Query("DELETE FROM game_events WHERE gameId = :gameId")
    suspend fun deleteForGame(gameId: Long)
}

@Dao
interface DebtDao {
    @Insert
    suspend fun insert(debt: DebtEntity): Long

    @Query("SELECT * FROM debts WHERE gameId = :gameId ORDER BY id")
    fun observeForGame(gameId: Long): Flow<List<DebtEntity>>

    @Query("SELECT * FROM debts WHERE gameId = :gameId ORDER BY id")
    suspend fun getForGame(gameId: Long): List<DebtEntity>

    @Query("SELECT * FROM debts WHERE id = :debtId")
    suspend fun get(debtId: Long): DebtEntity?

    @Query("UPDATE debts SET amount = :amount WHERE id = :debtId")
    suspend fun setAmount(debtId: Long, amount: Long)

    @Query("UPDATE debts SET creditorId = :creditorId WHERE id = :debtId")
    suspend fun setCreditor(debtId: Long, creditorId: Long)

    @Query("DELETE FROM debts WHERE id = :debtId")
    suspend fun delete(debtId: Long)

    @Query("DELETE FROM debts WHERE gameId = :gameId")
    suspend fun deleteForGame(gameId: Long)
}

@Dao
interface UndoDao {
    @Insert
    suspend fun insert(entry: UndoEntryEntity): Long

    @Query("SELECT * FROM undo_entries WHERE gameId = :gameId ORDER BY id DESC LIMIT 1")
    fun observeLatest(gameId: Long): Flow<UndoEntryEntity?>

    @Query("SELECT * FROM undo_entries WHERE gameId = :gameId ORDER BY id DESC LIMIT 1")
    suspend fun latest(gameId: Long): UndoEntryEntity?

    @Query("DELETE FROM undo_entries WHERE id = :id")
    suspend fun delete(id: Long)

    @Query(
        "DELETE FROM undo_entries WHERE gameId = :gameId AND id NOT IN " +
            "(SELECT id FROM undo_entries WHERE gameId = :gameId ORDER BY id DESC LIMIT :keep)"
    )
    suspend fun prune(gameId: Long, keep: Int)

    @Query("DELETE FROM undo_entries WHERE gameId = :gameId")
    suspend fun deleteForGame(gameId: Long)
}
