package com.monopolytracker.domain.rules

import com.monopolytracker.TestBoard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StateValidatorTest {

    private val board = TestBoard.board()

    private fun codes(
        spaceId: String,
        state: com.monopolytracker.domain.model.PropertyState,
        others: List<com.monopolytracker.domain.model.PropertyState> = emptyList()
    ): List<ValidationCode> =
        StateValidator.validateProperty(board, state, others + state).map { it.code }

    @Test
    fun `a valid property with buildings and a full group has no issues`() {
        val properties = listOf(
            TestBoard.propertyState(TestBoard.A, 1L, houses = 2),
            TestBoard.propertyState(TestBoard.B, 1L, houses = 2),
            TestBoard.propertyState(TestBoard.C, 1L, houses = 1)
        )
        assertTrue(StateValidator.validateProperty(board, properties[0], properties).isEmpty())
    }

    @Test
    fun `more than four houses is an error`() {
        val state = TestBoard.propertyState(TestBoard.A, 1L, houses = 5)
        val issues = StateValidator.validateProperty(board, state, listOf(state))
        assertTrue(issues.any {
            it.code == ValidationCode.TOO_MANY_HOUSES && it.severity == IssueSeverity.ERROR
        })
    }

    @Test
    fun `a hotel and houses at the same time is an error`() {
        val state = TestBoard.propertyState(TestBoard.A, 1L, houses = 1, hotel = true)
        val issues = StateValidator.validateProperty(board, state, listOf(state))
        assertTrue(issues.any { it.code == ValidationCode.HOTEL_WITH_HOUSES })
    }

    @Test
    fun `a mortgaged property with buildings is an error`() {
        val state = TestBoard.propertyState(TestBoard.A, 1L, houses = 1, mortgaged = true)
        val issues = StateValidator.validateProperty(board, state, listOf(state))
        assertTrue(issues.any {
            it.code == ValidationCode.MORTGAGED_WITH_BUILDINGS && it.severity == IssueSeverity.ERROR
        })
    }

    @Test
    fun `buildings without an owner are an error`() {
        val state = TestBoard.propertyState(TestBoard.A, null, houses = 1)
        val issues = StateValidator.validateProperty(board, state, listOf(state))
        assertTrue(issues.any {
            it.code == ValidationCode.BUILDINGS_WITHOUT_OWNER && it.severity == IssueSeverity.ERROR
        })
    }

    @Test
    fun `buildings on a partial group are a warning`() {
        val properties = listOf(
            TestBoard.propertyState(TestBoard.A, 1L, houses = 1),
            TestBoard.propertyState(TestBoard.B, 2L),
            TestBoard.propertyState(TestBoard.C, null)
        )
        val issues = StateValidator.validateProperty(board, properties[0], properties)
        assertTrue(issues.any {
            it.code == ValidationCode.BUILDINGS_WITHOUT_MONOPOLY && it.severity == IssueSeverity.WARNING
        })
    }

    @Test
    fun `a railway cannot have buildings`() {
        val state = TestBoard.propertyState(TestBoard.RAIL1, 1L, houses = 1)
        val issues = StateValidator.validateProperty(board, state, listOf(state))
        assertTrue(issues.any { it.code == ValidationCode.BUILDINGS_NOT_ALLOWED })
    }

    @Test
    fun `a mortgaged property without an owner is an error`() {
        val state = TestBoard.propertyState(TestBoard.A, null, mortgaged = true)
        val issues = StateValidator.validateProperty(board, state, listOf(state))
        assertTrue(issues.any { it.code == ValidationCode.OWNER_REQUIRED_FOR_MORTGAGE })
    }

    @Test
    fun `inventory checks run only when enforcement is on`() {
        val properties = listOf(
            TestBoard.propertyState(TestBoard.A, 1L, houses = 4),
            TestBoard.propertyState(TestBoard.B, 1L, houses = 4),
            TestBoard.propertyState(TestBoard.C, 1L, houses = 4)
        )
        val enforced = TestBoard.state(
            board = board,
            properties = properties,
            enforceInventory = true,
            housesInBank = 10
        )
        val relaxed = TestBoard.state(
            board = board,
            properties = properties,
            enforceInventory = false,
            housesInBank = 10
        )

        assertTrue(StateValidator.inventoryIssues(enforced).any { it.code == ValidationCode.INVENTORY_EXCEEDED })
        assertTrue(StateValidator.inventoryIssues(relaxed).isEmpty())
    }

    @Test
    fun `hotel inventory is checked too`() {
        val state = TestBoard.state(
            board = board,
            properties = listOf(TestBoard.propertyState(TestBoard.A, 1L, hotel = true)),
            enforceInventory = true,
            hotelsInBank = 0
        )
        assertEquals(
            1,
            StateValidator.inventoryIssues(state).count { it.code == ValidationCode.INVENTORY_EXCEEDED }
        )
    }

    @Test
    fun `player checks find a bad position, negative cash and a shared token`() {
        val alice = TestBoard.player(1, "Alice", cash = -100, position = 99)
        val bob = TestBoard.player(2, "Bob", token = com.monopolytracker.domain.model.TokenColor.RED)

        val aliceIssues = StateValidator.playerIssues(board, alice, listOf(alice, bob)).map { it.code }
        assertTrue(ValidationCode.INVALID_POSITION in aliceIssues)
        assertTrue(ValidationCode.NEGATIVE_CASH in aliceIssues)
        assertTrue(ValidationCode.DUPLICATE_TOKEN in aliceIssues)
    }

    @Test
    fun `a bankrupt current player is an error`() {
        val alice = TestBoard.player(1, "Alice", bankrupt = true)
        val bob = TestBoard.player(2, "Bob")
        val state = TestBoard.state(board = board, players = listOf(alice, bob), currentPlayerId = 1L)

        assertTrue(
            StateValidator.gameIssues(state).any {
                it.code == ValidationCode.BANKRUPT_CURRENT_PLAYER && it.severity == IssueSeverity.ERROR
            }
        )
    }
}
