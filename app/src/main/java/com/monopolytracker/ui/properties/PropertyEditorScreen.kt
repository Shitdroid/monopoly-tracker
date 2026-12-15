package com.monopolytracker.ui.properties

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.monopolytracker.AppContainer
import com.monopolytracker.R
import com.monopolytracker.data.repository.PropertyChange
import com.monopolytracker.domain.model.BoardSpace
import com.monopolytracker.domain.model.GameState
import com.monopolytracker.domain.model.PropertyState
import com.monopolytracker.domain.model.SpaceType
import com.monopolytracker.domain.rules.IssueSeverity
import com.monopolytracker.domain.rules.RentCalculator
import com.monopolytracker.domain.rules.StateValidator
import com.monopolytracker.ui.components.EmptyState
import com.monopolytracker.ui.components.GroupSwatch
import com.monopolytracker.ui.components.InfoRow
import com.monopolytracker.ui.components.NegativeCashDialog
import com.monopolytracker.ui.components.SectionCard
import com.monopolytracker.ui.components.text
import com.monopolytracker.ui.components.rememberHaptic
import com.monopolytracker.ui.components.rememberMoneyFormatter
import com.monopolytracker.ui.game.GameViewModel
import com.monopolytracker.ui.game.RentSummary
import com.monopolytracker.ui.components.UiMessage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PropertyEditorScreen(
    container: AppContainer,
    gameId: Long,
    spaceId: String,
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
    val space = gameState.board.space(spaceId)
    if (space == null) {
        EmptyState(stringResource(R.string.space_not_found))
        return
    }
    val property = gameState.property(spaceId)
    val money = rememberMoneyFormatter(gameState.board, gameState.game.digitStyle)

    var ownerId by remember(spaceId) { mutableStateOf(property.ownerId) }
    var mortgaged by remember(spaceId) { mutableStateOf(property.mortgaged) }
    var houses by remember(spaceId) { mutableStateOf(property.houses) }
    var hotel by remember(spaceId) { mutableStateOf(property.hotel) }
    var recordMoney by remember(spaceId) { mutableStateOf(true) }
    var allowOverride by remember(spaceId) { mutableStateOf(false) }

    val hypothetical = PropertyState(gameState.game.id, spaceId, ownerId, mortgaged, houses, hotel)
    val issues = StateValidator.validateProperty(
        gameState.board,
        hypothetical,
        gameState.properties.values.filter { it.spaceId != spaceId } + hypothetical
    )
    val errors = issues.filter { it.severity == IssueSeverity.ERROR }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(gameState.board.spaceName(space)) },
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
                SectionCard(title = stringResource(R.string.ownership)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = ownerId == null,
                            onClick = { ownerId = null },
                            label = { Text(stringResource(R.string.unowned)) }
                        )
                        gameState.players.forEach { player ->
                            FilterChip(
                                selected = ownerId == player.id,
                                onClick = { ownerId = player.id },
                                label = { Text(player.name) }
                            )
                        }
                    }
                }
            }

            item {
                SectionCard(title = stringResource(R.string.property_state)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(stringResource(R.string.mortgaged), modifier = Modifier.weight(1f))
                            Switch(
                                checked = mortgaged,
                                onCheckedChange = { mortgaged = it },
                                enabled = ownerId != null
                            )
                        }
                        if (space.type.isBuildingEligible) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(R.string.houses), modifier = Modifier.weight(1f))
                                OutlinedButton(
                                    onClick = { if (houses > 0) houses-- },
                                    enabled = houses > 0 && ownerId != null
                                ) { Text("−") }
                                Text(
                                    "  $houses  ",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                OutlinedButton(
                                    onClick = {
                                        if (houses < 4) {
                                            houses++
                                            hotel = false
                                        }
                                    },
                                    enabled = houses < 4 && ownerId != null
                                ) { Text("+") }
                            }
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(stringResource(R.string.hotel), modifier = Modifier.weight(1f))
                                Switch(
                                    checked = hotel,
                                    onCheckedChange = {
                                        hotel = it
                                        if (it) houses = 0
                                    },
                                    enabled = ownerId != null
                                )
                            }
                            Text(
                                stringResource(R.string.hotel_replaces_houses),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                stringResource(R.string.record_money_for_change),
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Switch(checked = recordMoney, onCheckedChange = { recordMoney = it })
                        }
                    }
                }
            }

            if (errors.isNotEmpty()) {
                item {
                    SectionCard(title = stringResource(R.string.validation_errors)) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            errors.forEach { issue ->
                                Text(
                                    "• " + issue.text(gameState.board, gameState.players.map { it.name }),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    stringResource(R.string.override_warning),
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Switch(checked = allowOverride, onCheckedChange = { allowOverride = it })
                            }
                        }
                    }
                }
            }

            if (issues.any { it.severity == IssueSeverity.WARNING }) {
                item {
                    SectionCard(title = stringResource(R.string.warnings)) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            issues.filter { it.severity == IssueSeverity.WARNING }.forEach { issue ->
                                Text(
                                    "• " + issue.text(gameState.board, gameState.players.map { it.name }),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            item {
                SectionCard(title = stringResource(R.string.reference_data)) {
                    val group = gameState.board.group(space.groupId)
                    if (group != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            GroupSwatch(group.colorHex)
                            Spacer(Modifier.padding(4.dp))
                            Text(gameState.board.groupName(group))
                        }
                    }
                    val data = space.property
                    if (data != null) {
                        InfoRow(stringResource(R.string.price), money.format(data.price))
                        InfoRow(stringResource(R.string.mortgage_value), money.format(data.mortgageValue))
                        if (space.type.isBuildingEligible) {
                            InfoRow(stringResource(R.string.building_cost), money.format(data.buildingCost))
                        }
                        HorizontalDivider(Modifier.padding(vertical = 4.dp))
                        if (space.type == SpaceType.PROPERTY) {
                            InfoRow(stringResource(R.string.rent_base), money.format(data.baseRent))
                            data.rentWithHouses.forEachIndexed { index, rent ->
                                InfoRow(
                                    stringResource(R.string.rent_houses, index + 1),
                                    money.format(rent)
                                )
                            }
                            InfoRow(stringResource(R.string.rent_hotel), money.format(data.rentWithHotel))
                        }
                        if (space.type == SpaceType.RAILWAY) {
                            gameState.board.rules.railwayRents.forEachIndexed { index, rent ->
                                InfoRow(
                                    stringResource(R.string.rent_railways, index + 1),
                                    money.format(rent)
                                )
                            }
                        }
                        if (space.type == SpaceType.UTILITY) {
                            gameState.board.rules.utilityMultipliers.forEachIndexed { index, multiplier ->
                                InfoRow(
                                    stringResource(R.string.rent_utilities, index + 1),
                                    stringResource(R.string.rent_utility_value, multiplier)
                                )
                            }
                        }
                    }
                }
            }

            item {
                Button(
                    onClick = {
                        haptic()
                        viewModel.applyProperty(
                            PropertyChange(
                                spaceId = spaceId,
                                ownerId = ownerId,
                                mortgaged = mortgaged,
                                houses = houses,
                                hotel = hotel,
                                recordMoney = recordMoney,
                                allowOverride = allowOverride
                            )
                        ) { onBack() }
                    },
                    enabled = errors.isEmpty() || allowOverride,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.action_save))
                }
            }

            val owner = gameState.player(ownerId)
            if (owner != null && space.type.isPurchasable) {
                item {
                    RentCollectionCard(
                        state = gameState,
                        space = space,
                        moneyFormat = money::format,
                        onRecord = { payerId, dice ->
                            viewModel.collectRent(spaceId, payerId, dice)
                        }
                    )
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
private fun RentCollectionCard(
    state: GameState,
    space: BoardSpace,
    moneyFormat: (Long) -> String,
    onRecord: (payerId: Long, diceTotal: Int?) -> Unit
) {
    val owner = state.ownerOf(space.id)
    var payerId by remember(space.id) {
        mutableStateOf(state.activePlayers.firstOrNull { it.id != owner?.id }?.id)
    }
    var diceText by remember(space.id) { mutableStateOf("") }
    val calculation = RentCalculator.calculateForState(state, space.id, diceText.toIntOrNull())

    SectionCard(title = stringResource(R.string.collect_rent)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.payer), style = MaterialTheme.typography.labelMedium)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                state.activePlayers.filter { it.id != owner?.id }.forEach { player ->
                    FilterChip(
                        selected = payerId == player.id,
                        onClick = { payerId = player.id },
                        label = { Text(player.name) }
                    )
                }
            }
            if (space.type == SpaceType.UTILITY) {
                OutlinedTextField(
                    value = diceText,
                    onValueChange = { diceText = it.filter { ch -> ch.isDigit() }.take(2) },
                    label = { Text(stringResource(R.string.dice_total)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            RentSummary(state = state, calculation = calculation, money = moneyFormat)
            Button(
                onClick = { payerId?.let { onRecord(it, diceText.toIntOrNull()) } },
                enabled = payerId != null && calculation.amount > 0,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.action_confirm_payment))
            }
            Spacer(Modifier.height(2.dp))
        }
    }
}
