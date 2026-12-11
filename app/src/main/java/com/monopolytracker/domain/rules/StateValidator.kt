package com.monopolytracker.domain.rules

import com.monopolytracker.domain.model.BoardConfig
import com.monopolytracker.domain.model.GameState
import com.monopolytracker.domain.model.Player
import com.monopolytracker.domain.model.PropertyState
import com.monopolytracker.domain.model.SpaceType

enum class IssueSeverity { WARNING, ERROR }

enum class ValidationCode {
    MORTGAGED_WITH_BUILDINGS,
    BUILDINGS_NOT_ALLOWED,
    TOO_MANY_HOUSES,
    HOTEL_WITH_HOUSES,
    BUILDINGS_WITHOUT_MONOPOLY,
    OWNER_REQUIRED_FOR_MORTGAGE,
    BUILDINGS_WITHOUT_OWNER,
    INVENTORY_EXCEEDED,
    BANKRUPT_CURRENT_PLAYER,
    NO_ACTIVE_PLAYER,
    INVALID_POSITION,
    NEGATIVE_CASH,
    NO_PLAYERS,
    DUPLICATE_TOKEN
}

data class ValidationIssue(
    val code: ValidationCode,
    val severity: IssueSeverity,
    val spaceId: String? = null,
    val playerId: Long? = null
)

object StateValidator {

    fun validateProperty(
        board: BoardConfig,
        state: PropertyState,
        properties: Collection<PropertyState>
    ): List<ValidationIssue> {
        val space = board.space(state.spaceId) ?: return emptyList()
        val issues = mutableListOf<ValidationIssue>()
        val ownerId = state.ownerId

        if (!space.type.isPurchasable) {
            if (state.hasBuildings || state.mortgaged || ownerId != null) {
                issues += ValidationIssue(ValidationCode.BUILDINGS_NOT_ALLOWED, IssueSeverity.ERROR, state.spaceId)
            }
            return issues
        }

        if (state.mortgaged && state.hasBuildings) {
            issues += ValidationIssue(ValidationCode.MORTGAGED_WITH_BUILDINGS, IssueSeverity.ERROR, state.spaceId)
        }
        if (state.mortgaged && ownerId == null) {
            issues += ValidationIssue(ValidationCode.OWNER_REQUIRED_FOR_MORTGAGE, IssueSeverity.ERROR, state.spaceId)
        }
        if (state.hasBuildings && ownerId == null) {
            issues += ValidationIssue(ValidationCode.BUILDINGS_WITHOUT_OWNER, IssueSeverity.ERROR, state.spaceId)
        }
        if (!space.type.isBuildingEligible && state.hasBuildings) {
            issues += ValidationIssue(ValidationCode.BUILDINGS_NOT_ALLOWED, IssueSeverity.ERROR, state.spaceId)
        }
        if (state.houses > 4) {
            issues += ValidationIssue(ValidationCode.TOO_MANY_HOUSES, IssueSeverity.ERROR, state.spaceId)
        }
        if (state.hotel && state.houses > 0) {
            issues += ValidationIssue(ValidationCode.HOTEL_WITH_HOUSES, IssueSeverity.ERROR, state.spaceId)
        }
        if (space.type.isBuildingEligible && state.hasBuildings && space.groupId != null) {
            val ownsAll = board.spacesOfGroup(space.groupId).all { groupSpace ->
                properties.firstOrNull { it.spaceId == groupSpace.id }?.ownerId == ownerId
            }
            if (!ownsAll) {
                issues += ValidationIssue(ValidationCode.BUILDINGS_WITHOUT_MONOPOLY, IssueSeverity.WARNING, state.spaceId)
            }
        }
        return issues
    }

    fun inventoryIssues(state: GameState): List<ValidationIssue> {
        val issues = mutableListOf<ValidationIssue>()
        if (!state.game.enforceInventory) return issues
        val houses = state.properties.values.sumOf { it.houses }
        val hotels = state.properties.values.count { it.hotel }
        if (houses > state.game.housesInBank) {
            issues += ValidationIssue(ValidationCode.INVENTORY_EXCEEDED, IssueSeverity.WARNING)
        }
        if (hotels > state.game.hotelsInBank) {
            issues += ValidationIssue(ValidationCode.INVENTORY_EXCEEDED, IssueSeverity.WARNING)
        }
        return issues
    }

    fun playerIssues(board: BoardConfig, player: Player, players: List<Player>): List<ValidationIssue> {
        val issues = mutableListOf<ValidationIssue>()
        if (board.spaceAt(player.position) == null) {
            issues += ValidationIssue(ValidationCode.INVALID_POSITION, IssueSeverity.ERROR, playerId = player.id)
        }
        if (player.cash < 0) {
            issues += ValidationIssue(ValidationCode.NEGATIVE_CASH, IssueSeverity.WARNING, playerId = player.id)
        }
        if (players.count { it.token == player.token } > 1) {
            issues += ValidationIssue(ValidationCode.DUPLICATE_TOKEN, IssueSeverity.WARNING, playerId = player.id)
        }
        return issues
    }

    fun gameIssues(state: GameState): List<ValidationIssue> {
        val issues = mutableListOf<ValidationIssue>()
        val current = state.currentPlayer
        if (state.players.isEmpty()) {
            issues += ValidationIssue(ValidationCode.NO_PLAYERS, IssueSeverity.ERROR)
        }
        if (state.activePlayers.isEmpty()) {
            issues += ValidationIssue(ValidationCode.NO_ACTIVE_PLAYER, IssueSeverity.ERROR)
        }
        if (current == null) {
            issues += ValidationIssue(ValidationCode.NO_ACTIVE_PLAYER, IssueSeverity.WARNING)
        } else if (current.bankrupt) {
            issues += ValidationIssue(ValidationCode.BANKRUPT_CURRENT_PLAYER, IssueSeverity.ERROR, playerId = current.id)
        }
        state.players.forEach { player ->
            issues += playerIssues(state.board, player, state.players)
        }
        state.properties.values.forEach { property ->
            issues += validateProperty(state.board, property, state.properties.values)
        }
        issues += inventoryIssues(state)
        return issues
    }
}
