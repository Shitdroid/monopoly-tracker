package com.monopolytracker.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.monopolytracker.R
import com.monopolytracker.domain.model.BoardConfig
import com.monopolytracker.domain.rules.ValidationCode
import com.monopolytracker.domain.rules.ValidationIssue

@Composable
fun ValidationIssue.text(board: BoardConfig?, players: List<String> = emptyList()): String {
    val space = spaceId?.let { board?.space(it) }
    val spaceName = if (space != null && board != null) board.spaceName(space) else ""
    val playerName = playerId?.let { id ->
        players.getOrNull((id - 1).toInt())
    } ?: ""
    return when (code) {
        ValidationCode.MORTGAGED_WITH_BUILDINGS -> stringResource(R.string.issue_mortgaged_with_buildings, spaceName)
        ValidationCode.BUILDINGS_NOT_ALLOWED -> stringResource(R.string.issue_buildings_not_allowed, spaceName)
        ValidationCode.TOO_MANY_HOUSES -> stringResource(R.string.issue_too_many_houses, spaceName)
        ValidationCode.HOTEL_WITH_HOUSES -> stringResource(R.string.issue_hotel_with_houses, spaceName)
        ValidationCode.BUILDINGS_WITHOUT_MONOPOLY -> stringResource(R.string.issue_buildings_without_monopoly, spaceName)
        ValidationCode.OWNER_REQUIRED_FOR_MORTGAGE -> stringResource(R.string.issue_owner_required_for_mortgage, spaceName)
        ValidationCode.BUILDINGS_WITHOUT_OWNER -> stringResource(R.string.issue_buildings_without_owner, spaceName)
        ValidationCode.INVENTORY_EXCEEDED -> stringResource(R.string.issue_inventory_exceeded)
        ValidationCode.BANKRUPT_CURRENT_PLAYER -> stringResource(R.string.issue_bankrupt_current_player)
        ValidationCode.NO_ACTIVE_PLAYER -> stringResource(R.string.issue_no_active_player)
        ValidationCode.INVALID_POSITION -> stringResource(R.string.issue_invalid_position, playerName)
        ValidationCode.NEGATIVE_CASH -> stringResource(R.string.issue_negative_cash, playerName)
        ValidationCode.NO_PLAYERS -> stringResource(R.string.issue_no_players)
        ValidationCode.DUPLICATE_TOKEN -> stringResource(R.string.issue_duplicate_token, playerName)
    }
}
