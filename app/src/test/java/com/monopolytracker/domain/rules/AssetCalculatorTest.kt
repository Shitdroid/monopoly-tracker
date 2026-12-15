package com.monopolytracker.domain.rules

import com.monopolytracker.TestBoard
import org.junit.Assert.assertEquals
import org.junit.Test

class AssetCalculatorTest {

    @Test
    fun `net worth is cash plus property price and buildings`() {
        val board = TestBoard.board()
        val alice = TestBoard.player(1, "Alice", cash = 1000)
        val state = TestBoard.state(
            board = board,
            players = listOf(alice),
            properties = listOf(
                TestBoard.propertyState(TestBoard.A, 1L),
                TestBoard.propertyState(TestBoard.B, 1L, houses = 2),
                TestBoard.propertyState(TestBoard.D, 1L, hotel = true)
            )
        )

        // 1000 cash + 60 (a) + 60 + 2*50 (b) + 100 + 100 (d with hotel)
        assertEquals(1420L, AssetCalculator.assetValue(state, alice))
    }

    @Test
    fun `a mortgaged property counts at its mortgage value`() {
        val board = TestBoard.board()
        val alice = TestBoard.player(1, "Alice", cash = 100)
        val state = TestBoard.state(
            board = board,
            players = listOf(alice),
            properties = listOf(
                TestBoard.propertyState(TestBoard.A, 1L, mortgaged = true),
                TestBoard.propertyState(TestBoard.D, 1L, mortgaged = true)
            )
        )

        // 100 cash + 30 mortgage value of a + 50 mortgage value of d
        assertEquals(180L, AssetCalculator.assetValue(state, alice))
    }

    @Test
    fun `other players properties are not counted`() {
        val board = TestBoard.board()
        val alice = TestBoard.player(1, "Alice", cash = 500)
        val bob = TestBoard.player(2, "Bob", cash = 500)
        val state = TestBoard.state(
            board = board,
            players = listOf(alice, bob),
            properties = listOf(
                TestBoard.propertyState(TestBoard.A, 2L),
                TestBoard.propertyState(TestBoard.B, 2L, houses = 3)
            )
        )

        assertEquals(500L, AssetCalculator.assetValue(state, alice))
        // 500 cash + 60 (a) + 60 + 3*50 (b)
        assertEquals(770L, AssetCalculator.assetValue(state, bob))
    }
}
