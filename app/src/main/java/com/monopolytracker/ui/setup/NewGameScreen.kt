package com.monopolytracker.ui.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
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
import com.monopolytracker.domain.model.BoardConfig
import com.monopolytracker.domain.model.DigitStyle
import com.monopolytracker.ui.components.SectionCard
import com.monopolytracker.ui.components.TokenPicker
import com.monopolytracker.ui.components.text

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewGameScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onCreated: (Long) -> Unit
) {
    val viewModel: NewGameViewModel = viewModel(
        factory = viewModelFactory { initializer { NewGameViewModel(container) } }
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val messageText = message?.text()
    LaunchedEffect(message) {
        if (message != null && messageText != null) {
            snackbarHostState.showSnackbar(messageText)
            viewModel.dismissMessage()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.new_game)) },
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
                SectionCard(title = stringResource(R.string.board_edition)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.boards.forEach { edition ->
                            FilterChip(
                                selected = state.board?.boardId == edition.boardId,
                                onClick = { viewModel.selectBoard(edition.boardId) },
                                label = {
                                    Text(
                                        if (edition.language == com.monopolytracker.domain.model.BoardLanguage.BN)
                                            edition.displayName else edition.displayName
                                    )
                                },
                                enabled = edition.error == null
                            )
                        }
                        val board = state.board
                        if (board != null && !board.verified) {
                            Text(
                                stringResource(R.string.board_not_verified),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = state.gameName,
                    onValueChange = viewModel::setGameName,
                    label = { Text(stringResource(R.string.game_name_optional)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                Text(
                    stringResource(R.string.players),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }

            itemsIndexed(state.players) { index, player ->
                SectionCard(title = stringResource(R.string.player_number, index + 1)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = player.name,
                            onValueChange = { value ->
                                viewModel.updatePlayer(index) { it.copy(name = value) }
                            },
                            label = { Text(stringResource(R.string.player_name)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            stringResource(R.string.token_colour),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TokenPicker(
                            selected = player.token,
                            onSelect = { token ->
                                viewModel.updatePlayer(index) { it.copy(token = token) }
                            }
                        )
                        OutlinedTextField(
                            value = player.startingCash,
                            onValueChange = { value ->
                                viewModel.updatePlayer(index) { it.copy(startingCash = value) }
                            },
                            label = { Text(stringResource(R.string.starting_cash)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (state.players.size > 2) {
                            OutlinedButton(
                                onClick = { viewModel.removePlayer(index) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(stringResource(R.string.remove_player))
                            }
                        }
                    }
                }
            }

            item {
                OutlinedButton(onClick = viewModel::addPlayer, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.add_player))
                }
            }

            item {
                SectionCard(title = stringResource(R.string.starting_player)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.players.forEachIndexed { index, player ->
                            FilterChip(
                                selected = state.startingPlayerIndex == index,
                                onClick = { viewModel.setStartingPlayer(index) },
                                label = { Text(player.name.ifBlank { stringResource(R.string.player_number, index + 1) }) }
                            )
                        }
                    }
                }
            }

            item {
                SectionCard(title = stringResource(R.string.house_rules)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SwitchRow(
                            label = stringResource(R.string.free_parking_rule),
                            checked = state.freeParkingEnabled,
                            onCheckedChange = viewModel::setFreeParking
                        )
                        SwitchRow(
                            label = stringResource(R.string.enforce_inventory),
                            checked = state.enforceInventory,
                            onCheckedChange = viewModel::setEnforceInventory
                        )
                        SwitchRow(
                            label = stringResource(R.string.house_sale_full_price),
                            checked = state.houseSaleFullPrice,
                            onCheckedChange = viewModel::setHouseSaleFullPrice
                        )
                        Text(
                            stringResource(R.string.number_display),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = state.digitStyle == DigitStyle.WESTERN,
                                onClick = { viewModel.setDigitStyle(DigitStyle.WESTERN) },
                                label = { Text(stringResource(R.string.digits_western)) }
                            )
                            FilterChip(
                                selected = state.digitStyle == DigitStyle.BANGLA,
                                onClick = { viewModel.setDigitStyle(DigitStyle.BANGLA) },
                                label = { Text(stringResource(R.string.digits_bangla)) }
                            )
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = { viewModel.create(onCreated) },
                    enabled = state.canCreate,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.start_game))
                }
            }
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
