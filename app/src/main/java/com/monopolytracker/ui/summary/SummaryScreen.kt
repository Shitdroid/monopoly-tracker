package com.monopolytracker.ui.summary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import android.content.Intent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
import com.monopolytracker.domain.rules.AssetCalculator
import com.monopolytracker.ui.components.InfoRow
import com.monopolytracker.ui.components.PlayerName
import com.monopolytracker.ui.components.SectionCard
import com.monopolytracker.ui.components.rememberMoneyFormatter
import com.monopolytracker.ui.game.GameViewModel

private data class PlayerTotals(
    val cash: Long,
    val propertyValue: Long,
    val received: Long,
    val paid: Long,
    val rentReceived: Long,
    val rentPaid: Long
) {
    val netWorth: Long get() = cash + propertyValue
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SummaryScreen(
    container: AppContainer,
    gameId: Long,
    onBack: () -> Unit
) {
    val viewModel: GameViewModel = viewModel(
        key = "game-$gameId",
        factory = viewModelFactory { initializer { GameViewModel(container, gameId) } }
    )
    val state by viewModel.state.collectAsStateWithLifecycle()

    val gameState = state
    if (gameState == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val money = rememberMoneyFormatter(gameState.board, gameState.game.digitStyle)
    val totals = remember(gameState) { totalsOf(gameState) }
    val standings = remember(gameState, totals) {
        gameState.players.sortedByDescending { totals[it.id]?.netWorth ?: 0L }
    }
    val buildings = gameState.properties.values.count { it.hasBuildings }
    val mortgaged = gameState.properties.values.count { it.mortgaged }
    val owned = gameState.properties.values.count { it.ownerId != null }
    val context = LocalContext.current
    val shareTitle = stringResource(R.string.share_chooser_title)
    val shareLines = buildList {
        add(gameState.game.name + " · " + stringResource(R.string.turn_number, gameState.game.turnNumber))
        add(stringResource(R.string.summary_owned) + ": $owned / ${gameState.board.purchasableSpaces().size}")
        add(stringResource(R.string.summary_buildings) + ": $buildings")
        add("")
        add(stringResource(R.string.final_standings) + ":")
        standings.forEachIndexed { index, player ->
            add(
                "${index + 1}. ${player.name}: " +
                    money.format(totals[player.id]?.netWorth ?: 0L)
            )
        }
    }
    val shareText = shareLines.joinToString("\n")

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.statistics)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                },
                actions = {
                    IconButton(onClick = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, gameState.game.name)
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        context.startActivity(Intent.createChooser(intent, shareTitle))
                    }) {
                        Icon(
                            Icons.Default.Share,
                            contentDescription = stringResource(R.string.share_summary)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionCard(title = gameState.game.name) {
                    Column {
                        InfoRow(
                            stringResource(R.string.summary_turns),
                            gameState.game.turnNumber.toString()
                        )
                        InfoRow(
                            stringResource(R.string.summary_active_players),
                            gameState.activePlayers.size.toString()
                        )
                        InfoRow(
                            stringResource(R.string.summary_owned),
                            "$owned / ${gameState.board.purchasableSpaces().size}"
                        )
                        InfoRow(
                            stringResource(R.string.summary_buildings),
                            buildings.toString()
                        )
                        InfoRow(
                            stringResource(R.string.mortgaged),
                            mortgaged.toString()
                        )
                        InfoRow(
                            stringResource(R.string.summary_transactions),
                            gameState.transactions.size.toString()
                        )
                    }
                }
            }

            item {
                SectionCard(title = stringResource(R.string.final_standings)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        standings.forEachIndexed { index, player ->
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${index + 1}.", modifier = Modifier.width(28.dp))
                                PlayerName(
                                    player = player,
                                    modifier = Modifier.weight(1f),
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    money.format(totals[player.id]?.netWorth ?: 0L),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        Text(
                            stringResource(R.string.summary_net_worth_note),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            items(gameState.players, key = { it.id }) { player ->
                val totalsOfPlayer = totals[player.id] ?: PlayerTotals(0, 0, 0, 0, 0, 0)
                SectionCard(title = null) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PlayerName(
                                player = player,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            if (player.bankrupt) {
                                Text(
                                    stringResource(R.string.status_bankrupt),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        InfoRow(stringResource(R.string.cash), money.format(totalsOfPlayer.cash))
                        InfoRow(
                            stringResource(R.string.summary_property_value),
                            money.format(totalsOfPlayer.propertyValue)
                        )
                        InfoRow(
                            stringResource(R.string.summary_net_worth),
                            money.format(totalsOfPlayer.netWorth)
                        )
                        InfoRow(
                            stringResource(R.string.summary_rent_received),
                            money.format(totalsOfPlayer.rentReceived)
                        )
                        InfoRow(
                            stringResource(R.string.summary_rent_paid),
                            money.format(totalsOfPlayer.rentPaid)
                        )
                        InfoRow(
                            stringResource(R.string.summary_money_in),
                            money.format(totalsOfPlayer.received)
                        )
                        InfoRow(
                            stringResource(R.string.summary_money_out),
                            money.format(totalsOfPlayer.paid)
                        )
                    }
                }
            }
        }
    }
}

private fun totalsOf(state: GameState): Map<Long, PlayerTotals> =
    state.players.associate { player ->
        val paid = state.transactions
            .filter { it.fromPlayerId == player.id }
            .sumOf { it.amount }
        val received = state.transactions
            .filter { it.toPlayerId == player.id }
            .sumOf { it.amount }
        val rentPaid = state.transactions
            .filter { it.fromPlayerId == player.id && it.type == TransactionType.RENT }
            .sumOf { it.amount }
        val rentReceived = state.transactions
            .filter { it.toPlayerId == player.id && it.type == TransactionType.RENT }
            .sumOf { it.amount }
        player.id to PlayerTotals(
            cash = player.cash,
            propertyValue = (AssetCalculator.assetValue(state, player) - player.cash).coerceAtLeast(0L),
            received = received,
            paid = paid,
            rentReceived = rentReceived,
            rentPaid = rentPaid
        )
    }
