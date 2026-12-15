package com.monopolytracker.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.monopolytracker.R
import com.monopolytracker.data.repository.ImportIssue
import com.monopolytracker.data.repository.ImportIssueCode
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

@Composable
fun ImportIssue.text(): String = when (code) {
    ImportIssueCode.DUPLICATE_SEAT -> stringResource(R.string.import_issue_duplicate_seat, detail)
    ImportIssueCode.INVALID_PLAYER -> stringResource(R.string.import_issue_invalid_player)
    ImportIssueCode.INVALID_POSITION -> stringResource(R.string.import_issue_invalid_position, detail)
    ImportIssueCode.UNKNOWN_SPACE -> stringResource(R.string.import_issue_unknown_space, detail.ifBlank { "—" })
    ImportIssueCode.DUPLICATE_PROPERTY -> stringResource(R.string.import_issue_duplicate_property, detail)
    ImportIssueCode.UNKNOWN_OWNER -> stringResource(R.string.import_issue_unknown_owner, detail)
    ImportIssueCode.INVALID_BUILDINGS -> stringResource(R.string.import_issue_invalid_buildings, detail)
    ImportIssueCode.BUILDINGS_NOT_ALLOWED -> stringResource(R.string.import_issue_buildings_not_allowed, detail)
    ImportIssueCode.BUILDINGS_WITHOUT_MONOPOLY -> stringResource(R.string.import_issue_buildings_without_monopoly, detail)
    ImportIssueCode.MORTGAGED_WITH_BUILDINGS -> stringResource(R.string.import_issue_mortgaged_with_buildings, detail)
    ImportIssueCode.MORTGAGED_WITHOUT_OWNER -> stringResource(R.string.import_issue_mortgaged_without_owner, detail)
    ImportIssueCode.BUILDINGS_WITHOUT_OWNER -> stringResource(R.string.import_issue_buildings_without_owner, detail)
    ImportIssueCode.INVALID_DEBT -> stringResource(R.string.import_issue_invalid_debt)
    ImportIssueCode.INVALID_TRANSACTION -> stringResource(R.string.import_issue_invalid_transaction, detail.ifBlank { "—" })
    ImportIssueCode.INVALID_EVENT -> stringResource(R.string.import_issue_invalid_event, detail.ifBlank { "—" })
    ImportIssueCode.INVALID_GAME_FIELD -> stringResource(R.string.import_issue_invalid_game_field)
}
