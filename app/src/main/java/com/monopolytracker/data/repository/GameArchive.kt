package com.monopolytracker.data.repository

import com.monopolytracker.data.local.DebtEntity
import com.monopolytracker.data.local.GameEntity
import com.monopolytracker.data.local.GameEventEntity
import com.monopolytracker.data.local.PlayerEntity
import com.monopolytracker.data.local.PropertyStateEntity
import com.monopolytracker.data.local.TransactionEntity
import org.json.JSONArray
import org.json.JSONObject

internal data class ArchivePlayer(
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

internal data class ArchiveProperty(
    val spaceId: String,
    val ownerSeat: Int?,
    val mortgaged: Boolean,
    val houses: Int,
    val hotel: Boolean
)

internal data class ArchiveDebt(
    val creditorSeat: Int?,
    val debtorSeat: Int?,
    val amount: Long,
    val createdAt: Long
)

/** One thing the import changed or dropped. [detail] is a space name, player name or field name. */
enum class ImportIssueCode {
    DUPLICATE_SEAT,
    INVALID_PLAYER,
    INVALID_POSITION,
    UNKNOWN_SPACE,
    DUPLICATE_PROPERTY,
    UNKNOWN_OWNER,
    INVALID_BUILDINGS,
    BUILDINGS_NOT_ALLOWED,
    BUILDINGS_WITHOUT_MONOPOLY,
    MORTGAGED_WITH_BUILDINGS,
    MORTGAGED_WITHOUT_OWNER,
    BUILDINGS_WITHOUT_OWNER,
    INVALID_DEBT,
    INVALID_TRANSACTION,
    INVALID_EVENT,
    INVALID_GAME_FIELD
}

data class ImportIssue(val code: ImportIssueCode, val detail: String = "")

data class ImportReport(val gameId: Long, val issues: List<ImportIssue>)

internal data class ArchiveTransaction(
    val groupId: String,
    val type: String,
    val fromSeat: Int?,
    val toSeat: Int?,
    val amount: Long,
    val spaceId: String?,
    val note: String,
    val createdAt: Long
)

internal data class ArchiveEvent(
    val groupId: String,
    val type: String,
    val playerSeat: Int?,
    val spaceId: String?,
    val detail: String,
    val createdAt: Long
)

internal data class GameArchive(
    val name: String,
    val boardId: String,
    val boardDataVersion: Int,
    val status: String,
    val currentPlayerSeat: Int?,
    val freeParkingEnabled: Boolean,
    val freeParkingPot: Long,
    val enforceInventory: Boolean,
    val houseSaleFullPrice: Boolean,
    val housesInBank: Int,
    val hotelsInBank: Int,
    val digitStyle: String,
    val turnNumber: Int,
    val createdAt: Long,
    val players: List<ArchivePlayer>,
    val properties: List<ArchiveProperty>,
    val debts: List<ArchiveDebt>,
    val transactions: List<ArchiveTransaction>,
    val events: List<ArchiveEvent>
)

/**
 * Reads and writes a single game as a JSON file. Player ids become seat numbers,
 * so the file keeps its meaning when it is imported into another database.
 */
internal object GameArchiveCodec {

    const val FORMAT = "monopoly-tracker-game"
    const val VERSION = 1

    fun encode(
        game: GameEntity,
        players: List<PlayerEntity>,
        properties: List<PropertyStateEntity>,
        debts: List<DebtEntity>,
        transactions: List<TransactionEntity>,
        events: List<GameEventEntity>
    ): String {
        val seatById = players.associate { it.id to it.seatIndex }
        fun seat(id: Long?): Any = id?.let { seatById[it] } ?: JSONObject.NULL

        val playersJson = JSONArray()
        players.forEach { player ->
            playersJson.put(
                JSONObject().apply {
                    put("seatIndex", player.seatIndex)
                    put("name", player.name)
                    put("tokenColor", player.tokenColor)
                    put("cash", player.cash)
                    put("position", player.position)
                    put("inJail", player.inJail)
                    put("jailTurns", player.jailTurns)
                    put("jailCards", player.jailCards)
                    put("bankrupt", player.bankrupt)
                }
            )
        }
        val propertiesJson = JSONArray()
        properties.forEach { property ->
            propertiesJson.put(
                JSONObject().apply {
                    put("spaceId", property.spaceId)
                    put("ownerSeat", seat(property.ownerId))
                    put("mortgaged", property.mortgaged)
                    put("houses", property.houses)
                    put("hotel", property.hotel)
                }
            )
        }
        val debtsJson = JSONArray()
        debts.forEach { debt ->
            debtsJson.put(
                JSONObject().apply {
                    put("creditorSeat", seatById[debt.creditorId] ?: JSONObject.NULL)
                    put("debtorSeat", seatById[debt.debtorId] ?: JSONObject.NULL)
                    put("amount", debt.amount)
                    put("createdAt", debt.createdAt)
                }
            )
        }
        val transactionsJson = JSONArray()
        transactions.forEach { item ->
            transactionsJson.put(
                JSONObject().apply {
                    put("groupId", item.groupId)
                    put("type", item.type)
                    put("fromSeat", seat(item.fromPlayerId))
                    put("toSeat", seat(item.toPlayerId))
                    put("amount", item.amount)
                    put("spaceId", item.spaceId ?: JSONObject.NULL)
                    put("note", item.note)
                    put("createdAt", item.createdAt)
                }
            )
        }
        val eventsJson = JSONArray()
        events.forEach { event ->
            eventsJson.put(
                JSONObject().apply {
                    put("groupId", event.groupId)
                    put("type", event.type)
                    put("playerSeat", seat(event.playerId))
                    put("spaceId", event.spaceId ?: JSONObject.NULL)
                    put("detail", event.detail)
                    put("createdAt", event.createdAt)
                }
            )
        }

        return JSONObject().apply {
            put("format", FORMAT)
            put("version", VERSION)
            put("exportedAt", System.currentTimeMillis())
            put("name", game.name)
            put("boardId", game.boardId)
            put("boardDataVersion", game.boardDataVersion)
            put("status", game.status)
            put("currentPlayerSeat", seat(game.currentPlayerId))
            put("freeParkingEnabled", game.freeParkingEnabled)
            put("freeParkingPot", game.freeParkingPot)
            put("enforceInventory", game.enforceInventory)
            put("houseSaleFullPrice", game.houseSaleFullPrice)
            put("housesInBank", game.housesInBank)
            put("hotelsInBank", game.hotelsInBank)
            put("digitStyle", game.digitStyle)
            put("turnNumber", game.turnNumber)
            put("createdAt", game.createdAt)
            put("players", playersJson)
            put("properties", propertiesJson)
            put("debts", debtsJson)
            put("transactions", transactionsJson)
            put("events", eventsJson)
        }.toString(2)
    }

    /**
     * Reads a game file. Entries that cannot be parsed are added to [issues] and skipped,
     * so one bad entry does not stop the whole import.
     */
    fun decode(json: String, issues: MutableList<ImportIssue> = mutableListOf()): GameArchive {
        val root = runCatching { JSONObject(json) }.getOrElse {
            throw IllegalArgumentException("The file is not valid JSON")
        }
        require(root.optString("format") == FORMAT) { "This file is not a Monopoly Tracker game" }
        val version = root.optInt("version", 1)
        require(version <= VERSION) { "This game file needs a newer app version" }

        val playersJson = root.optJSONArray("players") ?: JSONArray()
        val players = (0 until playersJson.length()).mapNotNull { index ->
            runCatching {
                val item = playersJson.getJSONObject(index)
                val seat = item.optInt("seatIndex", -1)
                require(seat >= 0) { "Missing seat" }
                ArchivePlayer(
                    seatIndex = seat,
                    name = item.optString("name", "Player ${seat + 1}"),
                    tokenColor = item.optString("tokenColor", "RED"),
                    cash = item.optLong("cash", 0),
                    position = item.optInt("position", 0),
                    inJail = item.optBoolean("inJail", false),
                    jailTurns = item.optInt("jailTurns", 0),
                    jailCards = item.optInt("jailCards", 0),
                    bankrupt = item.optBoolean("bankrupt", false)
                )
            }.onFailure {
                issues += ImportIssue(ImportIssueCode.INVALID_PLAYER)
            }.getOrNull()
        }.sortedBy { it.seatIndex }
        require(players.isNotEmpty()) { "The file has no players" }

        val properties = root.optJSONArray("properties").optionalObjects().mapNotNull { item ->
            val spaceId = item.optString("spaceId").takeIf { it.isNotBlank() }
            if (spaceId == null) {
                issues += ImportIssue(ImportIssueCode.UNKNOWN_SPACE, "")
                return@mapNotNull null
            }
            ArchiveProperty(
                spaceId = spaceId,
                ownerSeat = item.optSeat("ownerSeat"),
                mortgaged = item.optBoolean("mortgaged", false),
                houses = item.optInt("houses", 0),
                hotel = item.optBoolean("hotel", false)
            )
        }
        val debts = root.optJSONArray("debts").optionalObjects().map { item ->
            ArchiveDebt(
                creditorSeat = item.optSeat("creditorSeat"),
                debtorSeat = item.optSeat("debtorSeat"),
                amount = item.optLong("amount", 0),
                createdAt = item.optLong("createdAt", 0)
            )
        }
        val transactions = root.optJSONArray("transactions").optionalObjects().map { item ->
            ArchiveTransaction(
                groupId = item.optString("groupId"),
                type = item.optString("type"),
                fromSeat = item.optSeat("fromSeat"),
                toSeat = item.optSeat("toSeat"),
                amount = item.optLong("amount", 0),
                spaceId = item.optText("spaceId"),
                note = item.optString("note"),
                createdAt = item.optLong("createdAt", 0)
            )
        }
        val events = root.optJSONArray("events").optionalObjects().map { item ->
            ArchiveEvent(
                groupId = item.optString("groupId"),
                type = item.optString("type"),
                playerSeat = item.optSeat("playerSeat"),
                spaceId = item.optText("spaceId"),
                detail = item.optString("detail"),
                createdAt = item.optLong("createdAt", 0)
            )
        }

        val boardId = root.optString("boardId")
        require(boardId.isNotBlank()) { "This file is not a Monopoly Tracker game" }
        return GameArchive(
            name = root.optString("name"),
            boardId = boardId,
            boardDataVersion = root.optInt("boardDataVersion", 0),
            status = root.optString("status", "ACTIVE"),
            currentPlayerSeat = root.optSeat("currentPlayerSeat"),
            freeParkingEnabled = root.optBoolean("freeParkingEnabled", false),
            freeParkingPot = root.optLong("freeParkingPot", 0),
            enforceInventory = root.optBoolean("enforceInventory", false),
            houseSaleFullPrice = root.optBoolean("houseSaleFullPrice", false),
            housesInBank = root.optInt("housesInBank", 0),
            hotelsInBank = root.optInt("hotelsInBank", 0),
            digitStyle = root.optString("digitStyle", "WESTERN"),
            turnNumber = root.optInt("turnNumber", 1),
            createdAt = root.optLong("createdAt", 0),
            players = players,
            properties = properties,
            debts = debts,
            transactions = transactions,
            events = events
        )
    }

    private fun JSONArray?.optionalObjects(): List<JSONObject> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { runCatching { optJSONObject(it) }.getOrNull() }
    }

    private fun JSONObject.optSeat(name: String): Int? =
        if (!has(name) || isNull(name)) null else optInt(name).takeIf { optInt(name, -1) >= 0 }

    private fun JSONObject.optText(name: String): String? =
        if (!has(name) || isNull(name)) null else optString(name).takeIf { it.isNotBlank() }
}
