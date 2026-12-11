package com.monopolytracker.domain.rules

import com.monopolytracker.domain.model.GameState
import com.monopolytracker.domain.model.Player

object AssetCalculator {

    fun assetValue(state: GameState, player: Player): Long {
        val propertyValue = state.properties.values
            .filter { it.ownerId == player.id }
            .sumOf { property ->
                val space = state.board.space(property.spaceId) ?: return@sumOf 0L
                val data = space.property ?: return@sumOf 0L
                val base = if (property.mortgaged) data.mortgageValue else data.price
                val buildings = if (property.hotel) {
                    data.buildingCost
                } else {
                    data.buildingCost * property.houses
                }
                base + buildings
            }
        return player.cash + propertyValue
    }
}
