package com.monopolytracker.domain.model

enum class GameStatus { ACTIVE, PAUSED, COMPLETED }

enum class DigitStyle { WESTERN, BANGLA }

enum class TokenColor(val hex: String) {
    RED("#D32F2F"),
    BLUE("#1565C0"),
    GREEN("#2E7D32"),
    YELLOW("#F9A825"),
    ORANGE("#EF6C00"),
    PURPLE("#6A1B9A"),
    PINK("#AD1457"),
    GREY("#455A64");

    companion object {
        fun fromName(name: String?): TokenColor = entries.firstOrNull { it.name == name } ?: RED
    }
}

data class Game(
    val id: Long,
    val name: String,
    val boardId: String,
    val boardDataVersion: Int,
    val status: GameStatus,
    val currentPlayerId: Long?,
    val freeParkingEnabled: Boolean,
    val freeParkingPot: Long,
    val enforceInventory: Boolean,
    val houseSaleFullPrice: Boolean,
    val housesInBank: Int,
    val hotelsInBank: Int,
    val digitStyle: DigitStyle,
    val turnNumber: Int,
    val createdAt: Long
)

data class Player(
    val id: Long,
    val gameId: Long,
    val seatIndex: Int,
    val name: String,
    val token: TokenColor,
    val cash: Long,
    val position: Int,
    val inJail: Boolean,
    val jailTurns: Int,
    val jailCards: Int,
    val bankrupt: Boolean
)

data class PropertyState(
    val gameId: Long,
    val spaceId: String,
    val ownerId: Long?,
    val mortgaged: Boolean,
    val houses: Int,
    val hotel: Boolean
) {
    val hasBuildings: Boolean
        get() = houses > 0 || hotel
}

enum class TransactionType {
    RENT, GO_SALARY, TAX, PURCHASE, MORTGAGE, UNMORTGAGE, REPAYMENT, JAIL_FINE,
    BUILDING, BUILDING_SALE, TRADE, FREE_PARKING_POT, POT_PAYOUT, CORRECTION, OTHER,
    LOAN, DEBT_COLLECTION
}

data class Debt(
    val id: Long,
    val gameId: Long,
    val creditorId: Long,
    val debtorId: Long,
    val amount: Long,
    val createdAt: Long
)

data class TransactionRecord(
    val id: Long,
    val gameId: Long,
    val groupId: String,
    val type: TransactionType,
    val fromPlayerId: Long?,
    val toPlayerId: Long?,
    val amount: Long,
    val spaceId: String?,
    val note: String,
    val createdAt: Long
)

enum class GameEventType {
    GAME_CREATED, MOVE, TURN_CHANGED, JAIL_ENTERED, JAIL_RELEASED, CARD_USED, CARD_CHANGED,
    PROPERTY_CHANGED, BANKRUPTCY_CHANGED, GAME_STATUS_CHANGED, POT_CHANGED, CASH_CORRECTED, MONEY_MOVED, UNDONE
}

data class GameEventRecord(
    val id: Long,
    val gameId: Long,
    val groupId: String,
    val type: GameEventType,
    val playerId: Long?,
    val spaceId: String?,
    val detail: String,
    val createdAt: Long
)

data class GameState(
    val game: Game,
    val board: BoardConfig,
    val players: List<Player>,
    val properties: Map<String, PropertyState>,
    val transactions: List<TransactionRecord>,
    val events: List<GameEventRecord>,
    val canUndo: Boolean,
    val debts: List<Debt> = emptyList()
) {
    val currentPlayer: Player?
        get() = players.firstOrNull { it.id == game.currentPlayerId }

    val activePlayers: List<Player>
        get() = players.filter { !it.bankrupt }.sortedBy { it.seatIndex }

    fun player(id: Long?): Player? = players.firstOrNull { it.id == id }

    fun property(spaceId: String): PropertyState =
        properties[spaceId] ?: PropertyState(game.id, spaceId, null, false, 0, false)

    fun ownerOf(spaceId: String): Player? = player(property(spaceId).ownerId)

    fun ownedByName(ownerId: Long): List<String> =
        properties.values.filter { it.ownerId == ownerId }.map { it.spaceId }

    fun bankruptPlayerCount(): Int = players.count { it.bankrupt }
}
