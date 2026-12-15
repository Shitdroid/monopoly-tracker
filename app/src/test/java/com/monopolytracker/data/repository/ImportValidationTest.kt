package com.monopolytracker.data.repository

import com.monopolytracker.data.board.BoardRepository
import com.monopolytracker.domain.model.BoardConfig
import com.monopolytracker.domain.model.SpaceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ImportValidationTest {

    private lateinit var board: BoardConfig
    private lateinit var groupSpaces: List<String>
    private lateinit var otherSpace: String
    private lateinit var railwaySpace: String

    @Before
    fun setUp() {
        val boards = BoardRepository(RuntimeEnvironment.getApplication().assets)
        board = boards.load("english_monopoly_classic_v1")
        val group = board.groupsWithMembers()
            .first { (_, spaces) -> spaces.count { it.type == SpaceType.PROPERTY } == 3 }
        groupSpaces = group.second.map { it.id }
        otherSpace = board.purchasableSpaces().first { it.id !in groupSpaces && it.type == SpaceType.PROPERTY }.id
        railwaySpace = board.purchasableSpaces().first { it.type == SpaceType.RAILWAY }.id
    }

    private fun archive(
        players: List<ArchivePlayer>,
        properties: List<ArchiveProperty> = emptyList(),
        debts: List<ArchiveDebt> = emptyList(),
        transactions: List<ArchiveTransaction> = emptyList(),
        events: List<ArchiveEvent> = emptyList(),
        status: String = "ACTIVE",
        turnNumber: Int = 1
    ) = GameArchive(
        name = "Imported",
        boardId = board.boardId,
        boardDataVersion = board.dataVersion,
        status = status,
        currentPlayerSeat = players.firstOrNull()?.seatIndex,
        freeParkingEnabled = false,
        freeParkingPot = 0L,
        enforceInventory = false,
        houseSaleFullPrice = false,
        housesInBank = board.rules.houseSupply,
        hotelsInBank = board.rules.hotelSupply,
        digitStyle = "WESTERN",
        turnNumber = turnNumber,
        createdAt = 1L,
        players = players,
        properties = properties,
        debts = debts,
        transactions = transactions,
        events = events
    )

    private fun player(seat: Int, name: String = "Player $seat", position: Int = 0) =
        ArchivePlayer(
            seatIndex = seat,
            name = name,
            tokenColor = "RED",
            cash = 1500,
            position = position,
            inJail = false,
            jailTurns = 0,
            jailCards = 0,
            bankrupt = false
        )

    private fun validate(
        archive: GameArchive,
        issues: MutableList<ImportIssue> = mutableListOf()
    ): GameArchive = GameImportValidator.validate(archive, board, issues)

    @Test
    fun `duplicate seats are dropped and reported`() {
        val issues = mutableListOf<ImportIssue>()
        val result = validate(
            archive(listOf(player(0, "Alice"), player(0, "Second Alice"), player(1, "Bob"))),
            issues
        )

        assertEquals(listOf("Alice", "Bob"), result.players.map { it.name })
        assertTrue(issues.any { it.code == ImportIssueCode.DUPLICATE_SEAT && it.detail == "0" })
    }

    @Test
    fun `a bad position is reset to GO`() {
        val issues = mutableListOf<ImportIssue>()
        val result = validate(archive(listOf(player(0, "Alice", position = 999))), issues)

        val goIndex = board.spaces.first { it.type == SpaceType.GO }.index
        assertEquals(goIndex, result.players.first().position)
        assertTrue(issues.any { it.code == ImportIssueCode.INVALID_POSITION })
    }

    @Test
    fun `an unknown owner is removed`() {
        val issues = mutableListOf<ImportIssue>()
        val result = validate(
            archive(
                listOf(player(0)),
                listOf(ArchiveProperty(otherSpace, ownerSeat = 7, mortgaged = false, houses = 0, hotel = false))
            ),
            issues
        )

        val state = result.properties.first { it.spaceId == otherSpace }
        assertNull(state.ownerSeat)
        assertTrue(issues.any { it.code == ImportIssueCode.UNKNOWN_OWNER })
    }

    @Test
    fun `buildings on a mortgaged property and buildings on a partial group are cleared`() {
        val issues = mutableListOf<ImportIssue>()
        val result = validate(
            archive(
                listOf(player(0)),
                listOf(
                    ArchiveProperty(groupSpaces[0], 0, mortgaged = true, houses = 2, hotel = false),
                    ArchiveProperty(groupSpaces[1], 0, mortgaged = false, houses = 1, hotel = false),
                    ArchiveProperty(groupSpaces[2], 0, mortgaged = false, houses = 0, hotel = false)
                )
            ),
            issues
        )

        val mortgaged = result.properties.first { it.spaceId == groupSpaces[0] }
        assertFalse(mortgaged.houses > 0 || mortgaged.hotel)
        // The other locations keep their houses; only the mortgaged one loses its buildings.
        assertEquals(1, result.properties.first { it.spaceId == groupSpaces[1] }.houses)
        assertTrue(issues.any { it.code == ImportIssueCode.MORTGAGED_WITH_BUILDINGS })
        assertFalse(issues.any { it.code == ImportIssueCode.BUILDINGS_WITHOUT_MONOPOLY })
    }

    @Test
    fun `buildings stay when one player owns the full group and none is mortgaged`() {
        val issues = mutableListOf<ImportIssue>()
        val result = validate(
            archive(
                listOf(player(0)),
                listOf(
                    ArchiveProperty(groupSpaces[0], 0, false, houses = 1, hotel = false),
                    ArchiveProperty(groupSpaces[1], 0, false, houses = 1, hotel = false),
                    ArchiveProperty(groupSpaces[2], 0, false, houses = 0, hotel = false)
                )
            ),
            issues
        )

        assertEquals(1, result.properties.first { it.spaceId == groupSpaces[0] }.houses)
        assertEquals(1, result.properties.first { it.spaceId == groupSpaces[1] }.houses)
        assertTrue(issues.isEmpty())
    }

    @Test
    fun `buildings on a railway are removed`() {
        val issues = mutableListOf<ImportIssue>()
        val result = validate(
            archive(
                listOf(player(0)),
                listOf(ArchiveProperty(railwaySpace, 0, false, houses = 2, hotel = false))
            ),
            issues
        )

        val state = result.properties.first { it.spaceId == railwaySpace }
        assertEquals(0, state.houses)
        assertTrue(issues.any { it.code == ImportIssueCode.BUILDINGS_NOT_ALLOWED })
    }

    @Test
    fun `a hotel with houses is fixed`() {
        val issues = mutableListOf<ImportIssue>()
        val result = validate(
            archive(
                listOf(player(0)),
                listOf(
                    ArchiveProperty(groupSpaces[0], 0, false, houses = 2, hotel = true),
                    ArchiveProperty(groupSpaces[1], 0, false, houses = 2, hotel = false),
                    ArchiveProperty(groupSpaces[2], 0, false, houses = 2, hotel = false)
                )
            ),
            issues
        )

        val hotel = result.properties.first { it.spaceId == groupSpaces[0] }
        assertTrue(hotel.hotel)
        assertEquals(0, hotel.houses)
        assertTrue(issues.any { it.code == ImportIssueCode.INVALID_BUILDINGS })
    }

    @Test
    fun `a house count over four is clamped`() {
        val issues = mutableListOf<ImportIssue>()
        val result = validate(
            archive(
                listOf(player(0)),
                listOf(
                    ArchiveProperty(groupSpaces[0], 0, false, houses = 9, hotel = false),
                    ArchiveProperty(groupSpaces[1], 0, false, houses = 2, hotel = false),
                    ArchiveProperty(groupSpaces[2], 0, false, houses = 2, hotel = false)
                )
            ),
            issues
        )

        assertEquals(4, result.properties.first { it.spaceId == groupSpaces[0] }.houses)
        assertTrue(issues.any { it.code == ImportIssueCode.INVALID_BUILDINGS })
    }

    @Test
    fun `a duplicate property entry keeps the first one`() {
        val issues = mutableListOf<ImportIssue>()
        val result = validate(
            archive(
                listOf(player(0)),
                listOf(
                    ArchiveProperty(otherSpace, 0, false, houses = 0, hotel = false),
                    ArchiveProperty(otherSpace, null, true, houses = 0, hotel = false)
                )
            ),
            issues
        )

        val state = result.properties.first { it.spaceId == otherSpace }
        assertEquals(0, state.ownerSeat)
        assertFalse(state.mortgaged)
        assertTrue(issues.any { it.code == ImportIssueCode.DUPLICATE_PROPERTY })
    }

    @Test
    fun `unknown and non-purchasable spaces are dropped`() {
        val issues = mutableListOf<ImportIssue>()
        validate(
            archive(
                listOf(player(0)),
                listOf(
                    ArchiveProperty("no_such_space", 0, false, 0, false),
                    ArchiveProperty("go", 0, false, 0, false)
                )
            ),
            issues
        )

        assertEquals(2, issues.count { it.code == ImportIssueCode.UNKNOWN_SPACE })
    }

    @Test
    fun `bad debts are dropped and valid debts stay`() {
        val issues = mutableListOf<ImportIssue>()
        val result = validate(
            archive(
                listOf(player(0), player(1)),
                debts = listOf(
                    ArchiveDebt(0, 1, 100, 1L),
                    ArchiveDebt(0, 0, 100, 1L),
                    ArchiveDebt(0, 9, 100, 1L),
                    ArchiveDebt(0, 1, 0, 1L),
                    ArchiveDebt(null, 1, 100, 1L)
                )
            ),
            issues
        )

        assertEquals(1, result.debts.size)
        assertEquals(4, issues.count { it.code == ImportIssueCode.INVALID_DEBT })
    }

    @Test
    fun `bad transactions and events are dropped or repaired`() {
        val issues = mutableListOf<ImportIssue>()
        val result = validate(
            archive(
                listOf(player(0), player(1)),
                transactions = listOf(
                    ArchiveTransaction("g", "RENT", 0, 1, 50, null, "", 1L),
                    ArchiveTransaction("g", "NOT_A_TYPE", 0, 1, 50, null, "", 1L),
                    ArchiveTransaction("g", "RENT", 9, 1, 50, null, "", 1L),
                    ArchiveTransaction("g", "TAX", 0, null, 0, null, "", 1L)
                ),
                events = listOf(
                    ArchiveEvent("g", "MOVE", 0, null, "", 1L),
                    ArchiveEvent("g", "BOGUS", 0, null, "", 1L),
                    ArchiveEvent("g", "MOVE", 5, null, "", 1L)
                )
            ),
            issues
        )

        assertEquals(2, result.transactions.size)
        // The first entry stays as it is; the second one lost its unknown sender.
        assertEquals(0, result.transactions.first().fromSeat)
        assertEquals(1, result.transactions.first().toSeat)
        assertNull(result.transactions.last().fromSeat)
        assertEquals(1, result.transactions.last().toSeat)
        assertEquals(2, result.events.size)
        assertNull(result.events.last().playerSeat)
        assertTrue(issues.any { it.code == ImportIssueCode.INVALID_TRANSACTION })
        assertTrue(issues.any { it.code == ImportIssueCode.INVALID_EVENT })
    }

    @Test
    fun `bad game fields are reset`() {
        val issues = mutableListOf<ImportIssue>()
        val result = validate(
            archive(listOf(player(0)), status = "BROKEN", turnNumber = 0),
            issues
        )

        assertEquals("ACTIVE", result.status)
        assertEquals(1, result.turnNumber)
        assertTrue(issues.any { it.code == ImportIssueCode.INVALID_GAME_FIELD })
    }

    @Test
    fun `encode and decode keep the full game`() {
        val archive = archive(
            listOf(player(0, "Alice"), player(1, "Bob")),
            properties = listOf(ArchiveProperty(otherSpace, 1, false, houses = 1, hotel = false)),
            transactions = listOf(ArchiveTransaction("g", "RENT", 1, 0, 75, otherSpace, "rent", 5L)),
            events = listOf(ArchiveEvent("g", "MOVE", 0, otherSpace, "0->1", 6L))
        )
        val game = com.monopolytracker.data.local.GameEntity(
            id = 1L,
            name = "My game",
            boardId = board.boardId,
            boardDataVersion = board.dataVersion,
            status = "ACTIVE",
            currentPlayerId = null,
            freeParkingEnabled = false,
            freeParkingPot = 0,
            enforceInventory = false,
            houseSaleFullPrice = false,
            housesInBank = board.rules.houseSupply,
            hotelsInBank = board.rules.hotelSupply,
            digitStyle = "WESTERN",
            turnNumber = 3,
            createdAt = 1L,
            updatedAt = 1L
        )
        val playerEntities = archive.players.mapIndexed { index, p ->
            com.monopolytracker.data.local.PlayerEntity(
                id = (index + 1).toLong(),
                gameId = 1L,
                seatIndex = p.seatIndex,
                name = p.name,
                tokenColor = p.tokenColor,
                cash = p.cash,
                position = p.position,
                inJail = false,
                jailTurns = 0,
                jailCards = 0,
                bankrupt = false
            )
        }
        val json = GameArchiveCodec.encode(
            game = game,
            players = playerEntities,
            properties = emptyList(),
            debts = emptyList(),
            transactions = emptyList(),
            events = emptyList()
        )
        val decoded = GameArchiveCodec.decode(json)

        assertEquals(board.boardId, decoded.boardId)
        assertEquals("My game", decoded.name)
        assertEquals(3, decoded.turnNumber)
        assertEquals(listOf("Alice", "Bob"), decoded.players.map { it.name })
        assertTrue(decoded.properties.isEmpty())
    }

    @Test
    fun `decode reports broken player entries and skips them`() {
        val json = """
            {
              "format": "monopoly-tracker-game",
              "version": 1,
              "boardId": "${board.boardId}",
              "players": [
                { "seatIndex": 0, "name": "Alice", "tokenColor": "RED", "cash": 1500, "position": 0 },
                { "name": "No seat", "cash": 50 }
              ]
            }
        """.trimIndent()
        val issues = mutableListOf<ImportIssue>()
        val decoded = GameArchiveCodec.decode(json, issues)

        assertEquals(1, decoded.players.size)
        assertEquals("Alice", decoded.players.first().name)
        assertTrue(issues.any { it.code == ImportIssueCode.INVALID_PLAYER })
    }

    @Test
    fun `wrong format, newer version and broken JSON fail the decode`() {
        fun fails(json: String) {
            try {
                GameArchiveCodec.decode(json)
                fail("Expected the decode to fail")
            } catch (_: IllegalArgumentException) {
                // expected
            }
        }

        fails("not json at all")
        fails("""{ "format": "other-app", "version": 1, "boardId": "${board.boardId}", "players": [] }""")
        fails("""{ "format": "monopoly-tracker-game", "version": 99, "boardId": "${board.boardId}", "players": [] }""")
        fails("""{ "format": "monopoly-tracker-game", "version": 1, "boardId": "${board.boardId}", "players": [] }""")
    }
}
