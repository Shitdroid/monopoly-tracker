package com.monopolytracker.domain.rules

import com.monopolytracker.TestBoard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RentCalculatorTest {

    private val board = TestBoard.board()
    private val alice = TestBoard.player(1, "Alice")

    private fun calc(
        spaceId: String,
        properties: List<com.monopolytracker.domain.model.PropertyState>,
        dice: Int? = null,
        currentBoard: com.monopolytracker.domain.model.BoardConfig = board
    ): RentCalculation {
        val space = currentBoard.space(spaceId)!!
        val property = properties.firstOrNull { it.spaceId == spaceId }
            ?: TestBoard.propertyState(spaceId)
        return RentCalculator.calculate(
            board = currentBoard,
            space = space,
            property = property,
            owner = property.ownerId?.let { alice.takeIf { _ -> it == alice.id } },
            properties = properties,
            diceTotal = dice
        )
    }

    private fun owned(
        spaceId: String,
        houses: Int = 0,
        hotel: Boolean = false,
        mortgaged: Boolean = false,
        owner: Long? = alice.id
    ) = TestBoard.propertyState(spaceId, owner, houses, hotel, mortgaged)

    @Test
    fun `base rent applies without the full group`() {
        val result = calc(TestBoard.A, listOf(owned(TestBoard.A)))

        assertEquals(10L, result.amount)
        assertNull(result.blockedReason)
        assertFalse(result.explanation.monopolyDoubled)
    }

    @Test
    fun `base rent doubles with the full colour group`() {
        val result = calc(
            TestBoard.A,
            listOf(owned(TestBoard.A), owned(TestBoard.B), owned(TestBoard.C))
        )

        assertEquals(20L, result.amount)
        assertTrue(result.explanation.monopolyDoubled)
    }

    @Test
    fun `double monopoly rent can be turned off`() {
        val noDouble = TestBoard.board(doubleRentOnMonopoly = false)
        val result = calc(
            TestBoard.A,
            listOf(owned(TestBoard.A), owned(TestBoard.B), owned(TestBoard.C)),
            currentBoard = noDouble
        )

        assertEquals(10L, result.amount)
        assertFalse(result.explanation.monopolyDoubled)
    }

    @Test
    fun `house rent uses the house tier`() {
        val result = calc(TestBoard.A, listOf(owned(TestBoard.A, houses = 2)))

        assertEquals(90L, result.amount)
        assertEquals(2, result.explanation.houses)
    }

    @Test
    fun `four houses use the last tier`() {
        val result = calc(TestBoard.A, listOf(owned(TestBoard.A, houses = 4)))

        assertEquals(250L, result.amount)
    }

    @Test
    fun `hotel rent replaces house rent`() {
        val result = calc(TestBoard.A, listOf(owned(TestBoard.A, hotel = true)))

        assertEquals(350L, result.amount)
        assertTrue(result.explanation.hotel)
        assertEquals(0, result.explanation.houses)
    }

    @Test
    fun `a mortgaged property collects nothing`() {
        val result = calc(TestBoard.A, listOf(owned(TestBoard.A, mortgaged = true)))

        assertEquals(0L, result.amount)
        assertEquals(RentBlockReason.MORTGAGED, result.blockedReason)
    }

    @Test
    fun `an unowned property collects nothing`() {
        val result = calc(TestBoard.A, listOf(owned(TestBoard.A, owner = null)))

        assertEquals(0L, result.amount)
        assertEquals(RentBlockReason.UNOWNED, result.blockedReason)
    }

    @Test
    fun `a non-purchasable space is not rentable`() {
        val result = calc("jail", emptyList())

        assertEquals(RentBlockReason.NOT_RENTABLE, result.blockedReason)
    }

    @Test
    fun `railway rent grows with the count owned`() {
        val one = calc(TestBoard.RAIL1, listOf(owned(TestBoard.RAIL1)))
        assertEquals(25L, one.amount)
        assertEquals(1, one.explanation.ownedRailways)

        val two = calc(
            TestBoard.RAIL1,
            listOf(owned(TestBoard.RAIL1), owned(TestBoard.RAIL2))
        )
        assertEquals(50L, two.amount)
        assertEquals(2, two.explanation.ownedRailways)
    }

    @Test
    fun `a railway owned by another player counts only the payer's owner properties`() {
        val result = calc(
            TestBoard.RAIL1,
            listOf(owned(TestBoard.RAIL1), owned(TestBoard.RAIL2, owner = 2L))
        )

        assertEquals(25L, result.amount)
    }

    @Test
    fun `utility rent multiplies the dice total`() {
        val one = calc(TestBoard.UTIL1, listOf(owned(TestBoard.UTIL1)), dice = 7)
        assertEquals(28L, one.amount)
        assertEquals(4, one.explanation.utilityMultiplier)

        val two = calc(
            TestBoard.UTIL1,
            listOf(owned(TestBoard.UTIL1), owned(TestBoard.UTIL2)),
            dice = 7
        )
        assertEquals(70L, two.amount)
        assertEquals(10, two.explanation.utilityMultiplier)
    }

    @Test
    fun `a utility needs the dice total`() {
        val result = calc(TestBoard.UTIL1, listOf(owned(TestBoard.UTIL1)), dice = null)

        assertEquals(0L, result.amount)
        assertTrue(result.needsDiceTotal)
        assertNull(result.blockedReason)
    }
}
