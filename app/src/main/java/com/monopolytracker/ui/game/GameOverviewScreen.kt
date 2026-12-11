package com.monopolytracker.ui.game

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import com.monopolytracker.domain.model.DigitStyle
import com.monopolytracker.domain.model.GameState
import com.monopolytracker.domain.model.SpaceType
import com.monopolytracker.domain.model.GameStatus
import com.monopolytracker.domain.model.TransactionType
import com.monopolytracker.domain.rules.AssetCalculator
import com.monopolytracker.domain.rules.StateValidator
import com.monopolytracker.ui.components.BoardOverview
import com.monopolytracker.ui.components.ConfirmDialog
import com.monopolytracker.ui.components.PlayerCard
import com.monopolytracker.ui.components.PlayerName
import com.monopolytracker.ui.components.SectionCard
import com.monopolytracker.ui.components.text
import com.monopolytracker.ui.components.rememberMoneyFormatter
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameOverviewScreen(
    container: AppContainer,
    gameId: Long,
    onBack: () -> Unit,
    onOpenProperties: () -> Unit,
    onOpenProperty: (String) -> Unit,
    onOpenTransfer: () -> Unit,
    onOpenHistory: () -> Unit,
    onDeleted: () -> Unit
) {
    val viewModel: GameViewModel = viewModel(
        key = "game-$gameId",
        factory = viewModelFactory { initializer { GameViewModel(container, gameId) } }
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val lastMove by viewModel.lastMove.collectAsStateWithLifecycle()
    val rentDebtPrompt by viewModel.rentDebtPrompt.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var moveDialogOpen by remember { mutableStateOf(false) }
    var rentDialogOpen by remember { mutableStateOf(false) }
    var rentSpaceId by remember { mutableStateOf<String?>(null) }
    var potDialogOpen by remember { mutableStateOf(false) }
    var lendDialogOpen by remember { mutableStateOf(false) }
    var playerDialogId by remember { mutableStateOf<Long?>(null) }
    var spaceDialogId by remember { mutableStateOf<String?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val messageText = message?.text()
    LaunchedEffect(message) {
        if (message != null && messageText != null) {
            snackbarHostState.showSnackbar(messageText)
            viewModel.dismissMessage()
        }
    }

    val gameState = state
    if (gameState == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val money = rememberMoneyFormatter(gameState.board, gameState.game.digitStyle)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(gameState.game.name, maxLines = 1)
                        Text(
                            gameState.board.displayName.resolve(gameState.board.primaryLanguage) +
                                " · " + stringResource(R.string.turn_number, gameState.game.turnNumber),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                },
                actions = {
                    TextButton(
                        onClick = viewModel::undo,
                        enabled = gameState.canUndo
                    ) {
                        Text(stringResource(R.string.action_undo))
                    }
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.menu))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.properties)) },
                            onClick = {
                                menuOpen = false
                                onOpenProperties()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.history)) },
                            onClick = {
                                menuOpen = false
                                onOpenHistory()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.record_transfer)) },
                            onClick = {
                                menuOpen = false
                                onOpenTransfer()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (gameState.game.digitStyle == DigitStyle.WESTERN)
                                        stringResource(R.string.use_bangla_digits)
                                    else stringResource(R.string.use_western_digits)
                                )
                            },
                            onClick = {
                                menuOpen = false
                                viewModel.setDigitStyle(
                                    if (gameState.game.digitStyle == DigitStyle.WESTERN) DigitStyle.BANGLA
                                    else DigitStyle.WESTERN
                                )
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (gameState.game.status == GameStatus.ACTIVE)
                                        stringResource(R.string.pause_game)
                                    else stringResource(R.string.resume_game)
                                )
                            },
                            onClick = {
                                menuOpen = false
                                viewModel.setStatus(
                                    if (gameState.game.status == GameStatus.ACTIVE) GameStatus.PAUSED
                                    else GameStatus.ACTIVE
                                )
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (gameState.game.houseSaleFullPrice)
                                        stringResource(R.string.house_sale_full_price) + ": on"
                                    else stringResource(R.string.house_sale_full_price) + ": off"
                                )
                            },
                            onClick = {
                                menuOpen = false
                                viewModel.setHouseSaleFullPrice(!gameState.game.houseSaleFullPrice)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.complete_game)) },
                            onClick = {
                                menuOpen = false
                                viewModel.setStatus(GameStatus.COMPLETED)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_delete)) },
                            onClick = {
                                menuOpen = false
                                confirmDelete = true
                            }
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
                SectionCard(title = stringResource(R.string.current_turn)) {
                    val current = gameState.currentPlayer
                    if (current == null) {
                        Text(stringResource(R.string.message_no_active_player))
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                PlayerName(
                                    player = current,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    money.format(current.cash),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    gameState.board.spaceAt(current.position)
                                        ?.let { gameState.board.spaceName(it) } ?: "",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = viewModel::endTurn,
                                enabled = gameState.game.status != GameStatus.COMPLETED
                            ) {
                                Text(stringResource(R.string.end_turn))
                            }
                        }
                        if (gameState.game.status == GameStatus.PAUSED) {
                            Text(
                                stringResource(R.string.game_paused),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            item {
                LazyRow {
                    items(gameState.players, key = { it.id }) { player ->
                        PlayerCard(
                            player = player,
                            board = gameState.board,
                            digitStyle = gameState.game.digitStyle,
                            isCurrent = player.id == gameState.game.currentPlayerId,
                            isSelected = false,
                            trailing = when {
                                player.bankrupt -> stringResource(R.string.status_bankrupt)
                                player.inJail -> stringResource(R.string.in_jail) +
                                    if (player.jailCards > 0) " · ${player.jailCards}" else ""

                                else -> ""
                            },
                            onClick = { playerDialogId = player.id }
                        )
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { moveDialogOpen = true },
                            enabled = gameState.game.status != GameStatus.COMPLETED,
                            modifier = Modifier.weight(1f)
                        ) { Text(stringResource(R.string.move_player)) }
                        OutlinedButton(
                            onClick = {
                                rentSpaceId = null
                                rentDialogOpen = true
                            },
                            enabled = gameState.game.status != GameStatus.COMPLETED,
                            modifier = Modifier.weight(1f)
                        ) { Text(stringResource(R.string.collect_rent)) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onOpenTransfer,
                            enabled = gameState.game.status != GameStatus.COMPLETED,
                            modifier = Modifier.weight(1f)
                        ) { Text(stringResource(R.string.record_transfer)) }
                        OutlinedButton(
                            onClick = onOpenProperties,
                            enabled = gameState.game.status != GameStatus.COMPLETED,
                            modifier = Modifier.weight(1f)
                        ) { Text(stringResource(R.string.properties)) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { lendDialogOpen = true },
                            enabled = gameState.game.status != GameStatus.COMPLETED,
                            modifier = Modifier.weight(1f)
                        ) { Text(stringResource(R.string.lend_money)) }
                        OutlinedButton(
                            onClick = onOpenHistory,
                            enabled = true,
                            modifier = Modifier.weight(1f)
                        ) { Text(stringResource(R.string.history)) }
                    }
                }
            }

            if (gameState.debts.isNotEmpty()) {
                item {
                    SectionCard(title = stringResource(R.string.debts_title)) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            gameState.debts.forEach { debt ->
                                val debtor = gameState.player(debt.debtorId)
                                val creditor = gameState.player(debt.creditorId)
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            stringResource(
                                                R.string.debt_owes,
                                                debtor?.name ?: "",
                                                creditor?.name ?: ""
                                            ),
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Text(
                                            money.format(debt.amount),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    TextButton(
                                        onClick = { viewModel.collectDebt(debt.id) },
                                        enabled = gameState.game.status != GameStatus.COMPLETED
                                    ) { Text(stringResource(R.string.collect_debt)) }
                                }
                            }
                        }
                    }
                }
            }

            if (gameState.game.freeParkingEnabled) {
                item {
                    SectionCard(title = stringResource(R.string.free_parking_pot)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                money.format(gameState.game.freeParkingPot),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { potDialogOpen = true }) {
                                Text(stringResource(R.string.add_to_pot))
                            }
                            TextButton(
                                onClick = {
                                    gameState.currentPlayer?.let { viewModel.payoutPot(it.id) }
                                },
                                enabled = gameState.game.freeParkingPot > 0 && gameState.currentPlayer != null
                            ) {
                                Text(stringResource(R.string.collect_pot_for_current))
                            }
                        }
                    }
                }
            }

            if (gameState.game.status == GameStatus.COMPLETED) {
                item {
                    SectionCard(title = "Final standings") {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            gameState.players
                                .sortedByDescending { AssetCalculator.assetValue(gameState, it) }
                                .forEachIndexed { index, player ->
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Text("${index + 1}.", modifier = Modifier.width(24.dp))
                                        PlayerName(player = player, modifier = Modifier.weight(1f))
                                        Text(money.format(AssetCalculator.assetValue(gameState, player)))
                                    }
                                }
                        }
                    }
                }
            }

            item {
                SectionCard(
                    title = gameState.board.displayName.resolve(gameState.board.primaryLanguage)
                ) {
                    BoardOverview(
                        board = gameState.board,
                        state = gameState,
                        onSpaceClick = { boardSpace -> spaceDialogId = boardSpace.id }
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.board_legend),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            val issues = StateValidator.gameIssues(gameState)
            if (issues.isNotEmpty()) {
                item {
                    SectionCard(title = stringResource(R.string.state_warnings)) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            issues.take(4).forEach { issue ->
                                Text(
                                    "• " + issue.text(gameState.board, gameState.players.map { it.name }),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (issues.size > 4) {
                                Text(
                                    stringResource(R.string.more_warnings, issues.size - 4),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (gameState.transactions.isNotEmpty()) {
                item {
                    SectionCard(title = stringResource(R.string.recent_activity)) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            gameState.transactions.take(5).forEach { transaction ->
                                Row(Modifier.fillMaxWidth()) {
                                    Text(
                                        stringResource(
                                            transaction.type.labelRes()
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        money.format(transaction.amount),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                            TextButton(onClick = onOpenHistory) {
                                Text(stringResource(R.string.view_all))
                            }
                        }
                    }
                }
            }
        }
    }

    if (moveDialogOpen) {
        MoveDialog(
            state = gameState,
            initialPlayerId = gameState.game.currentPlayerId,
            onDismiss = { moveDialogOpen = false },
            onConfirm = { playerId, spaceIndex, dice ->
                moveDialogOpen = false
                viewModel.move(playerId, spaceIndex, dice)
            }
        )
    }

    if (rentDialogOpen) {
        RentDialog(
            state = gameState,
            initialSpaceId = rentSpaceId,
            onDismiss = { rentDialogOpen = false },
            onRecord = { spaceId, payerId, dice ->
                rentDialogOpen = false
                viewModel.collectRent(spaceId, payerId, dice)
            },
            onAddDebt = { spaceId, payerId, ownerId, amount ->
                rentDialogOpen = false
                viewModel.addToDebt(ownerId, payerId, amount)
            }
        )
    }

    if (lendDialogOpen) {
        LendMoneyDialog(
            state = gameState,
            onDismiss = { lendDialogOpen = false },
            onConfirm = { lenderId, borrowerId, amount ->
                lendDialogOpen = false
                viewModel.lendMoney(lenderId, borrowerId, amount)
            }
        )
    }

    rentDebtPrompt?.let { prompt ->
        val debtor = gameState.player(prompt.payerId)
        val creditor = gameState.player(prompt.ownerId)
        AlertDialog(
            onDismissRequest = viewModel::dismissRentDebtPrompt,
            title = { Text(stringResource(R.string.move_to_debt)) },
            text = {
                Text(
                    stringResource(
                        R.string.debt_prompt_body,
                        debtor?.name ?: "",
                        creditor?.name ?: "",
                        money.format(prompt.amount)
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = viewModel::confirmRentDebt) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissRentDebtPrompt) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (potDialogOpen) {
        PotContributeDialog(
            state = gameState,
            onDismiss = { potDialogOpen = false },
            onConfirm = { playerId, amount ->
                potDialogOpen = false
                viewModel.contributeToPot(playerId, amount)
            }
        )
    }

    playerDialogId?.let { id ->
        val player = gameState.player(id)
        if (player != null) {
            PlayerDetailDialog(
                state = gameState,
                player = player,
                onDismiss = { playerDialogId = null },
                onSetJail = { inJail -> viewModel.setJail(player.id, inJail) },
                onRelease = { method -> viewModel.releaseFromJail(player.id, method) },
                onChangeCards = { delta -> viewModel.changeJailCards(player.id, delta) },
                onSetBankrupt = { bankrupt -> viewModel.setBankrupt(player.id, bankrupt) },
                onSetCurrentPlayer = { viewModel.setCurrentPlayer(player.id) },
                onSetCash = { cash -> viewModel.setCash(player.id, cash) }
            )
        } else {
            playerDialogId = null
        }
    }

    lastMove?.let { move ->
        val space = gameState.board.space(move.spaceId)
        if (space != null) {
            LastMovePrompt(
                state = gameState,
                lastMove = move,
                onDismiss = viewModel::clearLastMove,
                onCollectRent = {
                    viewModel.clearLastMove()
                    viewModel.collectRent(move.spaceId, move.playerId, move.diceTotal)
                },
                onRecordTax = {
                    viewModel.clearLastMove()
                    if (space.taxAmount > 0) {
                        viewModel.transfer(
                            type = TransactionType.TAX,
                            fromPlayerId = move.playerId,
                            toPlayerId = null,
                            amount = space.taxAmount
                        )
                    }
                },
                onEditProperty = {
                    viewModel.clearLastMove()
                    onOpenProperty(move.spaceId)
                },
                onBuy = {
                    viewModel.clearLastMove()
                    viewModel.quickBuy(move.spaceId, move.playerId)
                }
            )
        } else {
            viewModel.clearLastMove()
        }
    }

    spaceDialogId?.let { id ->
        val space = gameState.board.space(id)
        if (space != null) {
            val property = gameState.property(id)
            val owner = gameState.player(property.ownerId)
            AlertDialog(
                onDismissRequest = { spaceDialogId = null },
                title = { Text(gameState.board.spaceName(space)) },
                text = {
                    Column {
                        Text(
                            stringResource(R.string.owner_value, owner?.name ?: stringResource(R.string.unowned)),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (property.mortgaged) {
                            Text(stringResource(R.string.mortgaged), style = MaterialTheme.typography.bodySmall)
                        }
                        if (property.hotel) {
                            Text(stringResource(R.string.hotel), style = MaterialTheme.typography.bodySmall)
                        } else if (property.houses > 0) {
                            Text(
                                stringResource(R.string.houses_value, property.houses),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        val data = space.property
                        if (data != null) {
                            Spacer(Modifier.height(6.dp))
                            HorizontalDivider()
                            Spacer(Modifier.height(6.dp))
                            Text(
                                stringResource(
                                    R.string.property_reference,
                                    gameState.board.currency.symbol + data.price,
                                    gameState.board.currency.symbol + data.mortgageValue
                                ),
                                style = MaterialTheme.typography.labelSmall
                            )
                            if (space.type == SpaceType.PROPERTY) {
                                Text(
                                    stringResource(
                                        R.string.rent_base
                                    ) + ": " + money.format(data.baseRent),
                                    style = MaterialTheme.typography.labelSmall
                                )
                                data.rentWithHouses.forEachIndexed { index, rent ->
                                    Text(
                                        stringResource(R.string.rent_houses, index + 1) + ": " + money.format(rent),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                Text(
                                    stringResource(R.string.rent_hotel) + ": " + money.format(data.rentWithHotel),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            if (space.type == SpaceType.RAILWAY) {
                                gameState.board.rules.railwayRents.forEachIndexed { index, rent ->
                                    Text(
                                        stringResource(R.string.rent_railways, index + 1) + ": " + money.format(rent),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                            if (space.type == SpaceType.UTILITY) {
                                gameState.board.rules.utilityMultipliers.forEachIndexed { index, multiplier ->
                                    Text(
                                        stringResource(R.string.rent_utilities, index + 1) + ": " +
                                            stringResource(R.string.rent_utility_value, multiplier),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    if (space.type.isPurchasable) {
                        Row {
                            if (property.ownerId == null && gameState.currentPlayer != null) {
                                TextButton(onClick = {
                                    spaceDialogId = null
                                    viewModel.quickBuy(space.id, gameState.currentPlayer!!.id)
                                }) { Text(stringResource(R.string.action_buy)) }
                            }
                            TextButton(onClick = {
                                spaceDialogId = null
                                onOpenProperty(space.id)
                            }) { Text(stringResource(R.string.action_edit)) }
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { spaceDialogId = null }) {
                        Text(stringResource(R.string.action_close))
                    }
                }
            )
        } else {
            spaceDialogId = null
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(R.string.delete_game_title),
            text = stringResource(R.string.delete_game_body, gameState.game.name),
            confirmLabel = stringResource(R.string.action_delete),
            dismissLabel = stringResource(R.string.action_cancel),
            onConfirm = {
                confirmDelete = false
                scope.launch {
                    container.gameRepository.deleteGame(gameId)
                    onDeleted()
                }
            },
            onDismiss = { confirmDelete = false }
        )
    }
}
