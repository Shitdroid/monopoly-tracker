package com.monopolytracker.data.repository

import androidx.room.Room
import com.monopolytracker.data.board.BoardRepository
import com.monopolytracker.data.local.AppDatabase
import com.monopolytracker.domain.model.BoardConfig
import com.monopolytracker.domain.model.DigitStyle
import com.monopolytracker.domain.model.SpaceType
import com.monopolytracker.domain.model.TokenColor
import com.monopolytracker.domain.model.TransactionType
import com.monopolytracker.domain.rules.BuildDirection
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class GameRepositoryTest {

    private lateinit var database: AppDatabase
    private lateinit var repository: GameRepository
    private lateinit var board: BoardConfig
    private val boardId = "english_monopoly_classic_v1"

    private data class Ids(val gameId: Long, val alice: Long, val bob: Long)

    private val groupSpaces by lazy {
        val group = board.groupsWithMembers()
            .first { (_, spaces) -> spaces.count { it.type == SpaceType.PROPERTY } == 3 }
        group.second.map { it.id }
    }
    private val groupId by lazy { board.space(groupSpaces[0])!!.groupId!! }
    private val otherSpace by lazy {
        board.purchasableSpaces().first { it.id !in groupSpaces && it.type == SpaceType.PROPERTY }.id
    }
    private val anotherSpace by lazy {
        board.purchasableSpaces()
            .first { it.id !in groupSpaces && it.id != otherSpace && it.type == SpaceType.PROPERTY }.id
    }
    private val buildingCost by lazy { board.space(groupSpaces[0])!!.property!!.buildingCost }
    private val baseRent by lazy { board.space(groupSpaces[0])!!.property!!.baseRent }

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val boards = BoardRepository(context.assets)
        board = boards.load(boardId)
        repository = GameRepository(database, boards)
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun newGame(cash: Long = 1500, houseSaleFullPrice: Boolean = false): Ids {
        val gameId = runBlocking {
            repository.createNewGame(
                NewGameInput(
                    name = "Test game",
                    boardId = boardId,
                    players = listOf(
                        NewPlayerInput("Alice", TokenColor.RED, cash),
                        NewPlayerInput("Bob", TokenColor.BLUE, cash)
                    ),
                    startingPlayerIndex = 0,
                    freeParkingEnabled = false,
                    enforceInventory = false,
                    houseSaleFullPrice = houseSaleFullPrice,
                    digitStyle = DigitStyle.WESTERN
                )
            ).getOrThrow()
        }
        val players = runBlocking { database.playerDao().getForGame(gameId) }
        assertEquals(2, players.size)
        return Ids(gameId, players[0].id, players[1].id)
    }

    private fun cash(playerId: Long): Long =
        runBlocking { database.playerDao().get(playerId)!!.cash }

    private fun property(gameId: Long, spaceId: String) =
        runBlocking { database.propertyStateDao().getForGame(gameId).first { it.spaceId == spaceId } }

    private fun setProperty(
        gameId: Long,
        spaceId: String,
        ownerId: Long?,
        mortgaged: Boolean = false,
        houses: Int = 0,
        hotel: Boolean = false
    ) = runBlocking {
        database.propertyStateDao().updateState(gameId, spaceId, ownerId, mortgaged, houses, hotel)
    }

    private fun ownGroup(gameId: Long, ownerId: Long) {
        groupSpaces.forEach { spaceId -> setProperty(gameId, spaceId, ownerId) }
    }

    private fun currentState(gameId: Long) = runBlocking {
        repository.observeGameState(gameId).filterNotNull().first()
    }

    private fun transactions(gameId: Long, type: TransactionType) = runBlocking {
        database.transactionDao().getForGame(gameId, Int.MAX_VALUE).filter { it.type == type.name }
    }

    private fun expectNegativeCash(block: () -> Unit): NegativeCashError {
        try {
            block()
        } catch (error: NegativeCashError) {
            return error
        }
        fail("Expected NegativeCashError")
        throw AssertionError()
    }

    @Test
    fun `a new game starts at GO with the starting cash and empty properties`() {
        val ids = newGame()
        val state = currentState(ids.gameId)

        assertEquals(ids.alice, state.game.currentPlayerId)
        assertEquals(1500L, state.player(ids.alice)!!.cash)
        assertEquals(1500L, state.player(ids.bob)!!.cash)
        val goIndex = board.spaces.first { it.type == SpaceType.GO }.index
        assertEquals(goIndex, state.player(ids.alice)!!.position)
        assertEquals(board.purchasableSpaces().size, state.properties.size)
        assertTrue(state.properties.values.all { it.ownerId == null })
    }

    @Test
    fun `quick buy takes the price and records the purchase`() {
        val ids = newGame()
        val price = board.space(otherSpace)!!.property!!.price

        runBlocking { repository.quickBuy(ids.gameId, otherSpace, ids.alice).getOrThrow() }

        assertEquals(ids.alice, property(ids.gameId, otherSpace).ownerId)
        assertEquals(1500L - price, cash(ids.alice))
        val purchases = transactions(ids.gameId, TransactionType.PURCHASE)
        assertEquals(1, purchases.size)
        assertEquals(price, purchases.first().amount)
    }

    @Test
    fun `quick buy below zero needs confirmation and works when allowed`() {
        val ids = newGame(cash = 10)
        val price = board.space(otherSpace)!!.property!!.price
        assertTrue(price > 10)

        val result = runBlocking { repository.quickBuy(ids.gameId, otherSpace, ids.alice) }
        val error = result.exceptionOrNull() as NegativeCashError
        assertEquals(ids.alice, error.playerId)
        assertEquals(10L, error.cash)
        assertEquals(price, error.payment)
        assertNull(property(ids.gameId, otherSpace).ownerId)
        assertEquals(10L, cash(ids.alice))

        runBlocking {
            repository.quickBuy(ids.gameId, otherSpace, ids.alice, allowNegative = true).getOrThrow()
        }
        assertEquals(ids.alice, property(ids.gameId, otherSpace).ownerId)
        assertEquals(10L - price, cash(ids.alice))
    }

    @Test
    fun `transfer guards negative cash`() {
        val ids = newGame()

        val failed = runBlocking {
            repository.transferMoney(ids.gameId, TransactionType.OTHER, ids.alice, ids.bob, 2000)
        }
        val error = failed.exceptionOrNull() as NegativeCashError
        assertEquals(1500L, error.cash)
        assertEquals(2000L, error.payment)
        assertEquals(1500L, cash(ids.alice))
        assertEquals(1500L, cash(ids.bob))

        runBlocking {
            repository.transferMoney(
                ids.gameId, TransactionType.OTHER, ids.alice, ids.bob, 2000, allowNegative = true
            ).getOrThrow()
        }
        assertEquals(-500L, cash(ids.alice))
        assertEquals(3500L, cash(ids.bob))
    }

    @Test
    fun `rent doubles with a monopoly and guards negative cash`() {
        val ids = newGame()
        ownGroup(ids.gameId, ids.alice)

        val outcome = runBlocking { repository.collectRent(ids.gameId, groupSpaces[0], ids.bob) }
        assertTrue(outcome is RentOutcome.Recorded)
        assertEquals(baseRent * 2, (outcome as RentOutcome.Recorded).amount)
        assertEquals(1500L - baseRent * 2, cash(ids.bob))
        assertEquals(1500L + baseRent * 2, cash(ids.alice))

        runBlocking { database.playerDao().setCash(ids.bob, 1L) }
        val short = runBlocking { repository.collectRent(ids.gameId, groupSpaces[0], ids.bob) }
        assertTrue(short is RentOutcome.InsufficientCash)
        assertEquals(baseRent * 2, (short as RentOutcome.InsufficientCash).amount)
        assertEquals(1L, cash(ids.bob))

        val allowed = runBlocking {
            repository.collectRent(ids.gameId, groupSpaces[0], ids.bob, allowNegative = true)
        }
        assertTrue(allowed is RentOutcome.Recorded)
        assertEquals(1L - baseRent * 2, cash(ids.bob))
    }

    @Test
    fun `a mortgaged property collects no rent`() {
        val ids = newGame()
        setProperty(ids.gameId, otherSpace, ids.alice, mortgaged = true)

        val outcome = runBlocking { repository.collectRent(ids.gameId, otherSpace, ids.bob) }

        assertEquals(RentOutcome.Blocked(com.monopolytracker.domain.rules.RentBlockReason.MORTGAGED), outcome)
    }

    @Test
    fun `a hotel upgrade from four houses charges one building cost`() {
        val ids = newGame()
        val price = board.space(otherSpace)!!.property!!.price
        runBlocking { repository.quickBuy(ids.gameId, otherSpace, ids.alice).getOrThrow() }
        val cost = board.space(otherSpace)!!.property!!.buildingCost
        // Give the full colour group so the building rules pass.
        val otherGroup = board.spacesOfGroup(board.space(otherSpace)!!.groupId!!).map { it.id }
        otherGroup.filter { it != otherSpace }.forEach { setProperty(ids.gameId, it, ids.alice) }
        setProperty(ids.gameId, otherSpace, ids.alice, houses = 4)

        runBlocking {
            repository.applyPropertyChange(
                ids.gameId,
                PropertyChange(
                    spaceId = otherSpace,
                    ownerId = ids.alice,
                    mortgaged = false,
                    houses = 0,
                    hotel = true,
                    recordMoney = true,
                    allowOverride = false
                )
            ).getOrThrow()
        }

        val afterHotel = property(ids.gameId, otherSpace)
        assertTrue(afterHotel.hotel)
        assertEquals(0, afterHotel.houses)
        assertEquals(1500L - price - cost, cash(ids.alice))
        assertEquals(1, transactions(ids.gameId, TransactionType.BUILDING).size)
        assertEquals(cost, transactions(ids.gameId, TransactionType.BUILDING).first().amount)
    }

    @Test
    fun `mortgage pays the value and unmortgage pays it back with interest`() {
        val ids = newGame()
        val data = board.space(otherSpace)!!.property!!
        runBlocking { repository.quickBuy(ids.gameId, otherSpace, ids.alice).getOrThrow() }
        val afterBuy = cash(ids.alice)

        runBlocking {
            repository.applyPropertyChange(
                ids.gameId,
                PropertyChange(otherSpace, ids.alice, true, 0, false, recordMoney = true, allowOverride = false)
            ).getOrThrow()
        }
        assertEquals(afterBuy + data.mortgageValue, cash(ids.alice))

        runBlocking {
            repository.applyPropertyChange(
                ids.gameId,
                PropertyChange(otherSpace, ids.alice, false, 0, false, recordMoney = true, allowOverride = false)
            ).getOrThrow()
        }
        val interest = data.mortgageValue * board.rules.mortgageInterestPercent / 100
        assertEquals(afterBuy - interest, cash(ids.alice))
    }

    @Test
    fun `property changes guard negative cash`() {
        val ids = newGame(cash = 10)
        val data = board.space(otherSpace)!!.property!!
        val change = PropertyChange(
            spaceId = otherSpace,
            ownerId = ids.alice,
            mortgaged = false,
            houses = 0,
            hotel = false,
            recordMoney = true,
            allowOverride = false
        )

        val failed = runBlocking { repository.applyPropertyChange(ids.gameId, change) }
        val error = failed.exceptionOrNull() as NegativeCashError
        assertEquals(data.price, error.payment)
        assertNull(property(ids.gameId, otherSpace).ownerId)

        runBlocking {
            repository.applyPropertyChange(ids.gameId, change.copy(allowNegative = true)).getOrThrow()
        }
        assertEquals(ids.alice, property(ids.gameId, otherSpace).ownerId)
        assertEquals(10L - data.price, cash(ids.alice))
    }

    @Test
    fun `group build buys evenly, records one payment and undo reverts it`() {
        val ids = newGame()
        ownGroup(ids.gameId, ids.alice)

        val plan = runBlocking {
            repository.buildGroup(ids.gameId, groupId, BuildDirection.BUY, 5).getOrThrow()
        }

        assertEquals(5, plan.steps)
        assertEquals(buildingCost * 5, plan.totalMoney)
        val houses = groupSpaces.map { property(ids.gameId, it).houses }.sorted()
        assertEquals(listOf(1, 2, 2), houses)
        assertEquals(1500L - buildingCost * 5, cash(ids.alice))
        val payments = transactions(ids.gameId, TransactionType.BUILDING)
        assertEquals(1, payments.size)
        assertEquals(buildingCost * 5, payments.first().amount)

        runBlocking { repository.undoLast(ids.gameId).getOrThrow() }
        assertTrue(groupSpaces.all { property(ids.gameId, it).houses == 0 })
        assertEquals(1500L, cash(ids.alice))
    }

    @Test
    fun `group sell takes houses evenly and returns half the cost`() {
        val ids = newGame()
        ownGroup(ids.gameId, ids.alice)
        runBlocking { repository.buildGroup(ids.gameId, groupId, BuildDirection.BUY, 5).getOrThrow() }
        val afterBuy = cash(ids.alice)

        val plan = runBlocking {
            repository.buildGroup(ids.gameId, groupId, BuildDirection.SELL, 2).getOrThrow()
        }

        assertEquals(2, plan.steps)
        assertEquals(buildingCost * 2 / 2, plan.totalMoney)
        assertEquals(listOf(1, 1, 1), groupSpaces.map { property(ids.gameId, it).houses }.sorted())
        assertEquals(afterBuy + buildingCost * 2 / 2, cash(ids.alice))
        assertEquals(1, transactions(ids.gameId, TransactionType.BUILDING_SALE).size)
    }

    @Test
    fun `group build allows a full price sale when the rule is on`() {
        val ids = newGame(houseSaleFullPrice = true)
        ownGroup(ids.gameId, ids.alice)
        runBlocking { repository.buildGroup(ids.gameId, groupId, BuildDirection.BUY, 5).getOrThrow() }
        val afterBuy = cash(ids.alice)

        val plan = runBlocking {
            repository.buildGroup(ids.gameId, groupId, BuildDirection.SELL, 2).getOrThrow()
        }

        assertEquals(buildingCost * 2, plan.totalMoney)
        assertEquals(afterBuy + buildingCost * 2, cash(ids.alice))
    }

    @Test
    fun `the thirteenth house becomes a hotel and can be sold back to four houses`() {
        val ids = newGame()
        ownGroup(ids.gameId, ids.alice)

        runBlocking { repository.buildGroup(ids.gameId, groupId, BuildDirection.BUY, 12).getOrThrow() }
        assertEquals(listOf(4, 4, 4), groupSpaces.map { property(ids.gameId, it).houses }.sorted())
        assertTrue(groupSpaces.none { property(ids.gameId, it).hotel })

        val thirteen = runBlocking {
            repository.buildGroup(ids.gameId, groupId, BuildDirection.BUY, 1).getOrThrow()
        }
        assertEquals(1, thirteen.steps)
        assertEquals(1, groupSpaces.count { property(ids.gameId, it).hotel })

        runBlocking { repository.buildGroup(ids.gameId, groupId, BuildDirection.SELL, 1).getOrThrow() }
        assertTrue(groupSpaces.none { property(ids.gameId, it).hotel })
        assertEquals(listOf(4, 4, 4), groupSpaces.map { property(ids.gameId, it).houses }.sorted())
    }

    @Test
    fun `group build below zero needs confirmation`() {
        val ids = newGame(cash = 10)
        ownGroup(ids.gameId, ids.alice)

        val result = runBlocking { repository.buildGroup(ids.gameId, groupId, BuildDirection.BUY, 1) }
        val error = result.exceptionOrNull() as NegativeCashError
        assertEquals(buildingCost, error.payment)
        assertEquals(10L, error.cash)
        assertTrue(groupSpaces.all { property(ids.gameId, it).houses == 0 })

        runBlocking {
            repository.buildGroup(ids.gameId, groupId, BuildDirection.BUY, 1, allowNegative = true).getOrThrow()
        }
        assertEquals(10L - buildingCost, cash(ids.alice))
    }

    @Test
    fun `group build needs the whole group and no mortgage`() {
        val ids = newGame()
        setProperty(ids.gameId, groupSpaces[0], ids.alice)
        val partial = runBlocking { repository.buildGroup(ids.gameId, groupId, BuildDirection.BUY, 1) }
        assertTrue(partial.isFailure)
        assertTrue(groupSpaces.all { property(ids.gameId, it).houses == 0 })

        ownGroup(ids.gameId, ids.alice)
        setProperty(ids.gameId, groupSpaces[1], ids.alice, mortgaged = true)
        val mortgaged = runBlocking { repository.buildGroup(ids.gameId, groupId, BuildDirection.BUY, 1) }
        assertTrue(mortgaged.isFailure)
        assertTrue(groupSpaces.all { property(ids.gameId, it).houses == 0 })
    }

    @Test
    fun `trade swaps properties and cash`() {
        val ids = newGame()
        setProperty(ids.gameId, otherSpace, ids.alice)
        setProperty(ids.gameId, anotherSpace, ids.bob)

        runBlocking {
            repository.trade(
                ids.gameId,
                TradeOffer(
                    fromPlayerId = ids.alice,
                    toPlayerId = ids.bob,
                    fromProperties = listOf(otherSpace),
                    toProperties = listOf(anotherSpace),
                    fromCash = 100,
                    toCash = 0
                )
            ).getOrThrow()
        }

        assertEquals(ids.bob, property(ids.gameId, otherSpace).ownerId)
        assertEquals(ids.alice, property(ids.gameId, anotherSpace).ownerId)
        assertEquals(1400L, cash(ids.alice))
        assertEquals(1600L, cash(ids.bob))
    }

    @Test
    fun `trade rejects a property with buildings`() {
        val ids = newGame()
        setProperty(ids.gameId, otherSpace, ids.alice, houses = 1)
        setProperty(ids.gameId, anotherSpace, ids.bob)

        val result = runBlocking {
            repository.trade(
                ids.gameId,
                TradeOffer(
                    fromPlayerId = ids.alice,
                    toPlayerId = ids.bob,
                    fromProperties = listOf(otherSpace),
                    toProperties = listOf(anotherSpace),
                    fromCash = 0,
                    toCash = 0
                )
            )
        }

        assertTrue(result.isFailure)
        assertEquals(ids.alice, property(ids.gameId, otherSpace).ownerId)
    }

    @Test
    fun `trade cash below zero needs confirmation`() {
        val ids = newGame()
        setProperty(ids.gameId, otherSpace, ids.alice)
        setProperty(ids.gameId, anotherSpace, ids.bob)

        val result = runBlocking {
            repository.trade(
                ids.gameId,
                TradeOffer(ids.alice, ids.bob, listOf(otherSpace), emptyList(), 2000, 0)
            )
        }
        assertTrue(result.exceptionOrNull() is NegativeCashError)
        assertEquals(ids.alice, property(ids.gameId, otherSpace).ownerId)

        runBlocking {
            repository.trade(
                ids.gameId,
                TradeOffer(ids.alice, ids.bob, listOf(otherSpace), emptyList(), 2000, 0),
                allowNegative = true
            ).getOrThrow()
        }
        assertEquals(-500L, cash(ids.alice))
    }

    @Test
    fun `auction settles the winner and guards negative cash`() {
        val ids = newGame(cash = 50)
        val price = board.space(otherSpace)!!.property!!.price
        assertTrue(price > 50)

        val result = runBlocking {
            repository.settleAuction(ids.gameId, otherSpace, ids.bob, price)
        }
        assertTrue(result.exceptionOrNull() is NegativeCashError)
        assertNull(property(ids.gameId, otherSpace).ownerId)

        runBlocking {
            repository.settleAuction(ids.gameId, otherSpace, ids.bob, price, allowNegative = true).getOrThrow()
        }
        assertEquals(ids.bob, property(ids.gameId, otherSpace).ownerId)
        assertEquals(50L - price, cash(ids.bob))
    }

    @Test
    fun `auction without a winner leaves the property unowned`() {
        val ids = newGame()
        runBlocking { repository.settleAuction(ids.gameId, otherSpace, null, 0).getOrThrow() }

        assertNull(property(ids.gameId, otherSpace).ownerId)
        assertEquals(1500L, cash(ids.alice))
    }

    @Test
    fun `bankruptcy sells buildings and gives cash and properties to the creditor`() {
        val ids = newGame()
        val cost = board.space(otherSpace)!!.property!!.buildingCost
        setProperty(ids.gameId, otherSpace, ids.alice, houses = 2)
        runBlocking { database.playerDao().setCash(ids.alice, 500L) }

        runBlocking { repository.settleBankruptcy(ids.gameId, ids.alice, ids.bob).getOrThrow() }

        val state = currentState(ids.gameId)
        assertTrue(state.player(ids.alice)!!.bankrupt)
        assertEquals(0L, cash(ids.alice))
        assertEquals(1500L + 500L + cost * 2 / 2, cash(ids.bob))
        val handed = property(ids.gameId, otherSpace)
        assertEquals(ids.bob, handed.ownerId)
        assertEquals(0, handed.houses)
        assertFalse(handed.hotel)
    }

    @Test
    fun `export and import keep the game and export all history`() {
        val ids = newGame()
        val price = board.space(otherSpace)!!.property!!.price
        runBlocking { repository.quickBuy(ids.gameId, otherSpace, ids.alice).getOrThrow() }
        repeat(205) {
            runBlocking {
                repository.transferMoney(ids.gameId, TransactionType.OTHER, ids.alice, ids.bob, 1)
                    .getOrThrow()
            }
        }
        val json = runBlocking { repository.exportGame(ids.gameId).getOrThrow() }
        val exported = JSONObject(json)
        assertEquals(206, exported.getJSONArray("transactions").length())

        val report = runBlocking { repository.importGame(json).getOrThrow() }
        assertTrue(report.issues.isEmpty())
        assertNotEquals(ids.gameId, report.gameId)
        val imported = currentState(report.gameId)
        assertEquals("Test game", imported.game.name)
        assertEquals(listOf("Alice", "Bob"), imported.players.map { it.name })
        assertEquals(cash(ids.alice), imported.players.first().cash)
        assertEquals(1500L - price - 205L, imported.players.first().cash)
        val importedProperty = imported.properties.values.first { it.spaceId == otherSpace }
        assertEquals(imported.players.first().id, importedProperty.ownerId)
        val importedTransactions = runBlocking {
            database.transactionDao().getForGame(report.gameId, Int.MAX_VALUE)
        }
        assertEquals(206, importedTransactions.size)
    }

    @Test
    fun `import repairs bad entries and reports them`() {
        val ids = newGame()
        runBlocking { repository.quickBuy(ids.gameId, otherSpace, ids.alice).getOrThrow() }
        val json = runBlocking { repository.exportGame(ids.gameId).getOrThrow() }
        val root = JSONObject(json)

        val players = root.getJSONArray("players")
        val duplicate = JSONObject(players.getJSONObject(0).toString()).put("name", "Ghost")
        players.put(duplicate)

        val properties = root.getJSONArray("properties")
        for (index in 0 until properties.length()) {
            val entry = properties.getJSONObject(index)
            if (entry.getString("spaceId") == otherSpace) {
                entry.put("ownerSeat", 99)
                entry.put("houses", 9)
            }
        }
        root.getJSONArray("transactions").put(
            JSONObject().put("type", "NOT_A_TYPE").put("amount", 10)
        )

        val report = runBlocking { repository.importGame(root.toString()).getOrThrow() }

        val codes = report.issues.map { it.code }.toSet()
        assertTrue(ImportIssueCode.DUPLICATE_SEAT in codes)
        assertTrue(ImportIssueCode.UNKNOWN_OWNER in codes)
        assertTrue(ImportIssueCode.INVALID_BUILDINGS in codes)
        assertTrue(ImportIssueCode.INVALID_TRANSACTION in codes)
        val imported = currentState(report.gameId)
        assertEquals(listOf("Alice", "Bob"), imported.players.map { it.name })
        assertNull(imported.properties.values.first { it.spaceId == otherSpace }.ownerId)
        assertTrue(imported.transactions.none { it.type == TransactionType.OTHER && it.amount == 10L })
    }

    @Test
    fun `import fails for a wrong file or an unknown board`() {
        val wrong = runBlocking { repository.importGame("{}") }
        assertTrue(wrong.isFailure)

        val unknownBoard = """
            {
              "format": "monopoly-tracker-game",
              "version": 1,
              "boardId": "no_such_board",
              "players": [
                { "seatIndex": 0, "name": "Alice", "tokenColor": "RED", "cash": 100, "position": 0 }
              ]
            }
        """.trimIndent()
        val result = runBlocking { repository.importGame(unknownBoard) }
        assertTrue(result.isFailure)
    }
}
