package com.monopolytracker.data.repository

import androidx.room.withTransaction
import com.monopolytracker.data.board.BoardRepository
import com.monopolytracker.data.local.AppDatabase
import com.monopolytracker.data.local.DebtEntity
import com.monopolytracker.data.local.GameEntity
import com.monopolytracker.data.local.GameEventEntity
import com.monopolytracker.data.local.PlayerEntity
import com.monopolytracker.data.local.PropertyStateEntity
import com.monopolytracker.data.local.TransactionEntity
import com.monopolytracker.data.local.UndoEntryEntity
import com.monopolytracker.data.local.toDomain
import com.monopolytracker.domain.model.BoardConfig
import com.monopolytracker.domain.model.BoardSpace
import com.monopolytracker.domain.model.DigitStyle
import com.monopolytracker.domain.model.Game
import com.monopolytracker.domain.model.GameEventType
import com.monopolytracker.domain.model.GameState
import com.monopolytracker.domain.model.GameStatus
import com.monopolytracker.domain.model.Player
import com.monopolytracker.domain.model.PropertyState
import com.monopolytracker.domain.model.SpaceType
import com.monopolytracker.domain.model.TokenColor
import com.monopolytracker.domain.model.TransactionType
import com.monopolytracker.domain.rules.BuildDirection
import com.monopolytracker.domain.rules.GroupBuildCalculator
import com.monopolytracker.domain.rules.GroupBuildPlan
import com.monopolytracker.domain.rules.IssueSeverity
import com.monopolytracker.domain.rules.RentBlockReason
import com.monopolytracker.domain.rules.RentCalculator
import com.monopolytracker.domain.rules.StateValidator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.util.UUID

data class NewPlayerInput(
    val name: String,
    val token: TokenColor,
    val startingCash: Long
)

data class NewGameInput(
    val name: String,
    val boardId: String,
    val players: List<NewPlayerInput>,
    val startingPlayerIndex: Int,
    val freeParkingEnabled: Boolean,
    val enforceInventory: Boolean,
    val houseSaleFullPrice: Boolean,
    val digitStyle: DigitStyle
)

data class ExistingPlayerInput(
    val name: String,
    val token: TokenColor,
    val cash: Long,
    val position: Int,
    val inJail: Boolean,
    val jailTurns: Int,
    val jailCards: Int,
    val bankrupt: Boolean
)

data class ExistingPropertyInput(
    val spaceId: String,
    val ownerIndex: Int?,
    val mortgaged: Boolean,
    val houses: Int,
    val hotel: Boolean
)

data class ExistingGameInput(
    val name: String,
    val boardId: String,
    val players: List<ExistingPlayerInput>,
    val properties: List<ExistingPropertyInput>,
    val currentPlayerIndex: Int,
    val freeParkingEnabled: Boolean,
    val freeParkingPot: Long,
    val enforceInventory: Boolean,
    val houseSaleFullPrice: Boolean,
    val housesInBank: Int,
    val hotelsInBank: Int,
    val digitStyle: DigitStyle
)

data class PropertyChange(
    val spaceId: String,
    val ownerId: Long?,
    val mortgaged: Boolean,
    val houses: Int,
    val hotel: Boolean,
    val recordMoney: Boolean,
    val allowOverride: Boolean,
    val allowNegative: Boolean = false
)

/**
 * Thrown when a payment would take a player's cash below zero and the caller did not
 * allow it. The UI shows a confirmation and repeats the action with `allowNegative = true`.
 */
class NegativeCashError(
    val playerId: Long,
    val playerName: String,
    val cash: Long,
    val payment: Long
) : IllegalStateException("Cash would go below zero") {
    val shortfall: Long get() = payment - cash
}

enum class JailReleaseMethod { PAID_FINE, USED_CARD, ROLLED_DOUBLES, FORCED }

sealed interface RentOutcome {
    data class Recorded(val amount: Long) : RentOutcome
    data class Blocked(val reason: RentBlockReason) : RentOutcome
    data object NeedsDiceTotal : RentOutcome
    data class InsufficientCash(val amount: Long, val available: Long) : RentOutcome
    data class Failed(val message: String) : RentOutcome
}

data class MoneyMove(
    val fromPlayerId: Long?,
    val toPlayerId: Long?,
    val amount: Long,
    val type: TransactionType,
    val note: String
)

data class TradeOffer(
    val fromPlayerId: Long,
    val toPlayerId: Long,
    val fromProperties: List<String>,
    val toProperties: List<String>,
    val fromCash: Long,
    val toCash: Long
)

class GameRepository(
    private val database: AppDatabase,
    private val boards: BoardRepository
) {
    private val gameDao = database.gameDao()
    private val playerDao = database.playerDao()
    private val propertyDao = database.propertyStateDao()
    private val transactionDao = database.transactionDao()
    private val eventDao = database.gameEventDao()
    private val debtDao = database.debtDao()
    private val undoDao = database.undoDao()

    fun observeGames(): Flow<List<Game>> =
        gameDao.observeAll().map { games -> games.map { it.toDomain() } }

    fun observeGameState(gameId: Long): Flow<GameState?> {
        val history = combine(
            eventDao.observeForGame(gameId),
            debtDao.observeForGame(gameId)
        ) { events, debts -> events to debts }
        val combined = combine(
            gameDao.observe(gameId),
            playerDao.observeForGame(gameId),
            propertyDao.observeForGame(gameId),
            transactionDao.observeForGame(gameId),
            history
        ) { game, players, properties, transactions, log ->
            if (game == null) return@combine null
            val board = boards.loadOrNull(game.boardId) ?: return@combine null
            GameState(
                game = game.toDomain(),
                board = board,
                players = players.map { it.toDomain() },
                properties = properties.associate { it.spaceId to it.toDomain() },
                transactions = transactions.map { it.toDomain() },
                events = log.first.map { it.toDomain() },
                canUndo = false,
                debts = log.second.map { it.toDomain() }
            )
        }
        return combined.combine(undoDao.observeLatest(gameId)) { state, undo ->
            state?.copy(canUndo = undo != null)
        }
    }

    suspend fun boardOf(gameId: Long): BoardConfig? {
        val game = gameDao.get(gameId) ?: return null
        return boards.loadOrNull(game.boardId)
    }

    suspend fun gameOf(gameId: Long): Game? = gameDao.get(gameId)?.toDomain()

    suspend fun createNewGame(input: NewGameInput): Result<Long> = runCatching {
        val board = boards.load(input.boardId)
        database.withTransaction {
            val now = System.currentTimeMillis()
            val gameId = gameDao.insert(
                GameEntity(
                    name = input.name.ifBlank { board.displayName.resolve(board.primaryLanguage) },
                    boardId = board.boardId,
                    boardDataVersion = board.dataVersion,
                    status = GameStatus.ACTIVE.name,
                    currentPlayerId = null,
                    freeParkingEnabled = input.freeParkingEnabled,
                    freeParkingPot = 0L,
                    enforceInventory = input.enforceInventory,
                    houseSaleFullPrice = input.houseSaleFullPrice,
                    housesInBank = board.rules.houseSupply,
                    hotelsInBank = board.rules.hotelSupply,
                    digitStyle = input.digitStyle.name,
                    turnNumber = 1,
                    createdAt = now,
                    updatedAt = now
                )
            )
            val startIndex = startingSpaceIndex(board)
            val playerIds = playerDao.insertAll(
                input.players.mapIndexed { index, player ->
                    PlayerEntity(
                        gameId = gameId,
                        seatIndex = index,
                        name = player.name,
                        tokenColor = player.token.name,
                        cash = player.startingCash,
                        position = startIndex,
                        inJail = false,
                        jailTurns = 0,
                        jailCards = 0,
                        bankrupt = false
                    )
                }
            )
            val currentPlayerId = playerIds.getOrNull(input.startingPlayerIndex)
                ?: playerIds.firstOrNull()
            gameDao.update(
                gameDao.get(gameId)!!.copy(currentPlayerId = currentPlayerId, updatedAt = now)
            )
            propertyDao.insertAll(
                board.purchasableSpaces().map { space ->
                    PropertyStateEntity(
                        gameId = gameId,
                        spaceId = space.id,
                        ownerId = null,
                        mortgaged = false,
                        houses = 0,
                        hotel = false
                    )
                }
            )
            addEvent(gameId, newGroupId(), GameEventType.GAME_CREATED, currentPlayerId, null, "")
            gameId
        }
    }

    suspend fun createExistingGame(input: ExistingGameInput): Result<Long> = runCatching {
        val board = boards.load(input.boardId)
        require(input.players.isNotEmpty()) { "A game needs at least one player" }
        database.withTransaction {
            val now = System.currentTimeMillis()
            val gameId = gameDao.insert(
                GameEntity(
                    name = input.name.ifBlank { board.displayName.resolve(board.primaryLanguage) },
                    boardId = board.boardId,
                    boardDataVersion = board.dataVersion,
                    status = GameStatus.ACTIVE.name,
                    currentPlayerId = null,
                    freeParkingEnabled = input.freeParkingEnabled,
                    freeParkingPot = if (input.freeParkingEnabled) input.freeParkingPot else 0L,
                    enforceInventory = input.enforceInventory,
                    houseSaleFullPrice = input.houseSaleFullPrice,
                    housesInBank = input.housesInBank,
                    hotelsInBank = input.hotelsInBank,
                    digitStyle = input.digitStyle.name,
                    turnNumber = 1,
                    createdAt = now,
                    updatedAt = now
                )
            )
            val playerIds = playerDao.insertAll(
                input.players.mapIndexed { index, player ->
                    PlayerEntity(
                        gameId = gameId,
                        seatIndex = index,
                        name = player.name,
                        tokenColor = player.token.name,
                        cash = player.cash,
                        position = player.position,
                        inJail = player.inJail,
                        jailTurns = player.jailTurns,
                        jailCards = player.jailCards,
                        bankrupt = player.bankrupt
                    )
                }
            )
            val activeIds = playerIds.filterIndexed { index, _ -> !input.players[index].bankrupt }
            val currentPlayerId = playerIds.getOrNull(input.currentPlayerIndex)
                ?.takeIf { it in activeIds }
                ?: activeIds.firstOrNull()
                ?: playerIds.firstOrNull()
            gameDao.update(
                gameDao.get(gameId)!!.copy(currentPlayerId = currentPlayerId, updatedAt = now)
            )
            val ownerBySpace = input.properties.associateBy { it.spaceId }
            propertyDao.insertAll(
                board.purchasableSpaces().map { space ->
                    val entered = ownerBySpace[space.id]
                    PropertyStateEntity(
                        gameId = gameId,
                        spaceId = space.id,
                        ownerId = entered?.ownerIndex?.let { playerIds.getOrNull(it) },
                        mortgaged = entered?.mortgaged ?: false,
                        houses = entered?.houses ?: 0,
                        hotel = entered?.hotel ?: false
                    )
                }
            )
            addEvent(gameId, newGroupId(), GameEventType.GAME_CREATED, currentPlayerId, null, "existing")
            gameId
        }
    }

    suspend fun transferMoney(
        gameId: Long,
        type: TransactionType,
        fromPlayerId: Long?,
        toPlayerId: Long?,
        amount: Long,
        spaceId: String? = null,
        note: String = "",
        allowNegative: Boolean = false
    ): Result<Unit> = runCatching {
        require(amount > 0) { "Amount must be greater than zero" }
        require(fromPlayerId != null || toPlayerId != null) { "Transfer needs a player" }
        require(fromPlayerId == null || fromPlayerId != toPlayerId) { "Sender and receiver are the same" }
        database.withTransaction {
            requireCash(fromPlayerId, amount, allowNegative)
            val groupId = captureUndo(gameId, "transfer")
            moveCash(gameId, groupId, type, fromPlayerId, toPlayerId, amount, spaceId, note)
            addEvent(gameId, groupId, GameEventType.MONEY_MOVED, toPlayerId ?: fromPlayerId, spaceId, type.name)
            touch(gameId)
        }
    }

    suspend fun collectRent(
        gameId: Long,
        spaceId: String,
        payerId: Long,
        diceTotal: Int? = null,
        allowNegative: Boolean = false
    ): RentOutcome {
        val game = gameDao.get(gameId) ?: return RentOutcome.Failed("Game not found")
        val board = boards.loadOrNull(game.boardId) ?: return RentOutcome.Failed("Board not found")
        val space = board.space(spaceId) ?: return RentOutcome.Failed("Space not found")
        val properties = propertyDao.getForGame(gameId).map { it.toDomain() }
        val property = properties.firstOrNull { it.spaceId == spaceId }
            ?: PropertyState(gameId, spaceId, null, false, 0, false)
        val owner = property.ownerId?.let { playerDao.get(it) }?.toDomain()
        val calculation = RentCalculator.calculate(
            board = board,
            space = space,
            property = property,
            owner = owner,
            properties = properties,
            diceTotal = diceTotal
        )
        calculation.blockedReason?.let { return RentOutcome.Blocked(it) }
        if (calculation.needsDiceTotal) return RentOutcome.NeedsDiceTotal
        if (owner == null) return RentOutcome.Blocked(RentBlockReason.UNOWNED)
        if (payerId == owner.id) return RentOutcome.Failed("The owner cannot pay rent to themself")
        val payer = playerDao.get(payerId) ?: return RentOutcome.Failed("Player not found")
        if (payer.cash < calculation.amount && !allowNegative) {
            return RentOutcome.InsufficientCash(calculation.amount, payer.cash)
        }

        return runCatching {
            database.withTransaction {
                val groupId = captureUndo(gameId, "rent")
                moveCash(gameId, groupId, TransactionType.RENT, payerId, owner.id, calculation.amount, spaceId, "")
                addEvent(gameId, groupId, GameEventType.PROPERTY_CHANGED, payerId, spaceId, "rent")
                touch(gameId)
            }
            RentOutcome.Recorded(calculation.amount)
        }.getOrElse { error ->
            RentOutcome.Failed(error.message ?: "Rent could not be recorded")
        }
    }

    suspend fun quickBuy(
        gameId: Long,
        spaceId: String,
        buyerId: Long,
        allowNegative: Boolean = false
    ): Result<Unit> = runCatching {
        val board = boards.load(gameDao.get(gameId)?.boardId ?: error("Game not found"))
        val space = board.space(spaceId) ?: error("Space not found")
        if (!space.type.isPurchasable) error("This space cannot be owned")
        if (space.property == null) error("This space has no price")
        val property = propertyDao.getForGame(gameId).firstOrNull { it.spaceId == spaceId }
        if (property?.ownerId != null) error("This property is already owned")
        playerDao.get(buyerId) ?: error("Player not found")
        applyPropertyChange(
            gameId,
            PropertyChange(
                spaceId = spaceId,
                ownerId = buyerId,
                mortgaged = false,
                houses = 0,
                hotel = false,
                recordMoney = true,
                allowOverride = false,
                allowNegative = allowNegative
            )
        ).getOrThrow()
    }

    suspend fun lendMoney(
        gameId: Long,
        lenderId: Long,
        borrowerId: Long,
        amount: Long,
        allowNegative: Boolean = false
    ): Result<Unit> = runCatching {
        require(amount > 0) { "Amount must be greater than zero" }
        require(lenderId != borrowerId) { "Lender and borrower are the same" }
        database.withTransaction {
            playerDao.get(lenderId) ?: error("Player not found")
            requireCash(lenderId, amount, allowNegative)
            val groupId = captureUndo(gameId, "loan")
            moveCash(gameId, groupId, TransactionType.LOAN, lenderId, borrowerId, amount, null, "")
            debtDao.insert(
                DebtEntity(
                    gameId = gameId,
                    creditorId = lenderId,
                    debtorId = borrowerId,
                    amount = amount,
                    createdAt = System.currentTimeMillis()
                )
            )
            addEvent(gameId, groupId, GameEventType.MONEY_MOVED, borrowerId, null, "loan")
            touch(gameId)
        }
    }

    suspend fun addToDebt(
        gameId: Long,
        creditorId: Long,
        debtorId: Long,
        amount: Long
    ): Result<Unit> = runCatching {
        require(amount > 0) { "Amount must be greater than zero" }
        require(creditorId != debtorId) { "Choose two different players" }
        database.withTransaction {
            val groupId = captureUndo(gameId, "debt")
            debtDao.insert(
                DebtEntity(
                    gameId = gameId,
                    creditorId = creditorId,
                    debtorId = debtorId,
                    amount = amount,
                    createdAt = System.currentTimeMillis()
                )
            )
            addEvent(gameId, groupId, GameEventType.MONEY_MOVED, debtorId, null, "debt")
            touch(gameId)
        }
    }

    suspend fun collectDebt(gameId: Long, debtId: Long): Result<Long> = runCatching {
        database.withTransaction {
            val debt = debtDao.get(debtId) ?: error("Debt not found")
            if (debt.gameId != gameId) error("Debt not found")
            val debtor = playerDao.get(debt.debtorId) ?: error("Player not found")
            val paid = minOf(debt.amount, debtor.cash.coerceAtLeast(0))
            if (paid <= 0) error("The debtor has no cash")
            val groupId = captureUndo(gameId, "debt-payment")
            moveCash(
                gameId, groupId, TransactionType.DEBT_COLLECTION,
                debt.debtorId, debt.creditorId, paid, null, ""
            )
            val remaining = debt.amount - paid
            if (remaining <= 0) debtDao.delete(debtId) else debtDao.setAmount(debtId, remaining)
            addEvent(gameId, groupId, GameEventType.MONEY_MOVED, debt.creditorId, null, "debt-payment")
            touch(gameId)
            paid
        }
    }

    suspend fun trade(
        gameId: Long,
        offer: TradeOffer,
        allowNegative: Boolean = false
    ): Result<Unit> = runCatching {
        require(offer.fromPlayerId != offer.toPlayerId) { "Choose two different players" }
        require(offer.fromCash >= 0 && offer.toCash >= 0) { "Cash cannot be negative" }
        require(
            offer.fromProperties.isNotEmpty() || offer.toProperties.isNotEmpty() ||
                offer.fromCash > 0 || offer.toCash > 0
        ) { "The trade is empty" }
        database.withTransaction {
            val game = gameDao.get(gameId) ?: error("Game not found")
            val board = boards.load(game.boardId)
            val from = playerDao.get(offer.fromPlayerId) ?: error("Player not found")
            val to = playerDao.get(offer.toPlayerId) ?: error("Player not found")
            val properties = propertyDao.getForGame(gameId).associateBy { it.spaceId }
            require(offer.fromProperties.intersect(offer.toProperties.toSet()).isEmpty()) {
                "A property is on both sides of the trade"
            }
            fun checkOwned(spaceIds: List<String>, ownerId: Long) {
                spaceIds.forEach { spaceId ->
                    val property = properties[spaceId] ?: error("Property not found")
                    require(property.ownerId == ownerId) { "A property is not owned by its side" }
                    require(property.houses == 0 && !property.hotel) {
                        "Sell the buildings before a trade"
                    }
                    require(board.space(spaceId)?.type?.isPurchasable == true) { "Not a property" }
                }
            }
            checkOwned(offer.fromProperties, from.id)
            checkOwned(offer.toProperties, to.id)
            requireCash(from.id, offer.fromCash, allowNegative)
            requireCash(to.id, offer.toCash, allowNegative)

            val groupId = captureUndo(gameId, "trade")
            if (offer.fromCash > 0) {
                moveCash(gameId, groupId, TransactionType.TRADE, from.id, to.id, offer.fromCash, null, "")
            }
            if (offer.toCash > 0) {
                moveCash(gameId, groupId, TransactionType.TRADE, to.id, from.id, offer.toCash, null, "")
            }
            offer.fromProperties.forEach { spaceId ->
                val property = properties[spaceId]!!
                propertyDao.updateState(gameId, spaceId, to.id, property.mortgaged, 0, false)
            }
            offer.toProperties.forEach { spaceId ->
                val property = properties[spaceId]!!
                propertyDao.updateState(gameId, spaceId, from.id, property.mortgaged, 0, false)
            }
            addEvent(gameId, groupId, GameEventType.PROPERTY_CHANGED, to.id, null, "trade")
            touch(gameId)
        }
    }

    /**
     * Closes an auction. A null [winnerId] means nobody bid, so the property stays unowned.
     */
    suspend fun settleAuction(
        gameId: Long,
        spaceId: String,
        winnerId: Long?,
        amount: Long,
        allowNegative: Boolean = false
    ): Result<Unit> = runCatching {
        database.withTransaction {
            val game = gameDao.get(gameId) ?: error("Game not found")
            val board = boards.load(game.boardId)
            val space = board.space(spaceId) ?: error("Space not found")
            require(space.type.isPurchasable) { "This space cannot be owned" }
            val existing = propertyDao.getForGame(gameId).firstOrNull { it.spaceId == spaceId }
            require(existing?.ownerId == null) { "This property is already owned" }
            val groupId = captureUndo(gameId, "auction")
            if (winnerId == null) {
                addEvent(gameId, groupId, GameEventType.PROPERTY_CHANGED, null, spaceId, "auction-passed")
            } else {
                require(amount > 0) { "The bid must be more than zero" }
                playerDao.get(winnerId) ?: error("Player not found")
                requireCash(winnerId, amount, allowNegative)
                moveCash(gameId, groupId, TransactionType.PURCHASE, winnerId, null, amount, spaceId, "auction")
                if (existing == null) {
                    propertyDao.insert(
                        PropertyStateEntity(
                            gameId = gameId,
                            spaceId = spaceId,
                            ownerId = winnerId,
                            mortgaged = false,
                            houses = 0,
                            hotel = false
                        )
                    )
                } else {
                    propertyDao.updateState(gameId, spaceId, winnerId, false, 0, false)
                }
                addEvent(gameId, groupId, GameEventType.PROPERTY_CHANGED, winnerId, spaceId, "auction")
            }
            touch(gameId)
        }
    }

    /**
     * Settles the bankruptcy of one player. Buildings are sold back to the bank, cash and
     * properties go to [creditorId], or to the bank when it is null. Debts of the player are
     * removed; debts owed to the player move to the creditor.
     */
    suspend fun settleBankruptcy(
        gameId: Long,
        playerId: Long,
        creditorId: Long?
    ): Result<Unit> = runCatching {
        require(creditorId == null || creditorId != playerId) { "Choose another creditor" }
        database.withTransaction {
            val game = gameDao.get(gameId) ?: error("Game not found")
            val board = boards.load(game.boardId)
            val player = playerDao.get(playerId) ?: error("Player not found")
            if (player.bankrupt) error("This player is already bankrupt")
            val creditor = creditorId?.let { playerDao.get(it) ?: error("Player not found") }
            val groupId = captureUndo(gameId, "bankruptcy")
            val saleFactor = if (game.houseSaleFullPrice) 1 else 2
            val owned = propertyDao.getForGame(gameId).filter { it.ownerId == playerId }
            owned.forEach { property ->
                val space = board.space(property.spaceId) ?: return@forEach
                val data = space.property
                val buildings = if (property.hotel) 1 else property.houses
                if (data != null && buildings > 0) {
                    moveCash(
                        gameId, groupId, TransactionType.BUILDING_SALE, null, playerId,
                        data.buildingCost * buildings / saleFactor, space.id, "bankruptcy"
                    )
                }
                if (creditor == null) {
                    propertyDao.updateState(gameId, property.spaceId, null, false, 0, false)
                } else {
                    propertyDao.updateState(gameId, property.spaceId, creditor.id, property.mortgaged, 0, false)
                }
            }
            val cash = playerDao.get(playerId)?.cash ?: 0L
            if (cash > 0) {
                moveCash(
                    gameId, groupId, TransactionType.OTHER, playerId, creditor?.id,
                    cash, null, "bankruptcy"
                )
            } else if (cash < 0) {
                playerDao.setCash(playerId, 0L)
            }
            debtDao.getForGame(gameId).forEach { debt ->
                when {
                    debt.debtorId == playerId -> debtDao.delete(debt.id)
                    debt.creditorId == playerId -> {
                        if (creditor == null || creditor.id == debt.debtorId) debtDao.delete(debt.id)
                        else debtDao.setCreditor(debt.id, creditor.id)
                    }
                }
            }
            playerDao.setBankrupt(playerId, true)
            if (game.currentPlayerId == playerId) {
                val next = playerDao.getForGame(gameId)
                    .filter { !it.bankrupt }
                    .minByOrNull { it.seatIndex }
                    ?.id
                gameDao.update(game.copy(currentPlayerId = next, updatedAt = System.currentTimeMillis()))
            }
            addEvent(gameId, groupId, GameEventType.BANKRUPTCY_CHANGED, playerId, null, "settled")
            touch(gameId)
        }
    }

    suspend fun movePlayer(
        gameId: Long,
        playerId: Long,
        destination: Int,
        diceTotal: Int? = null,
        collectGoSalary: Boolean = true
    ): Result<Unit> = runCatching {
        database.withTransaction {
            val game = gameDao.get(gameId) ?: error("Game not found")
            val board = boards.load(game.boardId)
            val space = board.spaceAt(destination) ?: error("Unknown board space")
            val player = playerDao.get(playerId) ?: error("Player not found")
            val passesGo = destination < player.position
            val groupId = captureUndo(gameId, "move")
            playerDao.setPosition(playerId, space.index)
            if (passesGo && collectGoSalary) {
                moveCash(
                    gameId, groupId, TransactionType.GO_SALARY, null, playerId,
                    board.rules.goSalary, null, ""
                )
            }
            addEvent(
                gameId, groupId, GameEventType.MOVE, playerId, space.id,
                "${player.position}->${space.index}" + (diceTotal?.let { ",dice=$it" } ?: "")
            )
            if (space.type == SpaceType.GO_TO_JAIL) {
                playerDao.setJail(playerId, true, 0)
                addEvent(gameId, groupId, GameEventType.JAIL_ENTERED, playerId, space.id, "")
            }
            touch(gameId)
        }
    }

    suspend fun applyPropertyChange(gameId: Long, change: PropertyChange): Result<Unit> = runCatching {
        database.withTransaction {
            val game = gameDao.get(gameId) ?: error("Game not found")
            val board = boards.load(game.boardId)
            val space = board.space(change.spaceId) ?: error("Unknown space")
            if (!space.type.isPurchasable) error("This space cannot be owned")

            val existing = propertyDao.getForGame(gameId).firstOrNull { it.spaceId == change.spaceId }
            val before = existing?.toDomain() ?: PropertyState(gameId, change.spaceId, null, false, 0, false)
            val updated = PropertyState(
                gameId = gameId,
                spaceId = change.spaceId,
                ownerId = change.ownerId,
                mortgaged = change.mortgaged,
                houses = change.houses.coerceIn(0, 4),
                hotel = change.hotel
            )
            val otherProperties = propertyDao.getForGame(gameId)
                .filter { it.spaceId != change.spaceId }
                .map { it.toDomain() }
            val issues = StateValidator.validateProperty(
                board,
                updated,
                otherProperties + updated
            )
            val errors = issues.filter { it.severity == IssueSeverity.ERROR }
            if (errors.isNotEmpty() && !change.allowOverride) {
                error("Invalid property state: ${errors.first().code.name}")
            }

            val moves = if (change.recordMoney) {
                propertyMoneyMoves(board, space, before, updated, game.houseSaleFullPrice)
            } else emptyList()
            if (change.recordMoney && !change.allowNegative) {
                val net = mutableMapOf<Long, Long>()
                moves.forEach { move ->
                    move.fromPlayerId?.let { net[it] = (net[it] ?: 0L) - move.amount }
                    move.toPlayerId?.let { net[it] = (net[it] ?: 0L) + move.amount }
                }
                net.forEach { (playerId, delta) ->
                    if (delta < 0) {
                        val player = playerDao.get(playerId) ?: return@forEach
                        if (player.cash + delta < 0) {
                            throw NegativeCashError(player.id, player.name, player.cash, -delta)
                        }
                    }
                }
            }

            val groupId = captureUndo(gameId, "property")
            if (existing == null) {
                propertyDao.insert(
                    PropertyStateEntity(
                        gameId = gameId,
                        spaceId = change.spaceId,
                        ownerId = updated.ownerId,
                        mortgaged = updated.mortgaged,
                        houses = updated.houses,
                        hotel = updated.hotel
                    )
                )
            } else {
                propertyDao.updateState(
                    gameId = gameId,
                    spaceId = change.spaceId,
                    ownerId = updated.ownerId,
                    mortgaged = updated.mortgaged,
                    houses = updated.houses,
                    hotel = updated.hotel
                )
            }
            if (change.recordMoney) {
                moves.forEach { move ->
                    moveCash(
                        gameId, groupId, move.type, move.fromPlayerId, move.toPlayerId,
                        move.amount, space.id, move.note
                    )
                }
            }
            addEvent(gameId, groupId, GameEventType.PROPERTY_CHANGED, updated.ownerId, space.id, space.type.name)
            touch(gameId)
        }
    }

    /**
     * Buys or sells houses for a whole colour group, one building at a time, always on the
     * location with the fewest or most houses. A fifth house on a location becomes a hotel.
     */
    suspend fun buildGroup(
        gameId: Long,
        groupId: String,
        direction: BuildDirection,
        count: Int,
        recordMoney: Boolean = true,
        allowNegative: Boolean = false
    ): Result<GroupBuildPlan> = runCatching {
        database.withTransaction {
            val game = gameDao.get(gameId) ?: error("Game not found")
            val board = boards.load(game.boardId)
            val properties = propertyDao.getForGame(gameId).map { it.toDomain() }
            val plan = GroupBuildCalculator.plan(
                board = board,
                groupId = groupId,
                properties = properties,
                direction = direction,
                count = count,
                houseSaleFullPrice = game.houseSaleFullPrice,
                gameId = gameId
            )
            plan.blockedReason?.let { error("Cannot change the group: ${it.name}") }
            if (plan.steps <= 0) error("Nothing to change")
            val owner = plan.ownerId?.let { playerDao.get(it) } ?: error("Player not found")
            if (recordMoney && direction == BuildDirection.BUY) {
                if (owner.cash < plan.totalMoney && !allowNegative) {
                    throw NegativeCashError(owner.id, owner.name, owner.cash, plan.totalMoney)
                }
            }
            val undoGroup = captureUndo(gameId, if (direction == BuildDirection.BUY) "group-build" else "group-sale")
            plan.changes.values.forEach { state ->
                val existing = properties.firstOrNull { it.spaceId == state.spaceId }
                if (existing == null) {
                    propertyDao.insert(
                        PropertyStateEntity(
                            gameId = gameId,
                            spaceId = state.spaceId,
                            ownerId = state.ownerId,
                            mortgaged = state.mortgaged,
                            houses = state.houses,
                            hotel = state.hotel
                        )
                    )
                } else {
                    propertyDao.updateState(
                        gameId = gameId,
                        spaceId = state.spaceId,
                        ownerId = state.ownerId,
                        mortgaged = state.mortgaged,
                        houses = state.houses,
                        hotel = state.hotel
                    )
                }
            }
            if (recordMoney && plan.totalMoney > 0) {
                if (direction == BuildDirection.BUY) {
                    moveCash(
                        gameId, undoGroup, TransactionType.BUILDING, owner.id, null,
                        plan.totalMoney, null, "group:$groupId"
                    )
                } else {
                    moveCash(
                        gameId, undoGroup, TransactionType.BUILDING_SALE, null, owner.id,
                        plan.totalMoney, null, "group:$groupId"
                    )
                }
            }
            addEvent(
                gameId, undoGroup, GameEventType.PROPERTY_CHANGED, owner.id, null,
                "group:$groupId:${direction.name}:${plan.steps}"
            )
            touch(gameId)
            plan
        }
    }

    suspend fun setJail(
        gameId: Long,
        playerId: Long,
        inJail: Boolean,
        jailTurns: Int = 0
    ): Result<Unit> = runCatching {
        database.withTransaction {
            val groupId = captureUndo(gameId, "jail")
            playerDao.setJail(playerId, inJail, if (inJail) jailTurns else 0)
            addEvent(
                gameId, groupId,
                if (inJail) GameEventType.JAIL_ENTERED else GameEventType.JAIL_RELEASED,
                playerId, null, ""
            )
            touch(gameId)
        }
    }

    suspend fun releaseFromJail(
        gameId: Long,
        playerId: Long,
        method: JailReleaseMethod,
        allowNegative: Boolean = false
    ): Result<Unit> = runCatching {
        database.withTransaction {
            val game = gameDao.get(gameId) ?: error("Game not found")
            val board = boards.load(game.boardId)
            val player = playerDao.get(playerId) ?: error("Player not found")
            if (method == JailReleaseMethod.PAID_FINE) {
                requireCash(playerId, board.rules.jailFine, allowNegative)
            }
            val groupId = captureUndo(gameId, "jail-release")
            when (method) {
                JailReleaseMethod.PAID_FINE -> moveCash(
                    gameId, groupId, TransactionType.JAIL_FINE, playerId, null,
                    board.rules.jailFine, null, ""
                )

                JailReleaseMethod.USED_CARD -> {
                    if (player.jailCards <= 0) error("No Get Out of Jail Free card")
                    playerDao.setJailCards(playerId, player.jailCards - 1)
                    addEvent(gameId, groupId, GameEventType.CARD_USED, playerId, null, "")
                }

                JailReleaseMethod.ROLLED_DOUBLES, JailReleaseMethod.FORCED -> Unit
            }
            playerDao.setJail(playerId, false, 0)
            addEvent(gameId, groupId, GameEventType.JAIL_RELEASED, playerId, null, method.name)
            touch(gameId)
        }
    }

    suspend fun changeJailCards(gameId: Long, playerId: Long, delta: Int): Result<Unit> = runCatching {
        database.withTransaction {
            val player = playerDao.get(playerId) ?: error("Player not found")
            val cards = (player.jailCards + delta).coerceAtLeast(0)
            val groupId = captureUndo(gameId, "cards")
            playerDao.setJailCards(playerId, cards)
            addEvent(gameId, groupId, GameEventType.CARD_CHANGED, playerId, null, cards.toString())
            touch(gameId)
        }
    }

    suspend fun setBankrupt(gameId: Long, playerId: Long, bankrupt: Boolean): Result<Unit> = runCatching {
        database.withTransaction {
            val game = gameDao.get(gameId) ?: error("Game not found")
            val groupId = captureUndo(gameId, "bankruptcy")
            playerDao.setBankrupt(playerId, bankrupt)
            if (bankrupt && game.currentPlayerId == playerId) {
                val active = playerDao.getForGame(gameId).filter { !it.bankrupt }
                val next = active.minByOrNull { it.seatIndex }?.id
                gameDao.update(game.copy(currentPlayerId = next, updatedAt = System.currentTimeMillis()))
            }
            addEvent(gameId, groupId, GameEventType.BANKRUPTCY_CHANGED, playerId, null, bankrupt.toString())
            touch(gameId)
        }
    }

    suspend fun setCurrentPlayer(gameId: Long, playerId: Long): Result<Unit> = runCatching {
        database.withTransaction {
            val player = playerDao.get(playerId) ?: error("Player not found")
            if (player.bankrupt) error("A bankrupt player cannot take a turn")
            val game = gameDao.get(gameId) ?: error("Game not found")
            val groupId = captureUndo(gameId, "turn")
            gameDao.update(game.copy(currentPlayerId = playerId, updatedAt = System.currentTimeMillis()))
            addEvent(gameId, groupId, GameEventType.TURN_CHANGED, playerId, null, "")
        }
    }

    suspend fun endTurn(gameId: Long): Result<Long> = runCatching {
        database.withTransaction {
            val game = gameDao.get(gameId) ?: error("Game not found")
            val active = playerDao.getForGame(gameId).filter { !it.bankrupt }
            if (active.isEmpty()) error("No active players")
            val currentIndex = active.indexOfFirst { it.id == game.currentPlayerId }
            val next = if (currentIndex >= 0) active[(currentIndex + 1) % active.size] else active.first()
            val groupId = captureUndo(gameId, "end-turn")
            gameDao.update(
                game.copy(
                    currentPlayerId = next.id,
                    turnNumber = game.turnNumber + 1,
                    updatedAt = System.currentTimeMillis()
                )
            )
            addEvent(gameId, groupId, GameEventType.TURN_CHANGED, next.id, null, "")
            next.id
        }
    }

    suspend fun setCash(gameId: Long, playerId: Long, newCash: Long): Result<Unit> = runCatching {
        database.withTransaction {
            val player = playerDao.get(playerId) ?: error("Player not found")
            val difference = newCash - player.cash
            if (difference == 0L) return@withTransaction
            val groupId = captureUndo(gameId, "cash")
            playerDao.setCash(playerId, newCash)
            transactionDao.insert(
                TransactionEntity(
                    gameId = gameId,
                    groupId = groupId,
                    type = TransactionType.CORRECTION.name,
                    fromPlayerId = if (difference < 0) playerId else null,
                    toPlayerId = if (difference > 0) playerId else null,
                    amount = kotlin.math.abs(difference),
                    spaceId = null,
                    note = "cash correction",
                    createdAt = System.currentTimeMillis()
                )
            )
            addEvent(gameId, groupId, GameEventType.CASH_CORRECTED, playerId, null, newCash.toString())
            touch(gameId)
        }
    }

    suspend fun contributeToPot(
        gameId: Long,
        playerId: Long,
        amount: Long,
        note: String = "",
        allowNegative: Boolean = false
    ): Result<Unit> = runCatching {
        require(amount > 0) { "Amount must be greater than zero" }
        database.withTransaction {
            val game = gameDao.get(gameId) ?: error("Game not found")
            if (!game.freeParkingEnabled) error("Free Parking pot is disabled")
            requireCash(playerId, amount, allowNegative)
            val player = playerDao.get(playerId) ?: error("Player not found")
            val groupId = captureUndo(gameId, "pot")
            playerDao.setCash(playerId, player.cash - amount)
            gameDao.update(
                game.copy(
                    freeParkingPot = game.freeParkingPot + amount,
                    updatedAt = System.currentTimeMillis()
                )
            )
            transactionDao.insert(
                TransactionEntity(
                    gameId = gameId,
                    groupId = groupId,
                    type = TransactionType.FREE_PARKING_POT.name,
                    fromPlayerId = playerId,
                    toPlayerId = null,
                    amount = amount,
                    spaceId = null,
                    note = note,
                    createdAt = System.currentTimeMillis()
                )
            )
            addEvent(gameId, groupId, GameEventType.POT_CHANGED, playerId, null, "contribute")
        }
    }

    suspend fun payoutPot(gameId: Long, playerId: Long): Result<Unit> = runCatching {
        database.withTransaction {
            val game = gameDao.get(gameId) ?: error("Game not found")
            if (!game.freeParkingEnabled) error("Free Parking pot is disabled")
            if (game.freeParkingPot <= 0) error("The pot is empty")
            val player = playerDao.get(playerId) ?: error("Player not found")
            val groupId = captureUndo(gameId, "pot-payout")
            val amount = game.freeParkingPot
            playerDao.setCash(playerId, player.cash + amount)
            gameDao.update(
                game.copy(freeParkingPot = 0L, updatedAt = System.currentTimeMillis())
            )
            transactionDao.insert(
                TransactionEntity(
                    gameId = gameId,
                    groupId = groupId,
                    type = TransactionType.POT_PAYOUT.name,
                    fromPlayerId = null,
                    toPlayerId = playerId,
                    amount = amount,
                    spaceId = null,
                    note = "",
                    createdAt = System.currentTimeMillis()
                )
            )
            addEvent(gameId, groupId, GameEventType.POT_CHANGED, playerId, null, "payout")
        }
    }

    suspend fun setFreeParkingEnabled(gameId: Long, enabled: Boolean): Result<Unit> = runCatching {
        database.withTransaction {
            val game = gameDao.get(gameId) ?: error("Game not found")
            val groupId = captureUndo(gameId, "pot-setting")
            gameDao.update(
                game.copy(
                    freeParkingEnabled = enabled,
                    freeParkingPot = if (enabled) game.freeParkingPot else 0L,
                    updatedAt = System.currentTimeMillis()
                )
            )
            addEvent(gameId, groupId, GameEventType.POT_CHANGED, null, null, enabled.toString())
        }
    }

    suspend fun setDigitStyle(gameId: Long, style: DigitStyle) {
        database.withTransaction {
            val game = gameDao.get(gameId) ?: return@withTransaction
            gameDao.update(game.copy(digitStyle = style.name, updatedAt = System.currentTimeMillis()))
        }
    }

    suspend fun setHouseSaleFullPrice(gameId: Long, fullPrice: Boolean) {
        database.withTransaction {
            val game = gameDao.get(gameId) ?: return@withTransaction
            gameDao.update(game.copy(houseSaleFullPrice = fullPrice, updatedAt = System.currentTimeMillis()))
        }
    }

    suspend fun setGameStatus(gameId: Long, status: GameStatus): Result<Unit> = runCatching {
        database.withTransaction {
            val game = gameDao.get(gameId) ?: error("Game not found")
            gameDao.update(game.copy(status = status.name, updatedAt = System.currentTimeMillis()))
        }
    }

    suspend fun undoLast(gameId: Long): Result<Unit> = runCatching {
        database.withTransaction {
            val entry = undoDao.latest(gameId) ?: error("Nothing to undo")
            val snapshot = SnapshotCodec.decode(entry.snapshot)
            playerDao.deleteForGame(gameId)
            propertyDao.deleteForGame(gameId)
            debtDao.deleteForGame(gameId)
            playerDao.insertAll(snapshot.players)
            propertyDao.insertAll(snapshot.properties)
            snapshot.debts.forEach { debtDao.insert(it) }
            val game = gameDao.get(gameId) ?: error("Game not found")
            gameDao.update(
                game.copy(
                    currentPlayerId = snapshot.currentPlayerId,
                    freeParkingPot = snapshot.freeParkingPot,
                    turnNumber = snapshot.turnNumber,
                    status = snapshot.status,
                    housesInBank = snapshot.housesInBank,
                    hotelsInBank = snapshot.hotelsInBank,
                    updatedAt = System.currentTimeMillis()
                )
            )
            transactionDao.deleteGroup(entry.groupId)
            eventDao.deleteGroup(entry.groupId)
            undoDao.delete(entry.id)
            addEvent(gameId, newGroupId(), GameEventType.UNDONE, null, null, entry.label)
        }
    }

    suspend fun deleteGame(gameId: Long) {
        database.withTransaction {
            playerDao.deleteForGame(gameId)
            propertyDao.deleteForGame(gameId)
            transactionDao.deleteForGame(gameId)
            eventDao.deleteForGame(gameId)
            debtDao.deleteForGame(gameId)
            undoDao.deleteForGame(gameId)
            gameDao.delete(gameId)
        }
    }

    suspend fun exportGame(gameId: Long): Result<String> = runCatching {
        val game = gameDao.get(gameId) ?: error("Game not found")
        GameArchiveCodec.encode(
            game = game,
            players = playerDao.getForGame(gameId),
            properties = propertyDao.getForGame(gameId),
            debts = debtDao.getForGame(gameId),
            transactions = transactionDao.getForGame(gameId, limit = Int.MAX_VALUE),
            events = eventDao.getForGame(gameId, limit = Int.MAX_VALUE)
        )
    }

    /**
     * Adds the game from [json] as a new game. Player ids from the file become
     * seat numbers, so the import works beside the games already in the database.
     *
     * Valid entries are kept. Bad entries are repaired or dropped and listed in
     * [ImportReport.issues]. A wrong format, a newer file version, a missing board or
     * a file without players fails the whole import.
     */
    suspend fun importGame(json: String): Result<ImportReport> = runCatching {
        val issues = mutableListOf<ImportIssue>()
        val decoded = GameArchiveCodec.decode(json, issues)
        val board = boards.loadOrNull(decoded.boardId)
            ?: error("This board edition is not in the app")
        val archive = GameImportValidator.validate(decoded, board, issues)
        require(archive.players.isNotEmpty()) { "The file has no players" }
        database.withTransaction {
            val now = System.currentTimeMillis()
            val gameId = gameDao.insert(
                GameEntity(
                    name = archive.name.ifBlank { board.displayName.resolve(board.primaryLanguage) },
                    boardId = board.boardId,
                    boardDataVersion = board.dataVersion,
                    status = archive.status,
                    currentPlayerId = null,
                    freeParkingEnabled = archive.freeParkingEnabled,
                    freeParkingPot = archive.freeParkingPot,
                    enforceInventory = archive.enforceInventory,
                    houseSaleFullPrice = archive.houseSaleFullPrice,
                    housesInBank = archive.housesInBank,
                    hotelsInBank = archive.hotelsInBank,
                    digitStyle = archive.digitStyle,
                    turnNumber = archive.turnNumber,
                    createdAt = if (archive.createdAt > 0) archive.createdAt else now,
                    updatedAt = now
                )
            )
            val playerIds = playerDao.insertAll(
                archive.players.map { saved ->
                    PlayerEntity(
                        gameId = gameId,
                        seatIndex = saved.seatIndex,
                        name = saved.name,
                        tokenColor = saved.tokenColor,
                        cash = saved.cash,
                        position = saved.position,
                        inJail = saved.inJail,
                        jailTurns = saved.jailTurns,
                        jailCards = saved.jailCards,
                        bankrupt = saved.bankrupt
                    )
                }
            )
            val seatToId = archive.players.indices.associate { index ->
                archive.players[index].seatIndex to playerIds[index]
            }
            val currentPlayerId = archive.currentPlayerSeat?.let { seatToId[it] }
                ?: seatToId.values.firstOrNull()
            gameDao.update(gameDao.get(gameId)!!.copy(currentPlayerId = currentPlayerId))

            val savedBySpace = archive.properties.associateBy { it.spaceId }
            propertyDao.insertAll(
                board.purchasableSpaces().map { space ->
                    val saved = savedBySpace[space.id]
                    PropertyStateEntity(
                        gameId = gameId,
                        spaceId = space.id,
                        ownerId = saved?.ownerSeat?.let { seatToId[it] },
                        mortgaged = saved?.mortgaged ?: false,
                        houses = saved?.houses ?: 0,
                        hotel = saved?.hotel ?: false
                    )
                }
            )
            archive.debts.forEach { saved ->
                val creditorId = saved.creditorSeat?.let { seatToId[it] } ?: return@forEach
                val debtorId = saved.debtorSeat?.let { seatToId[it] } ?: return@forEach
                debtDao.insert(
                    DebtEntity(
                        gameId = gameId,
                        creditorId = creditorId,
                        debtorId = debtorId,
                        amount = saved.amount,
                        createdAt = saved.createdAt
                    )
                )
            }
            archive.transactions.forEach { saved ->
                transactionDao.insert(
                    TransactionEntity(
                        gameId = gameId,
                        groupId = saved.groupId.ifBlank { newGroupId() },
                        type = saved.type,
                        fromPlayerId = saved.fromSeat?.let { seatToId[it] },
                        toPlayerId = saved.toSeat?.let { seatToId[it] },
                        amount = saved.amount,
                        spaceId = saved.spaceId,
                        note = saved.note,
                        createdAt = saved.createdAt
                    )
                )
            }
            archive.events.forEach { saved ->
                eventDao.insert(
                    GameEventEntity(
                        gameId = gameId,
                        groupId = saved.groupId.ifBlank { newGroupId() },
                        type = saved.type,
                        playerId = saved.playerSeat?.let { seatToId[it] },
                        spaceId = saved.spaceId,
                        detail = saved.detail,
                        createdAt = saved.createdAt
                    )
                )
            }
            addEvent(gameId, newGroupId(), GameEventType.GAME_CREATED, null, null, "imported")
            ImportReport(gameId, issues)
        }
    }

    private fun propertyMoneyMoves(
        board: BoardConfig,
        space: BoardSpace,
        before: PropertyState,
        after: PropertyState,
        gameHouseSaleFullPrice: Boolean = false
    ): List<MoneyMove> {
        val data = space.property ?: return emptyList()
        val moves = mutableListOf<MoneyMove>()
        val saleFactor = if (gameHouseSaleFullPrice) 1 else 2
        if (before.ownerId == null && after.ownerId != null) {
            moves += MoneyMove(after.ownerId, null, data.price, TransactionType.PURCHASE, "purchase")
        }
        if (!before.mortgaged && after.mortgaged && after.ownerId != null) {
            moves += MoneyMove(null, after.ownerId, data.mortgageValue, TransactionType.MORTGAGE, "mortgage")
        }
        if (before.mortgaged && !after.mortgaged && after.ownerId != null) {
            val interest = data.mortgageValue * board.rules.mortgageInterestPercent / 100
            moves += MoneyMove(
                after.ownerId,
                null,
                data.mortgageValue + interest,
                TransactionType.UNMORTGAGE,
                "unmortgage"
            )
        }
        val beforeHouses = if (before.hotel) 0 else before.houses
        val afterHouses = if (after.hotel) 0 else after.houses
        val beforeHotel = before.hotel
        val afterHotel = after.hotel
        val levelDelta = buildingLevel(afterHotel, afterHouses) - buildingLevel(beforeHotel, beforeHouses)
        if (levelDelta > 0 && after.ownerId != null) {
            moves += MoneyMove(
                after.ownerId, null, data.buildingCost * levelDelta,
                TransactionType.BUILDING, if (afterHotel) "build hotel" else "build"
            )
        }
        if (levelDelta < 0 && after.ownerId != null) {
            moves += MoneyMove(
                null, after.ownerId, data.buildingCost * -levelDelta / saleFactor,
                TransactionType.BUILDING_SALE, if (beforeHotel) "sell hotel" else "sell building"
            )
        }
        return moves.filter { it.amount > 0 }
    }

    private fun buildingLevel(hotel: Boolean, houses: Int): Int =
        if (hotel) 5 else houses.coerceIn(0, 4)

    private suspend fun captureUndo(gameId: Long, label: String): String {
        val groupId = newGroupId()
        val game = gameDao.get(gameId) ?: return groupId
        val snapshot = SnapshotCodec.encode(
            game,
            playerDao.getForGame(gameId),
            propertyDao.getForGame(gameId),
            debtDao.getForGame(gameId)
        )
        undoDao.insert(
            UndoEntryEntity(
                gameId = gameId,
                groupId = groupId,
                label = label,
                snapshot = snapshot,
                createdAt = System.currentTimeMillis()
            )
        )
        undoDao.prune(gameId, MAX_UNDO_ENTRIES)
        return groupId
    }

    private suspend fun requireCash(playerId: Long?, amount: Long, allowNegative: Boolean = false) {
        if (allowNegative || playerId == null || amount <= 0) return
        val player = playerDao.get(playerId) ?: error("Player not found")
        if (player.cash < amount) throw NegativeCashError(player.id, player.name, player.cash, amount)
    }

    private suspend fun moveCash(
        gameId: Long,
        groupId: String,
        type: TransactionType,
        fromPlayerId: Long?,
        toPlayerId: Long?,
        amount: Long,
        spaceId: String?,
        note: String
    ) {
        if (amount <= 0) return
        if (fromPlayerId != null) {
            val payer = playerDao.get(fromPlayerId) ?: error("Player not found")
            playerDao.setCash(fromPlayerId, payer.cash - amount)
        }
        if (toPlayerId != null) {
            val receiver = playerDao.get(toPlayerId) ?: error("Player not found")
            playerDao.setCash(toPlayerId, receiver.cash + amount)
        }
        transactionDao.insert(
            TransactionEntity(
                gameId = gameId,
                groupId = groupId,
                type = type.name,
                fromPlayerId = fromPlayerId,
                toPlayerId = toPlayerId,
                amount = amount,
                spaceId = spaceId,
                note = note,
                createdAt = System.currentTimeMillis()
            )
        )
    }

    private suspend fun addEvent(
        gameId: Long,
        groupId: String,
        type: GameEventType,
        playerId: Long?,
        spaceId: String?,
        detail: String
    ) {
        eventDao.insert(
            GameEventEntity(
                gameId = gameId,
                groupId = groupId,
                type = type.name,
                playerId = playerId,
                spaceId = spaceId,
                detail = detail,
                createdAt = System.currentTimeMillis()
            )
        )
    }

    private suspend fun touch(gameId: Long) {
        val game = gameDao.get(gameId) ?: return
        gameDao.update(game.copy(updatedAt = System.currentTimeMillis()))
    }

    private fun startingSpaceIndex(board: BoardConfig): Int =
        board.spaces.firstOrNull { it.type == SpaceType.GO }?.index ?: 0

    private fun newGroupId(): String = UUID.randomUUID().toString()

    companion object {
        private const val MAX_UNDO_ENTRIES = 30
    }
}
