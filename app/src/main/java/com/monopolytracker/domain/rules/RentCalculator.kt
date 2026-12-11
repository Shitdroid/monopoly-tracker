package com.monopolytracker.domain.rules

import com.monopolytracker.domain.model.BoardConfig
import com.monopolytracker.domain.model.BoardSpace
import com.monopolytracker.domain.model.GameState
import com.monopolytracker.domain.model.Player
import com.monopolytracker.domain.model.PropertyState
import com.monopolytracker.domain.model.SpaceType

enum class RentBlockReason { UNOWNED, MORTGAGED, NOT_RENTABLE }

data class RentExplanation(
    val baseAmount: Long,
    val houses: Int = 0,
    val hotel: Boolean = false,
    val monopolyDoubled: Boolean = false,
    val ownedRailways: Int = 0,
    val ownedUtilities: Int = 0,
    val utilityMultiplier: Int = 0,
    val diceTotal: Int = 0
)

data class RentCalculation(
    val amount: Long,
    val blockedReason: RentBlockReason? = null,
    val explanation: RentExplanation,
    val needsDiceTotal: Boolean = false
)

object RentCalculator {

    fun calculate(
        board: BoardConfig,
        space: BoardSpace,
        property: PropertyState,
        owner: Player?,
        properties: Collection<PropertyState>,
        diceTotal: Int? = null
    ): RentCalculation {
        val data = space.property
        val emptyExplanation = RentExplanation(baseAmount = 0)
        if (!space.type.isPurchasable || data == null) {
            return RentCalculation(0, RentBlockReason.NOT_RENTABLE, emptyExplanation)
        }
        if (owner == null) {
            return RentCalculation(0, RentBlockReason.UNOWNED, emptyExplanation)
        }
        if (property.mortgaged) {
            return RentCalculation(0, RentBlockReason.MORTGAGED, emptyExplanation)
        }

        return when (space.type) {
            SpaceType.PROPERTY -> {
                val monopoly = board.rules.doubleRentOnMonopoly &&
                    space.groupId != null &&
                    board.spacesOfGroup(space.groupId).all { groupSpace ->
                        properties.firstOrNull { it.spaceId == groupSpace.id }?.ownerId == owner.id
                    }
                when {
                    property.hotel -> RentCalculation(
                        amount = data.rentWithHotel,
                        explanation = RentExplanation(data.baseRent, houses = 0, hotel = true)
                    )

                    property.houses > 0 -> {
                        val tier = data.rentWithHouses.getOrNull(property.houses - 1) ?: data.baseRent
                        RentCalculation(
                            amount = tier,
                            explanation = RentExplanation(data.baseRent, houses = property.houses)
                        )
                    }

                    else -> {
                        val amount = if (monopoly) data.baseRent * 2 else data.baseRent
                        RentCalculation(
                            amount = amount,
                            explanation = RentExplanation(data.baseRent, monopolyDoubled = monopoly)
                        )
                    }
                }
            }

            SpaceType.RAILWAY -> {
                val owned = properties.count { ownedProperty ->
                    ownedProperty.ownerId == owner.id &&
                        board.space(ownedProperty.spaceId)?.type == SpaceType.RAILWAY
                }
                val index = (owned - 1).coerceIn(0, board.rules.railwayRents.lastIndex)
                val amount = board.rules.railwayRents.getOrElse(index) { data.baseRent }
                RentCalculation(
                    amount = amount,
                    explanation = RentExplanation(data.baseRent, ownedRailways = owned)
                )
            }

            SpaceType.UTILITY -> {
                val owned = properties.count { ownedProperty ->
                    ownedProperty.ownerId == owner.id &&
                        board.space(ownedProperty.spaceId)?.type == SpaceType.UTILITY
                }
                val multiplierIndex = (owned - 1).coerceIn(0, board.rules.utilityMultipliers.lastIndex)
                val multiplier = board.rules.utilityMultipliers.getOrElse(multiplierIndex) { 4 }
                if (diceTotal == null || diceTotal <= 0) {
                    RentCalculation(
                        amount = 0,
                        explanation = RentExplanation(0, ownedUtilities = owned, utilityMultiplier = multiplier),
                        needsDiceTotal = true
                    )
                } else {
                    RentCalculation(
                        amount = diceTotal.toLong() * multiplier,
                        explanation = RentExplanation(
                            0,
                            ownedUtilities = owned,
                            utilityMultiplier = multiplier,
                            diceTotal = diceTotal
                        )
                    )
                }
            }

            else -> RentCalculation(0, RentBlockReason.NOT_RENTABLE, emptyExplanation)
        }
    }

    fun calculateForState(state: GameState, spaceId: String, diceTotal: Int? = null): RentCalculation {
        val space = state.board.space(spaceId)
            ?: return RentCalculation(0, RentBlockReason.NOT_RENTABLE, RentExplanation(0))
        val property = state.property(spaceId)
        return calculate(
            board = state.board,
            space = space,
            property = property,
            owner = state.player(property.ownerId),
            properties = state.properties.values,
            diceTotal = diceTotal
        )
    }
}
