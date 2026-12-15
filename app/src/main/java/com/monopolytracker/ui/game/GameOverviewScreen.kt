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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
import com.monopolytracker.ui.components.NegativeCashDialog
import com.monopolytracker.ui.components.PlayerCard
import com.monopolytracker.ui.components.PlayerName
import com.monopolytracker.ui.components.SectionCard
import com.monopolytracker.ui.components.color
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
    onOpenSummary: () -> Unit,
    onDeleted: () -> Unit
) {
    val viewModel: GameViewModel = viewModel(
        key = "game-$gameId",
        factory = viewModelFactory { initializer { GameViewModel(container, gameId) } }
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val lastMove by viewModel.lastMove.collectAsStateWithLifecycle()
    val turnMessage by viewModel.turnMessage.collectAsStateWithLifecycle()
    val negativePrompt by viewModel.negativePrompt.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val view = LocalView.current
    var pendingExport by remember { mutableStateOf<String?>(null) }

    // Keep the screen awake while the game screen is open.
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val json = pendingExport
        pendingExport = null
        if (uri == null || json == null) return@rememberLauncherForActivityResult
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(json.toByteArray())
                    }
                }.isSuccess
            }
            snackbarHostState.showSnackbar(
                context.getString(if (saved) R.string.export_done else R.string.export_failed)
            )
        }
    }

    var moveDialogOpen by remember { mutableStateOf(false) }
    var rentDialogOpen by remember { mutableStateOf(false) }
    var rentSpaceId by remember { mutableStateOf<String?>(null) }
    var potDialogOpen by remember { mutableStateOf(false) }
    var lendDialogOpen by remember { mutableStateOf(false) }
    var tradeDialogOpen by remember { mutableStateOf(false) }
    var auctionDialogOpen by remember { mutableStateOf(false) }
    var auctionSpaceId by remember { mutableStateOf<String?>(null) }
    var bankruptcyPlayerId by remember { mutableStateOf<Long?>(null) }
    var playerDialogId by remember { mutableStateOf<Long?>(null) }
    var spaceDialogId by remember { mutableStateOf<String?>(null) }
    var buildGroupId by remember { mutableStateOf<String?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val messageText = message?.text()
    LaunchedEffect(message) {
        if (message != null && messageText != null) {
            snackbarHostState.showSnackbar(messageText)
            viewModel.dismissMessage()
        }
    }

    LaunchedEffect(turnMessage) {
        val name = turnMessage
        if (name != null) {
            snackbarHostState.showSnackbar(context.getString(R.string.next_turn_message, name))
            viewModel.dismissTurnMessage()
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
                            text = { Text(stringResource(R.string.statistics)) },
                            onClick = {
                                menuOpen = false
                                onOpenSummary()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.export_game)) },
                            onClick = {
                                menuOpen = false
                                viewModel.exportGame { json ->
                                    pendingExport = json
                                    val base = gameState.game.name
                                        .replace(Regex("[^A-Za-z0-9 _-]"), "")
                                        .trim()
                                        .ifBlank { "monopoly-game" }
                                    exportLauncher.launch("$base.json")
                                }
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
                                val active = gameState.activePlayers
                                if (active.size > 1) {
                                    val index = active.indexOfFirst { it.id == current.id }
                                    val next = active[(index + 1) % active.size]
                                    Text(
                                        stringResource(R.string.next_player, next.name),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = next.token.color()
                                    )
                                }
                            }
                            Button(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.endTurn()
                                },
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
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { tradeDialogOpen = true },
                            enabled = gameState.game.status != GameStatus.COMPLETED &&
                                gameState.activePlayers.size > 1,
                            modifier = Modifier.weight(1f)
                        ) { Text(stringResource(R.string.trade_button)) }
                        OutlinedButton(
                            onClick = {
                                auctionSpaceId = null
                                auctionDialogOpen = true
                            },
                            enabled = gameState.game.status != GameStatus.COMPLETED,
                            modifier = Modifier.weight(1f)
                        ) { Text(stringResource(R.string.auction_action)) }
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
                    SectionCard(title = stringResource(R.string.final_standings)) {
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
                        onSpaceClick = { boardSpace -> spaceDialogId = boardSpace.id },
                        onSpaceLongClick = { boardSpace ->
                            if (boardSpace.groupId != null && boardSpace.type.isBuildingEligible) {
                                spaceDialogId = null
                                buildGroupId = boardSpace.groupId
                            }
                        }
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.board_legend),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        stringResource(R.string.board_group_hint),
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
                onSettleBankruptcy = {
                    playerDialogId = null
                    bankruptcyPlayerId = player.id
                },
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
        SpaceDetailDialog(
            state = gameState,
            spaceId = id,
            onDismiss = { spaceDialogId = null },
            onBuy = { playerId ->
                spaceDialogId = null
                viewModel.quickBuy(id, playerId)
            },
            onAuction = {
                spaceDialogId = null
                auctionSpaceId = id
                auctionDialogOpen = true
            },
            onCollectRent = {
                spaceDialogId = null
                rentSpaceId = id
                rentDialogOpen = true
            },
            onGroupHouses = {
                val groupId = gameState.board.space(id)?.groupId
                spaceDialogId = null
                if (groupId != null) buildGroupId = groupId
            },
            onEdit = {
                spaceDialogId = null
                onOpenProperty(id)
            }
        )
    }

    buildGroupId?.let { groupId ->
        BuildGroupDialog(
            state = gameState,
            initialGroupId = groupId,
            onDismiss = { buildGroupId = null },
            onConfirm = { id, direction, count, recordMoney ->
                buildGroupId = null
                viewModel.buildGroup(id, direction, count, recordMoney)
            }
        )
    }

    negativePrompt?.let { prompt ->
        NegativeCashDialog(
            state = gameState,
            prompt = prompt,
            onConfirm = viewModel::confirmNegativePrompt,
            onDismiss = viewModel::dismissNegativePrompt
        )
    }

    if (tradeDialogOpen) {
        TradeDialog(
            state = gameState,
            onDismiss = { tradeDialogOpen = false },
            onConfirm = { offer ->
                tradeDialogOpen = false
                viewModel.trade(offer)
            }
        )
    }

    if (auctionDialogOpen) {
        AuctionDialog(
            state = gameState,
            initialSpaceId = auctionSpaceId,
            onDismiss = { auctionDialogOpen = false },
            onSettle = { spaceId, winnerId, amount ->
                auctionDialogOpen = false
                auctionSpaceId = null
                viewModel.settleAuction(spaceId, winnerId, amount)
            }
        )
    }

    bankruptcyPlayerId?.let { id ->
        val player = gameState.player(id)
        if (player != null) {
            BankruptcyDialog(
                state = gameState,
                player = player,
                onDismiss = { bankruptcyPlayerId = null },
                onConfirm = { creditorId ->
                    bankruptcyPlayerId = null
                    viewModel.settleBankruptcy(id, creditorId)
                }
            )
        } else {
            bankruptcyPlayerId = null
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
