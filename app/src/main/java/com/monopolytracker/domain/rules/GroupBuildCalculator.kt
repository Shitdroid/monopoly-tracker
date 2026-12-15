package com.monopolytracker.domain.rules

import com.monopolytracker.domain.model.BoardConfig
import com.monopolytracker.domain.model.BoardSpace
import com.monopolytracker.domain.model.PropertyState

enum class BuildDirection { BUY, SELL }

enum class GroupBuildBlockReason {
    NOT_A_GROUP,
    NOT_OWNED,
    MORTGAGED,
    FULL,
    NONE_LEFT,
    NOTHING_CHANGED
}

/**
 * The result of buying or selling houses for one colour group.
 *
 * [steps] is the number of buildings actually added or removed. The app adds a house to the
 * location with the fewest houses one at a time, so a group of three gets 2, 2, 1 from five
 * houses and 1, 1, 2 from four. A fifth house on a location becomes a hotel.
 */
data class GroupBuildPlan(
    val groupId: String,
    val ownerId: Long?,
    val direction: BuildDirection,
    val steps: Int,
    val totalMoney: Long,
    val changes: Map<String, PropertyState>,
    val blockedReason: GroupBuildBlockReason?
) {
    val isValid: Boolean
        get() = blockedReason == null && steps > 0
}

object GroupBuildCalculator {

    const val MAX_HOUSES = 4
    const val HOTEL_LEVEL = 5

    fun spaces(board: BoardConfig, groupId: String): List<BoardSpace> =
        board.spacesOfGroup(groupId)
            .filter { it.type.isBuildingEligible }
            .sortedBy { it.index }

    fun plan(
        board: BoardConfig,
        groupId: String,
        properties: Collection<PropertyState>,
        direction: BuildDirection,
        count: Int,
        houseSaleFullPrice: Boolean = false,
        gameId: Long = 0L
    ): GroupBuildPlan {
        val groupSpaces = spaces(board, groupId)
        fun blocked(reason: GroupBuildBlockReason, ownerId: Long? = null) =
            GroupBuildPlan(groupId, ownerId, direction, 0, 0L, emptyMap(), reason)

        if (groupSpaces.isEmpty()) return blocked(GroupBuildBlockReason.NOT_A_GROUP)

        val byId = properties.associateBy { it.spaceId }
        val current = groupSpaces.associate { space ->
            val state = byId[space.id] ?: PropertyState(gameId, space.id, null, false, 0, false)
            space.id to state
        }
        val ownerId = current.values.first().ownerId
        if (ownerId == null || current.values.any { it.ownerId != ownerId }) {
            return blocked(GroupBuildBlockReason.NOT_OWNED)
        }
        if (current.values.any { it.mortgaged }) {
            return blocked(GroupBuildBlockReason.MORTGAGED, ownerId)
        }
        if (count <= 0) return blocked(GroupBuildBlockReason.NOTHING_CHANGED, ownerId)

        val levels = current.mapValues { (_, state) -> levelOf(state) }.toMutableMap()
        val working = current.toMutableMap()
        val ids = groupSpaces.map { it.id }
        var steps = 0

        while (steps < count) {
            if (direction == BuildDirection.BUY) {
                val target = ids
                    .filter { (levels[it] ?: 0) < HOTEL_LEVEL }
                    .minByOrNull { levels[it] ?: 0 }
                    ?: break
                val next = (levels.getValue(target)) + 1
                levels[target] = next
                val state = working.getValue(target)
                working[target] = if (next == HOTEL_LEVEL) {
                    state.copy(houses = 0, hotel = true)
                } else {
                    state.copy(houses = next, hotel = false)
                }
            } else {
                val target = ids
                    .filter { (levels[it] ?: 0) > 0 }
                    .maxByOrNull { levels[it] ?: 0 }
                    ?: break
                val next = (levels.getValue(target)) - 1
                levels[target] = next
                val state = working.getValue(target)
                working[target] = if (state.hotel && next == MAX_HOUSES) {
                    state.copy(houses = MAX_HOUSES, hotel = false)
                } else {
                    state.copy(houses = next, hotel = false)
                }
            }
            steps++
        }

        if (steps == 0) {
            return blocked(
                if (direction == BuildDirection.BUY) GroupBuildBlockReason.FULL
                else GroupBuildBlockReason.NONE_LEFT,
                ownerId
            )
        }

        val buildingCost = groupSpaces.firstNotNullOfOrNull { board.space(it.id)?.property?.buildingCost } ?: 0L
        val saleFactor = if (houseSaleFullPrice) 1 else 2
        val totalMoney = if (direction == BuildDirection.BUY) {
            buildingCost * steps
        } else {
            buildingCost * steps / saleFactor
        }
        val changes = groupSpaces.mapNotNull { space ->
            val before = current.getValue(space.id)
            val after = working.getValue(space.id)
            if (before.houses == after.houses && before.hotel == after.hotel) null
            else space.id to after
        }.toMap()

        return GroupBuildPlan(
            groupId = groupId,
            ownerId = ownerId,
            direction = direction,
            steps = steps,
            totalMoney = totalMoney,
            changes = changes,
            blockedReason = null
        )
    }

    fun levelOf(state: PropertyState): Int =
        if (state.hotel) HOTEL_LEVEL else state.houses.coerceIn(0, MAX_HOUSES)
}
