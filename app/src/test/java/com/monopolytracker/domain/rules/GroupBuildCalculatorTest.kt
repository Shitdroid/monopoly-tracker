package com.monopolytracker.domain.rules

import com.monopolytracker.TestBoard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupBuildCalculatorTest {

    private val board = TestBoard.board()
    private val owner = 1L

    private fun ownedGroup() = listOf(
        TestBoard.propertyState(TestBoard.A, owner),
        TestBoard.propertyState(TestBoard.B, owner),
        TestBoard.propertyState(TestBoard.C, owner)
    )

    private fun houses(
        plan: GroupBuildPlan,
        spaceId: String,
        unchanged: Pair<Int, Boolean> = 0 to false
    ): Pair<Int, Boolean> {
        val state = plan.changes[spaceId] ?: return unchanged
        return state.houses to state.hotel
    }

    @Test
    fun `buy five houses on three locations gives 2, 2, 1`() {
        val plan = GroupBuildCalculator.plan(
            board, TestBoard.BROWN, ownedGroup(), BuildDirection.BUY, 5
        )

        assertTrue(plan.isValid)
        assertEquals(5, plan.steps)
        assertEquals(250L, plan.totalMoney)
        assertEquals(2 to false, houses(plan, TestBoard.A))
        assertEquals(2 to false, houses(plan, TestBoard.B))
        assertEquals(1 to false, houses(plan, TestBoard.C))
        assertEquals(owner, plan.ownerId)
    }

    @Test
    fun `buy four houses on three locations gives 2, 1, 1`() {
        val plan = GroupBuildCalculator.plan(
            board, TestBoard.BROWN, ownedGroup(), BuildDirection.BUY, 4
        )

        assertEquals(4, plan.steps)
        assertEquals(2 to false, houses(plan, TestBoard.A))
        assertEquals(1 to false, houses(plan, TestBoard.B))
        assertEquals(1 to false, houses(plan, TestBoard.C))
    }

    @Test
    fun `a group of two shares houses evenly`() {
        val properties = listOf(
            TestBoard.propertyState(TestBoard.D, owner),
            TestBoard.propertyState(TestBoard.E, owner)
        )
        val plan = GroupBuildCalculator.plan(board, TestBoard.PINK, properties, BuildDirection.BUY, 3)

        assertEquals(3, plan.steps)
        assertEquals(2 to false, houses(plan, TestBoard.D))
        assertEquals(1 to false, houses(plan, TestBoard.E))
        assertEquals(300L, plan.totalMoney)
    }

    @Test
    fun `the thirteenth house becomes a hotel`() {
        val plan = GroupBuildCalculator.plan(
            board, TestBoard.BROWN, ownedGroup(), BuildDirection.BUY, 13
        )

        assertEquals(13, plan.steps)
        assertEquals(650L, plan.totalMoney)
        assertEquals(0 to true, houses(plan, TestBoard.A))
        assertEquals(4 to false, houses(plan, TestBoard.B))
        assertEquals(4 to false, houses(plan, TestBoard.C))
    }

    @Test
    fun `houses beyond all hotels are blocked`() {
        val full = listOf(
            TestBoard.propertyState(TestBoard.A, owner, hotel = true),
            TestBoard.propertyState(TestBoard.B, owner, hotel = true),
            TestBoard.propertyState(TestBoard.C, owner, hotel = true)
        )
        val plan = GroupBuildCalculator.plan(board, TestBoard.BROWN, full, BuildDirection.BUY, 1)

        assertFalse(plan.isValid)
        assertEquals(GroupBuildBlockReason.FULL, plan.blockedReason)
        assertEquals(0, plan.steps)
        assertTrue(plan.changes.isEmpty())
    }

    @Test
    fun `buying stops at the remaining capacity`() {
        val properties = listOf(
            TestBoard.propertyState(TestBoard.A, owner, hotel = true),
            TestBoard.propertyState(TestBoard.B, owner, hotel = true),
            TestBoard.propertyState(TestBoard.C, owner, houses = 2)
        )
        val plan = GroupBuildCalculator.plan(board, TestBoard.BROWN, properties, BuildDirection.BUY, 10)

        // Two houses take C from 2 to 4; the third one becomes the hotel.
        assertEquals(3, plan.steps)
        assertEquals(0 to true, houses(plan, TestBoard.C))
    }

    @Test
    fun `sell takes houses from the locations with the most houses`() {
        val properties = listOf(
            TestBoard.propertyState(TestBoard.A, owner, houses = 1),
            TestBoard.propertyState(TestBoard.B, owner, houses = 2),
            TestBoard.propertyState(TestBoard.C, owner, houses = 1)
        )
        val plan = GroupBuildCalculator.plan(board, TestBoard.BROWN, properties, BuildDirection.SELL, 2)

        assertEquals(2, plan.steps)
        // The building cost is 50 and a sold house returns half, so two houses give 50 back.
        assertEquals(50L, plan.totalMoney)
        // First B goes from 2 to 1, then the tie at 1 starts with A.
        assertEquals(0 to false, houses(plan, TestBoard.A))
        assertEquals(1 to false, houses(plan, TestBoard.B))
        assertEquals(1 to false, houses(plan, TestBoard.C, unchanged = 1 to false))
    }

    @Test
    fun `selling a hotel leaves four houses`() {
        val properties = listOf(
            TestBoard.propertyState(TestBoard.A, owner, hotel = true),
            TestBoard.propertyState(TestBoard.B, owner, houses = 4),
            TestBoard.propertyState(TestBoard.C, owner, houses = 4)
        )
        val plan = GroupBuildCalculator.plan(board, TestBoard.BROWN, properties, BuildDirection.SELL, 1)

        assertEquals(1, plan.steps)
        assertEquals(25L, plan.totalMoney)
        assertEquals(4 to false, houses(plan, TestBoard.A))
    }

    @Test
    fun `full price sale returns the full building cost`() {
        val properties = listOf(
            TestBoard.propertyState(TestBoard.A, owner, houses = 1),
            TestBoard.propertyState(TestBoard.B, owner, houses = 1),
            TestBoard.propertyState(TestBoard.C, owner, houses = 1)
        )
        val plan = GroupBuildCalculator.plan(
            board, TestBoard.BROWN, properties, BuildDirection.SELL, 2, houseSaleFullPrice = true
        )

        assertEquals(100L, plan.totalMoney)
    }

    @Test
    fun `selling from an empty group is blocked`() {
        val plan = GroupBuildCalculator.plan(
            board, TestBoard.BROWN, ownedGroup(), BuildDirection.SELL, 1
        )

        assertFalse(plan.isValid)
        assertEquals(GroupBuildBlockReason.NONE_LEFT, plan.blockedReason)
        assertNull(plan.changes[TestBoard.A])
    }

    @Test
    fun `the whole group must have one owner`() {
        val partial = listOf(
            TestBoard.propertyState(TestBoard.A, owner),
            TestBoard.propertyState(TestBoard.B, 2L),
            TestBoard.propertyState(TestBoard.C, owner)
        )
        val plan = GroupBuildCalculator.plan(board, TestBoard.BROWN, partial, BuildDirection.BUY, 1)

        assertEquals(GroupBuildBlockReason.NOT_OWNED, plan.blockedReason)
        assertFalse(plan.isValid)
    }

    @Test
    fun `an unowned group is blocked`() {
        val unowned = listOf(
            TestBoard.propertyState(TestBoard.A, null),
            TestBoard.propertyState(TestBoard.B, null),
            TestBoard.propertyState(TestBoard.C, null)
        )
        val plan = GroupBuildCalculator.plan(board, TestBoard.BROWN, unowned, BuildDirection.BUY, 1)

        assertEquals(GroupBuildBlockReason.NOT_OWNED, plan.blockedReason)
    }

    @Test
    fun `a mortgaged location blocks the whole group`() {
        val mortgaged = listOf(
            TestBoard.propertyState(TestBoard.A, owner),
            TestBoard.propertyState(TestBoard.B, owner, mortgaged = true),
            TestBoard.propertyState(TestBoard.C, owner)
        )
        val plan = GroupBuildCalculator.plan(board, TestBoard.BROWN, mortgaged, BuildDirection.BUY, 1)

        assertEquals(GroupBuildBlockReason.MORTGAGED, plan.blockedReason)
        assertFalse(plan.isValid)
    }

    @Test
    fun `zero houses changes nothing`() {
        val plan = GroupBuildCalculator.plan(
            board, TestBoard.BROWN, ownedGroup(), BuildDirection.BUY, 0
        )

        assertEquals(GroupBuildBlockReason.NOTHING_CHANGED, plan.blockedReason)
        assertFalse(plan.isValid)
    }

    @Test
    fun `an unknown group is blocked`() {
        val plan = GroupBuildCalculator.plan(
            board, "none", ownedGroup(), BuildDirection.BUY, 1
        )

        assertEquals(GroupBuildBlockReason.NOT_A_GROUP, plan.blockedReason)
    }
}
