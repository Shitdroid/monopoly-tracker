package com.monopolytracker.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.monopolytracker.domain.model.Debt
import com.monopolytracker.domain.model.DigitStyle
import com.monopolytracker.domain.model.Game
import com.monopolytracker.domain.model.GameEventRecord
import com.monopolytracker.domain.model.GameEventType
import com.monopolytracker.domain.model.GameStatus
import com.monopolytracker.domain.model.Player
import com.monopolytracker.domain.model.PropertyState
import com.monopolytracker.domain.model.TokenColor
import com.monopolytracker.domain.model.TransactionRecord
import com.monopolytracker.domain.model.TransactionType

@Entity(tableName = "games")
data class GameEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val boardId: String,
    val boardDataVersion: Int,
    val status: String,
    val currentPlayerId: Long?,
    val freeParkingEnabled: Boolean,
    val freeParkingPot: Long,
    val enforceInventory: Boolean,
    val houseSaleFullPrice: Boolean = false,
    val housesInBank: Int,
    val hotelsInBank: Int,
    val digitStyle: String,
    val turnNumber: Int,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(tableName = "players", indices = [Index("gameId")])
data class PlayerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val gameId: Long,
    val seatIndex: Int,
    val name: String,
    val tokenColor: String,
    val cash: Long,
    val position: Int,
    val inJail: Boolean,
    val jailTurns: Int,
    val jailCards: Int,
    val bankrupt: Boolean
)

@Entity(tableName = "property_states", indices = [Index(value = ["gameId", "spaceId"], unique = true)])
data class PropertyStateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val gameId: Long,
    val spaceId: String,
    val ownerId: Long?,
    val mortgaged: Boolean,
    val houses: Int,
    val hotel: Boolean
)

@Entity(tableName = "transactions", indices = [Index("gameId"), Index("groupId")])
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val gameId: Long,
    val groupId: String,
    val type: String,
    val fromPlayerId: Long?,
    val toPlayerId: Long?,
    val amount: Long,
    val spaceId: String?,
    val note: String,
    val createdAt: Long
)

@Entity(tableName = "game_events", indices = [Index("gameId"), Index("groupId")])
data class GameEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val gameId: Long,
    val groupId: String,
    val type: String,
    val playerId: Long?,
    val spaceId: String?,
    val detail: String,
    val createdAt: Long
)

@Entity(tableName = "debts", indices = [Index("gameId"), Index("debtorId")])
data class DebtEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val gameId: Long,
    val creditorId: Long,
    val debtorId: Long,
    val amount: Long,
    val createdAt: Long
)

@Entity(tableName = "undo_entries", indices = [Index("gameId")])
data class UndoEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val gameId: Long,
    val groupId: String,
    val label: String,
    val snapshot: String,
    val createdAt: Long
)

fun GameEntity.toDomain(): Game = Game(
    id = id,
    name = name,
    boardId = boardId,
    boardDataVersion = boardDataVersion,
    status = runCatching { GameStatus.valueOf(status) }.getOrDefault(GameStatus.ACTIVE),
    currentPlayerId = currentPlayerId,
    freeParkingEnabled = freeParkingEnabled,
    freeParkingPot = freeParkingPot,
    enforceInventory = enforceInventory,
    houseSaleFullPrice = houseSaleFullPrice,
    housesInBank = housesInBank,
    hotelsInBank = hotelsInBank,
    digitStyle = runCatching { DigitStyle.valueOf(digitStyle) }.getOrDefault(DigitStyle.WESTERN),
    turnNumber = turnNumber,
    createdAt = createdAt
)

fun PlayerEntity.toDomain(): Player = Player(
    id = id,
    gameId = gameId,
    seatIndex = seatIndex,
    name = name,
    token = TokenColor.fromName(tokenColor),
    cash = cash,
    position = position,
    inJail = inJail,
    jailTurns = jailTurns,
    jailCards = jailCards,
    bankrupt = bankrupt
)

fun PropertyStateEntity.toDomain(): PropertyState = PropertyState(
    gameId = gameId,
    spaceId = spaceId,
    ownerId = ownerId,
    mortgaged = mortgaged,
    houses = houses,
    hotel = hotel
)

fun TransactionEntity.toDomain(): TransactionRecord = TransactionRecord(
    id = id,
    gameId = gameId,
    groupId = groupId,
    type = runCatching { TransactionType.valueOf(type) }.getOrDefault(TransactionType.OTHER),
    fromPlayerId = fromPlayerId,
    toPlayerId = toPlayerId,
    amount = amount,
    spaceId = spaceId,
    note = note,
    createdAt = createdAt
)

fun DebtEntity.toDomain(): Debt = Debt(
    id = id,
    gameId = gameId,
    creditorId = creditorId,
    debtorId = debtorId,
    amount = amount,
    createdAt = createdAt
)

fun GameEventEntity.toDomain(): GameEventRecord = GameEventRecord(
    id = id,
    gameId = gameId,
    groupId = groupId,
    type = runCatching { GameEventType.valueOf(type) }.getOrDefault(GameEventType.TURN_CHANGED),
    playerId = playerId,
    spaceId = spaceId,
    detail = detail,
    createdAt = createdAt
)
