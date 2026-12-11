package com.monopolytracker.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.monopolytracker.domain.model.GameEventType
import com.monopolytracker.domain.model.GameState
import com.monopolytracker.ui.components.EmptyState
import com.monopolytracker.ui.components.rememberMoneyFormatter
import com.monopolytracker.ui.game.GameViewModel
import com.monopolytracker.ui.game.labelRes
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    container: AppContainer,
    gameId: Long,
    onBack: () -> Unit
) {
    val viewModel: GameViewModel = viewModel(
        key = "game-$gameId",
        factory = viewModelFactory { initializer { GameViewModel(container, gameId) } }
    )
    val state by viewModel.state.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.history)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        val gameState = state
        if (gameState == null) {
            EmptyState(stringResource(R.string.loading), Modifier.padding(innerPadding))
            return@Scaffold
        }
        if (gameState.transactions.isEmpty() && gameState.events.isEmpty()) {
            EmptyState(stringResource(R.string.history_empty), Modifier.padding(innerPadding))
            return@Scaffold
        }
        val money = rememberMoneyFormatter(gameState.board, gameState.game.digitStyle)
        val formatter = SimpleDateFormat("d MMM, HH:mm", Locale.getDefault())
        LazyColumn(
            modifier = Modifier.padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            item {
                Text(
                    stringResource(R.string.transactions),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            items(gameState.transactions, key = { "tx-${it.id}" }) { transaction ->
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Row(Modifier.fillMaxWidth()) {
                        Text(
                            stringResource(transaction.type.labelRes()),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            money.format(transaction.amount),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Text(
                        buildString {
                            append(fromLabel(gameState, transaction.fromPlayerId))
                            append(" → ")
                            append(toLabel(gameState, transaction.toPlayerId))
                            transaction.spaceId?.let { id ->
                                gameState.board.space(id)?.let {
                                    append(" · ")
                                    append(gameState.board.spaceName(it))
                                }
                            }
                            append(" · ")
                            append(formatter.format(Date(transaction.createdAt)))
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider(Modifier.padding(top = 4.dp))
                }
            }

            item {
                Text(
                    stringResource(R.string.events),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }
            items(gameState.events, key = { "event-${it.id}" }) { event ->
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text(
                        eventLabel(event.type),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        buildString {
                            event.playerId?.let { id ->
                                gameState.player(id)?.let {
                                    append(it.name)
                                    append(" · ")
                                }
                            }
                            event.spaceId?.let { id ->
                                gameState.board.space(id)?.let {
                                    append(gameState.board.spaceName(it))
                                    append(" · ")
                                }
                            }
                            append(formatter.format(Date(event.createdAt)))
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider(Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

@Composable
private fun eventLabel(type: GameEventType): String = stringResource(
    when (type) {
        GameEventType.GAME_CREATED -> R.string.event_game_created
        GameEventType.MOVE -> R.string.event_move
        GameEventType.TURN_CHANGED -> R.string.event_turn_changed
        GameEventType.JAIL_ENTERED -> R.string.event_jail_entered
        GameEventType.JAIL_RELEASED -> R.string.event_jail_released
        GameEventType.CARD_USED -> R.string.event_card_used
        GameEventType.CARD_CHANGED -> R.string.event_card_changed
        GameEventType.PROPERTY_CHANGED -> R.string.event_property_changed
        GameEventType.BANKRUPTCY_CHANGED -> R.string.event_bankruptcy
        GameEventType.GAME_STATUS_CHANGED -> R.string.event_status
        GameEventType.POT_CHANGED -> R.string.event_pot
        GameEventType.CASH_CORRECTED -> R.string.event_cash_corrected
        GameEventType.MONEY_MOVED -> R.string.event_money_moved
        GameEventType.UNDONE -> R.string.event_undone
    }
)

private fun fromLabel(state: GameState, id: Long?): String =
    id?.let { state.player(it)?.name } ?: "Bank"

private fun toLabel(state: GameState, id: Long?): String =
    id?.let { state.player(it)?.name } ?: "Bank"
