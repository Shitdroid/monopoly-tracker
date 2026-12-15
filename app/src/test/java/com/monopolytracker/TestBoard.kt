package com.monopolytracker

import com.monopolytracker.domain.model.BoardConfig
import com.monopolytracker.domain.model.BoardCurrency
import com.monopolytracker.domain.model.BoardGroup
import com.monopolytracker.domain.model.BoardLanguage
import com.monopolytracker.domain.model.BoardProperty
import com.monopolytracker.domain.model.BoardRules
import com.monopolytracker.domain.model.BoardSpace
import com.monopolytracker.domain.model.DigitStyle
import com.monopolytracker.domain.model.Game
import com.monopolytracker.domain.model.GameState
import com.monopolytracker.domain.model.GameStatus
import com.monopolytracker.domain.model.LocalizedText
import com.monopolytracker.domain.model.Player
import com.monopolytracker.domain.model.PropertyState
import com.monopolytracker.domain.model.SpaceType
import com.monopolytracker.domain.model.TokenColor

/**
 * A small board for pure unit tests: three brown properties, two pink properties,
 * two railways, two utilities and some simple spaces.
 */
object TestBoard {
    const val BROWN = "brown"
    const val PINK = "pink"
    const val A = "a"
    const val B = "b"
    const val C = "c"
    const val D = "d"
    const val E = "e"
    const val RAIL1 = "r1"
    const val RAIL2 = "r2"
    const val UTIL1 = "u1"
    const val UTIL2 = "u2"
    const val TAX = "tax"

    private fun text(value: String) = LocalizedText(value, value)

    private fun space(
        id: String,
        index: Int,
        type: SpaceType,
        group: String? = null,
        property: BoardProperty? = null,
        taxAmount: Long = 0L
    ) = BoardSpace(
        id = id,
        index = index,
        type = type,
        name = text(id.uppercase()),
        groupId = group,
        property = property,
        taxAmount = taxAmount,
        row = index / 11,
        column = index % 11
    )

    private fun property(
        price: Long = 60,
        buildingCost: Long = 50,
        baseRent: Long = 10,
        rentWithHouses: List<Long> = listOf(30, 90, 160, 250),
        rentWithHotel: Long = 350
    ) = BoardProperty(
        price = price,
        mortgageValue = price / 2,
        buildingCost = buildingCost,
        baseRent = baseRent,
        rentWithHouses = rentWithHouses,
        rentWithHotel = rentWithHotel
    )

    fun board(doubleRentOnMonopoly: Boolean = true, goSalary: Long = 200): BoardConfig {
        val spaces = listOf(
            space("go", 0, SpaceType.GO),
            space(A, 1, SpaceType.PROPERTY, BROWN, property()),
            space(B, 2, SpaceType.PROPERTY, BROWN, property()),
            space(C, 3, SpaceType.PROPERTY, BROWN, property()),
            space(D, 4, SpaceType.PROPERTY, PINK, property(price = 100, buildingCost = 100, baseRent = 20)),
            space(E, 5, SpaceType.PROPERTY, PINK, property(price = 100, buildingCost = 100, baseRent = 20)),
            space(RAIL1, 6, SpaceType.RAILWAY, property = property(price = 200)),
            space(RAIL2, 7, SpaceType.RAILWAY, property = property(price = 200)),
            space(UTIL1, 8, SpaceType.UTILITY, property = property(price = 150)),
            space(UTIL2, 9, SpaceType.UTILITY, property = property(price = 150)),
            space(TAX, 10, SpaceType.TAX, taxAmount = 100),
            space("jail", 11, SpaceType.JAIL),
            space("freeparking", 12, SpaceType.FREE_PARKING)
        )
        return BoardConfig(
            schemaVersion = 1,
            boardId = "test_board",
            dataVersion = 1,
            primaryLanguage = BoardLanguage.EN,
            verified = true,
            displayName = text("Test board"),
            currency = BoardCurrency("TEST", "T"),
            rules = BoardRules(
                startingCash = 1500,
                goSalary = goSalary,
                jailFine = 50,
                houseSupply = 32,
                hotelSupply = 12,
                railwayRents = listOf(25, 50, 100, 200),
                utilityMultipliers = listOf(4, 10),
                mortgageInterestPercent = 10,
                doubleRentOnMonopoly = doubleRentOnMonopoly
            ),
            groups = listOf(
                BoardGroup(BROWN, text("Brown"), "#955436"),
                BoardGroup(PINK, text("Pink"), "#D93A96")
            ),
            spaces = spaces
        )
    }

    fun propertyState(
        spaceId: String,
        ownerId: Long? = null,
        houses: Int = 0,
        hotel: Boolean = false,
        mortgaged: Boolean = false,
        gameId: Long = 1L
    ) = PropertyState(gameId, spaceId, ownerId, mortgaged, houses, hotel)

    fun player(
        id: Long,
        name: String = "Player $id",
        cash: Long = 1500,
        position: Int = 0,
        token: TokenColor = TokenColor.entries[((id - 1) % TokenColor.entries.size).toInt()],
        bankrupt: Boolean = false
    ) = Player(
        id = id,
        gameId = 1L,
        seatIndex = (id - 1).toInt(),
        name = name,
        token = token,
        cash = cash,
        position = position,
        inJail = false,
        jailTurns = 0,
        jailCards = 0,
        bankrupt = bankrupt
    )

    fun state(
        board: BoardConfig = board(),
        players: List<Player> = listOf(player(1, "Alice")),
        properties: List<PropertyState> = emptyList(),
        currentPlayerId: Long? = players.firstOrNull()?.id,
        enforceInventory: Boolean = false,
        housesInBank: Int = board.rules.houseSupply,
        hotelsInBank: Int = board.rules.hotelSupply,
        houseSaleFullPrice: Boolean = false
    ) = GameState(
        game = Game(
            id = 1L,
            name = "Test game",
            boardId = board.boardId,
            boardDataVersion = board.dataVersion,
            status = GameStatus.ACTIVE,
            currentPlayerId = currentPlayerId,
            freeParkingEnabled = false,
            freeParkingPot = 0L,
            enforceInventory = enforceInventory,
            houseSaleFullPrice = houseSaleFullPrice,
            housesInBank = housesInBank,
            hotelsInBank = hotelsInBank,
            digitStyle = DigitStyle.WESTERN,
            turnNumber = 1,
            createdAt = 1L
        ),
        board = board,
        players = players,
        properties = properties.associateBy { it.spaceId },
        transactions = emptyList(),
        events = emptyList(),
        canUndo = false
    )
}
