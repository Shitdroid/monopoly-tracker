package com.monopolytracker.ui.game

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.monopolytracker.R
import com.monopolytracker.data.repository.TradeOffer
import com.monopolytracker.domain.model.GameState
import com.monopolytracker.domain.model.Player
import com.monopolytracker.domain.rules.MoneyFormat
import com.monopolytracker.ui.components.PlayerDot
import com.monopolytracker.ui.components.rememberHaptic
import com.monopolytracker.ui.components.rememberMoneyFormatter

@Composable
fun TradeDialog(
    state: GameState,
    onDismiss: () -> Unit,
    onConfirm: (TradeOffer) -> Unit
) {
    val active = state.activePlayers
    var fromId by remember { mutableStateOf(active.firstOrNull()?.id) }
    var toId by remember { mutableStateOf(active.getOrNull(1)?.id) }
    var fromSelection by remember { mutableStateOf<Set<String>>(emptySet()) }
    var toSelection by remember { mutableStateOf<Set<String>>(emptySet()) }
    var fromCashText by remember { mutableStateOf("") }
    var toCashText by remember { mutableStateOf("") }
    val money = rememberMoneyFormatter(state.board, state.game.digitStyle)
    val haptic = rememberHaptic()

    fun ownedBy(id: Long?): List<Pair<String, String>> =
        state.properties.values
            .filter { it.ownerId == id }
            .mapNotNull { property ->
                state.board.space(property.spaceId)?.let { space ->
                    property.spaceId to state.board.spaceName(space)
                }
            }
            .sortedBy { it.second }

    val fromProperties = ownedBy(fromId)
    val toProperties = ownedBy(toId)
    val fromCash = MoneyFormat.parseAmount(fromCashText) ?: 0L
    val toCash = MoneyFormat.parseAmount(toCashText) ?: 0L
    val fromPlayer = state.player(fromId)
    val toPlayer = state.player(toId)
    val valid = fromId != null && toId != null && fromId != toId &&
        (fromSelection.isNotEmpty() || toSelection.isNotEmpty() || fromCash > 0 || toCash > 0)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.trade_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.trade_side_from), style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 4.dp)) {
                    active.forEach { player ->
                        FilterChip(
                            selected = fromId == player.id,
                            onClick = {
                                fromId = player.id
                                if (toId == player.id) toId = active.firstOrNull { it.id != player.id }?.id
                                fromSelection = emptySet()
                            },
                            label = { Text(player.name) },
                            leadingIcon = { PlayerDot(player.token, 10) },
                            modifier = Modifier.padding(end = 6.dp)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = fromCashText,
                    onValueChange = { fromCashText = it.filter { ch -> ch.isDigit() } },
                    label = { Text(stringResource(R.string.trade_cash_given)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                if (fromProperties.isEmpty()) {
                    Text(
                        stringResource(R.string.trade_no_properties),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column {
                        fromProperties.chunked(2).forEach { pair ->
                            Row {
                                pair.forEach { (spaceId, name) ->
                                    FilterChip(
                                        selected = spaceId in fromSelection,
                                        onClick = {
                                            fromSelection = if (spaceId in fromSelection) {
                                                fromSelection - spaceId
                                            } else fromSelection + spaceId
                                        },
                                        label = { Text(name) },
                                        modifier = Modifier.padding(end = 6.dp, bottom = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                HorizontalDivider()
                Spacer(Modifier.height(10.dp))

                Text(stringResource(R.string.trade_side_to), style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 4.dp)) {
                    active.forEach { player ->
                        FilterChip(
                            selected = toId == player.id,
                            onClick = {
                                toId = player.id
                                if (fromId == player.id) fromId = active.firstOrNull { it.id != player.id }?.id
                                toSelection = emptySet()
                            },
                            label = { Text(player.name) },
                            leadingIcon = { PlayerDot(player.token, 10) },
                            modifier = Modifier.padding(end = 6.dp)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = toCashText,
                    onValueChange = { toCashText = it.filter { ch -> ch.isDigit() } },
                    label = { Text(stringResource(R.string.trade_cash_given)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                if (toProperties.isEmpty()) {
                    Text(
                        stringResource(R.string.trade_no_properties),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column {
                        toProperties.chunked(2).forEach { pair ->
                            Row {
                                pair.forEach { (spaceId, name) ->
                                    FilterChip(
                                        selected = spaceId in toSelection,
                                        onClick = {
                                            toSelection = if (spaceId in toSelection) {
                                                toSelection - spaceId
                                            } else toSelection + spaceId
                                        },
                                        label = { Text(name) },
                                        modifier = Modifier.padding(end = 6.dp, bottom = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (fromPlayer != null && toPlayer != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        stringResource(
                            R.string.trade_side_summary,
                            fromPlayer.name,
                            money.format(fromCash),
                            fromSelection.size
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        stringResource(
                            R.string.trade_side_summary,
                            toPlayer.name,
                            money.format(toCash),
                            toSelection.size
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val from = fromId
                    val to = toId
                    if (from != null && to != null) {
                        haptic()
                        onConfirm(
                            TradeOffer(
                                fromPlayerId = from,
                                toPlayerId = to,
                                fromProperties = fromSelection.toList(),
                                toProperties = toSelection.toList(),
                                fromCash = fromCash,
                                toCash = toCash
                            )
                        )
                    }
                },
                enabled = valid
            ) {
                Text(stringResource(R.string.trade_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

@Composable
fun AuctionDialog(
    state: GameState,
    initialSpaceId: String?,
    onDismiss: () -> Unit,
    onSettle: (spaceId: String, winnerId: Long?, amount: Long) -> Unit
) {
    val available = state.board.purchasableSpaces()
        .filter { state.property(it.id).ownerId == null }
    var spaceId by remember { mutableStateOf(initialSpaceId ?: available.firstOrNull()?.id) }
    var winnerId by remember { mutableStateOf(state.activePlayers.firstOrNull()?.id) }
    var amountText by remember { mutableStateOf("") }
    val haptic = rememberHaptic()
    val space = spaceId?.let { state.board.space(it) }
    val amount = MoneyFormat.parseAmount(amountText) ?: 0L
    val winner = state.player(winnerId)
    val money = rememberMoneyFormatter(state.board, state.game.digitStyle)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.auction_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (available.isEmpty()) {
                    Text(stringResource(R.string.auction_none_available))
                } else {
                    Text(stringResource(R.string.auction_pick_property), style = MaterialTheme.typography.labelLarge)
                    Column {
                        available.chunked(2).forEach { pair ->
                            Row {
                                pair.forEach { candidate ->
                                    FilterChip(
                                        selected = spaceId == candidate.id,
                                        onClick = { spaceId = candidate.id },
                                        label = { Text(state.board.spaceName(candidate)) },
                                        modifier = Modifier.padding(end = 6.dp, bottom = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                    space?.property?.let { data ->
                        Text(
                            stringResource(R.string.price) + ": " + money.format(data.price),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.auction_winner), style = MaterialTheme.typography.labelLarge)
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        state.activePlayers.forEach { player ->
                            FilterChip(
                                selected = winnerId == player.id,
                                onClick = { winnerId = player.id },
                                label = { Text(player.name) },
                                leadingIcon = { PlayerDot(player.token, 10) },
                                modifier = Modifier.padding(end = 6.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it.filter { ch -> ch.isDigit() } },
                        label = { Text(stringResource(R.string.auction_bid)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (winner != null && amount > winner.cash) {
                        Text(
                            stringResource(R.string.negative_cash_hint, money.format(amount - winner.cash)) + " " +
                                stringResource(R.string.debt_not_enough_cash, money.format(winner.cash)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val id = spaceId
                    if (id != null) {
                        haptic()
                        onSettle(id, winnerId, amount)
                    }
                },
                enabled = spaceId != null && winnerId != null && amount > 0
            ) {
                Text(stringResource(R.string.auction_sold))
            }
        },
        dismissButton = {
            TextButton(
                onClick = { spaceId?.let { onSettle(it, null, 0L) } },
                enabled = spaceId != null
            ) {
                Text(stringResource(R.string.auction_no_sale))
            }
        }
    )
}

@Composable
fun BankruptcyDialog(
    state: GameState,
    player: Player,
    onDismiss: () -> Unit,
    onConfirm: (creditorId: Long?) -> Unit
) {
    var creditorId by remember { mutableStateOf<Long?>(null) }
    val owned = state.properties.values.count { it.ownerId == player.id }
    val money = rememberMoneyFormatter(state.board, state.game.digitStyle)
    val haptic = rememberHaptic()
    val others = state.activePlayers.filter { it.id != player.id }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.bankruptcy_title, player.name)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    stringResource(
                        R.string.bankruptcy_body,
                        money.format(player.cash.coerceAtLeast(0)),
                        owned
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.creditor), style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    FilterChip(
                        selected = creditorId == null,
                        onClick = { creditorId = null },
                        label = { Text(stringResource(R.string.bank)) },
                        modifier = Modifier.padding(end = 6.dp)
                    )
                    others.forEach { other ->
                        FilterChip(
                            selected = creditorId == other.id,
                            onClick = { creditorId = other.id },
                            label = { Text(other.name) },
                            leadingIcon = { PlayerDot(other.token, 10) },
                            modifier = Modifier.padding(end = 6.dp)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    if (creditorId == null) stringResource(R.string.bankruptcy_to_bank)
                    else stringResource(R.string.bankruptcy_to_creditor),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { haptic(); onConfirm(creditorId) }) {
                Text(stringResource(R.string.bankruptcy_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}
