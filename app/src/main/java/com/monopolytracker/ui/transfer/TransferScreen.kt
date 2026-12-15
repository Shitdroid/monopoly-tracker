package com.monopolytracker.ui.transfer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.monopolytracker.AppContainer
import com.monopolytracker.R
import com.monopolytracker.domain.model.GameState
import com.monopolytracker.domain.model.TransactionType
import com.monopolytracker.domain.rules.MoneyFormat
import com.monopolytracker.ui.components.AmountKeypad
import com.monopolytracker.ui.components.EmptyState
import com.monopolytracker.ui.components.NegativeCashDialog
import com.monopolytracker.ui.components.SectionCard
import com.monopolytracker.ui.components.rememberHaptic
import com.monopolytracker.ui.components.rememberMoneyFormatter
import com.monopolytracker.ui.components.text
import com.monopolytracker.ui.game.GameViewModel
import com.monopolytracker.ui.game.defaultTransferTypes
import com.monopolytracker.ui.game.labelRes

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransferScreen(
    container: AppContainer,
    gameId: Long,
    onBack: () -> Unit
) {
    val viewModel: GameViewModel = viewModel(
        key = "game-$gameId",
        factory = viewModelFactory { initializer { GameViewModel(container, gameId) } }
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val negativePrompt by viewModel.negativePrompt.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val haptic = rememberHaptic()

    val messageText = message?.text()
    LaunchedEffect(message) {
        if (message != null && messageText != null) {
            snackbarHostState.showSnackbar(messageText)
            viewModel.dismissMessage()
        }
    }

    val gameState = state
    if (gameState == null) {
        EmptyState(stringResource(R.string.loading))
        return
    }
    val money = rememberMoneyFormatter(gameState.board, gameState.game.digitStyle)
    var fromId by remember { mutableStateOf<Long?>(null) }
    var toId by remember { mutableStateOf<Long?>(null) }
    var type by remember { mutableStateOf(TransactionType.OTHER) }
    var amountText by remember { mutableStateOf("") }
    val amount = MoneyFormat.parseAmount(amountText) ?: 0L

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.record_transfer)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionCard(title = stringResource(R.string.transaction_type)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        defaultTransferTypes.chunked(3).forEach { rowTypes ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                rowTypes.forEach { transactionType ->
                                    FilterChip(
                                        selected = type == transactionType,
                                        onClick = { type = transactionType },
                                        label = { Text(stringResource(transactionType.labelRes())) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                SectionCard(title = stringResource(R.string.from_to)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PartySelector(
                            state = gameState,
                            label = stringResource(R.string.from),
                            selectedId = fromId,
                            onSelect = { fromId = it }
                        )
                        PartySelector(
                            state = gameState,
                            label = stringResource(R.string.to),
                            selectedId = toId,
                            onSelect = { toId = it }
                        )
                    }
                }
            }

            item {
                SectionCard(title = stringResource(R.string.amount)) {
                    Text(
                        stringResource(
                            R.string.transfer_summary,
                            fromName(gameState, fromId),
                            toName(gameState, toId),
                            money.format(amount)
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.padding(4.dp))
                    AmountKeypad(
                        value = amountText,
                        onValueChange = { amountText = it },
                        currency = gameState.board.currency,
                        digitStyle = gameState.game.digitStyle,
                        presets = presetsFor(gameState)
                    )
                }
            }

            item {
                Button(
                    onClick = {
                        haptic()
                        viewModel.transfer(type, fromId, toId, amount) {
                            amountText = ""
                        }
                    },
                    enabled = amount > 0 && (fromId != null || toId != null),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            }
        }
    }

    negativePrompt?.let { prompt ->
        NegativeCashDialog(
            state = gameState,
            prompt = prompt,
            onConfirm = viewModel::confirmNegativePrompt,
            onDismiss = viewModel::dismissNegativePrompt
        )
    }
}

@Composable
private fun PartySelector(
    state: GameState,
    label: String,
    selectedId: Long?,
    onSelect: (Long?) -> Unit
) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
                selected = selectedId == null,
                onClick = { onSelect(null) },
                label = { Text(stringResource(R.string.bank)) }
            )
            state.players.forEach { player ->
                FilterChip(
                    selected = selectedId == player.id,
                    onClick = { onSelect(player.id) },
                    label = { Text(player.name) }
                )
            }
        }
    }
}

private fun fromName(state: GameState, id: Long?): String =
    id?.let { state.player(it)?.name } ?: "Bank"

private fun toName(state: GameState, id: Long?): String =
    id?.let { state.player(it)?.name } ?: "Bank"

private fun presetsFor(state: GameState): List<Long> =
    if (state.board.currency.code == "BDT") {
        listOf(20, 50, 100, 500, 1000, 2000, 5000)
    } else {
        listOf(10, 20, 50, 100, 200, 500, 1000)
    }
