package com.monopolytracker.ui.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.material3.TextButton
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
import com.monopolytracker.domain.model.BoardConfig
import com.monopolytracker.domain.model.BoardLanguage
import com.monopolytracker.domain.model.BoardSpace
import com.monopolytracker.domain.model.DigitStyle
import com.monopolytracker.domain.rules.IssueSeverity
import com.monopolytracker.ui.components.GroupSwatch
import com.monopolytracker.ui.components.PlayerDot
import com.monopolytracker.ui.components.SectionCard
import com.monopolytracker.ui.components.SpacePickerDialog
import com.monopolytracker.ui.components.TokenPicker
import com.monopolytracker.ui.components.text

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExistingGameScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onCreated: (Long) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember {
        context.getSharedPreferences(ExistingGameViewModel.PREFS_NAME, android.content.Context.MODE_PRIVATE)
    }
    val viewModel: ExistingGameViewModel = viewModel(
        factory = viewModelFactory { initializer { ExistingGameViewModel(container, prefs) } }
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var positionPickerFor by remember { mutableStateOf<Int?>(null) }
    var editingSpaceId by remember { mutableStateOf<String?>(null) }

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
                title = { Text(stringResource(R.string.record_existing_game)) },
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
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (state.step > 0) {
                    OutlinedButton(
                        onClick = viewModel::previousStep,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.action_back))
                    }
                }
                if (state.step < 2) {
                    Button(
                        onClick = viewModel::nextStep,
                        enabled = state.step != 0 || state.playersValid,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.action_continue))
                    }
                } else {
                    Button(
                        onClick = { viewModel.confirm(onCreated) },
                        enabled = state.canConfirm,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.confirm_and_start))
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(Modifier.padding(innerPadding).fillMaxSize()) {
            StepHeader(state.step)
            when (state.step) {
                0 -> WizardPlayersStep(
                    state = state,
                    onBoardSelected = viewModel::selectBoard,
                    onGameName = viewModel::setGameName,
                    onPlayerName = { index, value -> viewModel.updatePlayer(index) { it.copy(name = value) } },
                    onCash = { index, value -> viewModel.updatePlayer(index) { it.copy(cash = value) } },
                    onToken = { index, token -> viewModel.updatePlayer(index) { it.copy(token = token) } },
                    onPositionClick = { positionPickerFor = it },
                    onJail = { index, value -> viewModel.updatePlayer(index) { player -> player.copy(inJail = value) } },
                    onJailTurns = { index, value -> viewModel.updatePlayer(index) { it.copy(jailTurns = value) } },
                    onJailCards = { index, value -> viewModel.updatePlayer(index) { it.copy(jailCards = value) } },
                    onBankrupt = { index, value -> viewModel.updatePlayer(index) { it.copy(bankrupt = value) } },
                    onCurrentPlayer = viewModel::setCurrentPlayer,
                    onAddPlayer = viewModel::addPlayer,
                    onRemovePlayer = viewModel::removePlayer,
                    onDigitStyle = viewModel::setDigitStyle,
                    onFreeParking = viewModel::setFreeParking,
                    onPot = viewModel::setFreeParkingPot,
                    onEnforceInventory = viewModel::setEnforceInventory,
                    onHouseSaleFullPrice = viewModel::setHouseSaleFullPrice,
                    onHousesInBank = viewModel::setHousesInBank,
                    onHotelsInBank = viewModel::setHotelsInBank
                )

                1 -> WizardPropertiesStep(
                    state = state,
                    onPropertyClick = { editingSpaceId = it }
                )

                else -> WizardReviewStep(
                    state = state,
                    issues = viewModel.issues(),
                    onGoToPlayers = { viewModel.goToStep(0) },
                    onGoToProperties = { viewModel.goToStep(1) }
                )
            }
        }
    }

    positionPickerFor?.let { index ->
        val board = state.board
        if (board != null) {
            SpacePickerDialog(
                board = board,
                title = stringResource(R.string.choose_position),
                selectedIndex = state.players.getOrNull(index)?.position,
                onSelect = { space ->
                    viewModel.updatePlayer(index) { it.copy(position = space.index) }
                    positionPickerFor = null
                },
                onDismiss = { positionPickerFor = null }
            )
        } else {
            positionPickerFor = null
        }
    }

    editingSpaceId?.let { spaceId ->
        val board = state.board
        val property = state.properties[spaceId]
        val space = board?.space(spaceId)
        if (board != null && property != null && space != null) {
            WizardPropertyDialog(
                board = board,
                space = space,
                property = property,
                playerNames = state.players.map { it.name },
                onSave = { updated ->
                    viewModel.updateProperty(spaceId) { updated }
                    editingSpaceId = null
                },
                onDismiss = { editingSpaceId = null }
            )
        } else {
            editingSpaceId = null
        }
    }
}

@Composable
private fun StepHeader(step: Int) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val labels = listOf(
            R.string.wizard_step_players,
            R.string.wizard_step_properties,
            R.string.wizard_step_review
        )
        labels.forEachIndexed { index, label ->
            val selected = index == step
            Text(
                text = "${index + 1}. " + stringResource(label),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    HorizontalDivider()
}

@Composable
private fun WizardPlayersStep(
    state: WizardState,
    onBoardSelected: (String) -> Unit,
    onGameName: (String) -> Unit,
    onPlayerName: (Int, String) -> Unit,
    onCash: (Int, String) -> Unit,
    onToken: (Int, com.monopolytracker.domain.model.TokenColor) -> Unit,
    onPositionClick: (Int) -> Unit,
    onJail: (Int, Boolean) -> Unit,
    onJailTurns: (Int, String) -> Unit,
    onJailCards: (Int, String) -> Unit,
    onBankrupt: (Int, Boolean) -> Unit,
    onCurrentPlayer: (Int) -> Unit,
    onAddPlayer: () -> Unit,
    onRemovePlayer: (Int) -> Unit,
    onDigitStyle: (DigitStyle) -> Unit,
    onFreeParking: (Boolean) -> Unit,
    onPot: (String) -> Unit,
    onEnforceInventory: (Boolean) -> Unit,
    onHouseSaleFullPrice: (Boolean) -> Unit,
    onHousesInBank: (String) -> Unit,
    onHotelsInBank: (String) -> Unit
) {
    val board = state.board
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(title = stringResource(R.string.board_edition)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.boards.forEach { edition ->
                        FilterChip(
                            selected = board?.boardId == edition.boardId,
                            onClick = { onBoardSelected(edition.boardId) },
                            enabled = edition.error == null,
                            label = {
                                Text(
                                    if (edition.language == BoardLanguage.BN) edition.displayName
                                    else edition.displayName
                                )
                            }
                        )
                    }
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
                onValueChange = onGameName,
                label = { Text(stringResource(R.string.game_name_optional)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            Text(
                stringResource(R.string.wizard_players_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        items(state.players.size) { index ->
            val player = state.players[index]
            val spaceName = board?.spaceAt(player.position)?.let { board.spaceName(it) } ?: ""
            SectionCard(
                title = stringResource(R.string.player_number, index + 1)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = player.name,
                        onValueChange = { value -> onPlayerName(index, value) },
                        label = { Text(stringResource(R.string.player_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        stringResource(R.string.token_colour),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TokenPicker(selected = player.token, onSelect = { onToken(index, it) })
                    OutlinedTextField(
                        value = player.cash,
                        onValueChange = { value -> onCash(index, value) },
                        label = { Text(stringResource(R.string.cash)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = { onPositionClick(index) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.position_value, spaceName))
                    }
                    SwitchRow(
                        label = stringResource(R.string.in_jail),
                        checked = player.inJail,
                        onCheckedChange = { onJail(index, it) }
                    )
                    if (player.inJail) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = player.jailTurns,
                                onValueChange = { onJailTurns(index, it) },
                                label = { Text(stringResource(R.string.jail_turns)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = player.jailCards,
                                onValueChange = { onJailCards(index, it) },
                                label = { Text(stringResource(R.string.jail_cards)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    } else {
                        OutlinedTextField(
                            value = player.jailCards,
                            onValueChange = { onJailCards(index, it) },
                            label = { Text(stringResource(R.string.jail_cards)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    SwitchRow(
                        label = stringResource(R.string.status_bankrupt),
                        checked = player.bankrupt,
                        onCheckedChange = { onBankrupt(index, it) }
                    )
                    FilterChip(
                        selected = state.currentPlayerIndex == index,
                        onClick = { onCurrentPlayer(index) },
                        enabled = !player.bankrupt,
                        label = { Text(stringResource(R.string.current_player)) }
                    )
                    if (state.players.size > 2) {
                        OutlinedButton(
                            onClick = { onRemovePlayer(index) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.remove_player))
                        }
                    }
                }
            }
        }

        item {
            OutlinedButton(onClick = onAddPlayer, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.add_player))
            }
        }

        item {
            SectionCard(title = stringResource(R.string.shared_game_state)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SwitchRow(
                        label = stringResource(R.string.free_parking_rule),
                        checked = state.freeParkingEnabled,
                        onCheckedChange = onFreeParking
                    )
                    if (state.freeParkingEnabled) {
                        OutlinedTextField(
                            value = state.freeParkingPot,
                            onValueChange = onPot,
                            label = { Text(stringResource(R.string.free_parking_pot)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    SwitchRow(
                        label = stringResource(R.string.enforce_inventory),
                        checked = state.enforceInventory,
                        onCheckedChange = onEnforceInventory
                    )
                    SwitchRow(
                        label = stringResource(R.string.house_sale_full_price),
                        checked = state.houseSaleFullPrice,
                        onCheckedChange = onHouseSaleFullPrice
                    )
                    if (state.enforceInventory) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = state.housesInBank,
                                onValueChange = onHousesInBank,
                                label = { Text(stringResource(R.string.houses_in_bank)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = state.hotelsInBank,
                                onValueChange = onHotelsInBank,
                                label = { Text(stringResource(R.string.hotels_in_bank)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Text(
                        stringResource(R.string.number_display),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = state.digitStyle == DigitStyle.WESTERN,
                            onClick = { onDigitStyle(DigitStyle.WESTERN) },
                            label = { Text(stringResource(R.string.digits_western)) }
                        )
                        FilterChip(
                            selected = state.digitStyle == DigitStyle.BANGLA,
                            onClick = { onDigitStyle(DigitStyle.BANGLA) },
                            label = { Text(stringResource(R.string.digits_bangla)) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WizardPropertiesStep(
    state: WizardState,
    onPropertyClick: (String) -> Unit
) {
    val board = state.board ?: return
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                stringResource(R.string.wizard_properties_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        board.groupsWithMembers().forEach { (group, spaces) ->
            item(key = group.id) {
                Column {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GroupSwatch(group.colorHex)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            board.groupName(group),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    spaces.forEach { space ->
                        WizardPropertyRow(
                            board = board,
                            space = space,
                            property = state.properties[space.id],
                            players = state.players,
                            onClick = { onPropertyClick(space.id) }
                        )
                    }
                }
            }
        }
        item {
            val specials = board.purchasableSpaces().filter {
                it.type == com.monopolytracker.domain.model.SpaceType.RAILWAY ||
                    it.type == com.monopolytracker.domain.model.SpaceType.UTILITY
            }
            Column {
                Text(
                    stringResource(R.string.railways_and_utilities),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
                specials.forEach { space ->
                    WizardPropertyRow(
                        board = board,
                        space = space,
                        property = state.properties[space.id],
                        players = state.players,
                        onClick = { onPropertyClick(space.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun WizardPropertyRow(
    board: BoardConfig,
    space: BoardSpace,
    property: WizardProperty?,
    players: List<WizardPlayer>,
    onClick: () -> Unit
) {
    val ownerName = property?.ownerIndex?.let { players.getOrNull(it)?.name }
    val detail = buildString {
        append(ownerName ?: stringResource(R.string.unowned))
        if (property?.mortgaged == true) append(" · ${stringResource(R.string.mortgaged)}")
        if (property?.hotel == true) append(" · ${stringResource(R.string.hotel)}")
        else if ((property?.houses ?: 0) > 0) append(" · ${property?.houses} ${stringResource(R.string.houses)}")
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(board.spaceName(space), style = MaterialTheme.typography.bodyLarge)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (property?.ownerIndex != null) {
                    PlayerDot(players.getOrNull(property.ownerIndex)?.token ?: com.monopolytracker.domain.model.TokenColor.GREY, 8)
                    Spacer(Modifier.width(5.dp))
                }
                Text(
                    detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Text(stringResource(R.string.action_edit), style = MaterialTheme.typography.labelMedium)
    }
    HorizontalDivider()
}

@Composable
private fun WizardReviewStep(
    state: WizardState,
    issues: List<com.monopolytracker.domain.rules.ValidationIssue>,
    onGoToPlayers: () -> Unit,
    onGoToProperties: () -> Unit
) {
    val board = state.board ?: return
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(title = stringResource(R.string.review_players)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.players.forEachIndexed { index, player ->
                        val space = board.spaceAt(player.position)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PlayerDot(player.token, 12)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    player.name + if (index == state.currentPlayerIndex)
                                        " · ${stringResource(R.string.current_player)}" else "",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    buildString {
                                        append(player.cash)
                                        if (space != null) append(" · ${board.spaceName(space)}")
                                        if (player.inJail) append(" · ${stringResource(R.string.in_jail)}")
                                        if (player.bankrupt) append(" · ${stringResource(R.string.status_bankrupt)}")
                                        val cards = player.jailCards.toIntOrNull() ?: 0
                                        if (cards > 0) append(" · ${cards} ${stringResource(R.string.jail_cards)}")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    TextButton(onClick = onGoToPlayers) { Text(stringResource(R.string.action_edit)) }
                }
            }
        }

        item {
            SectionCard(title = stringResource(R.string.review_properties)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.players.forEachIndexed { index, player ->
                        val owned = state.properties.filterValues { it.ownerIndex == index }
                        val mortgaged = owned.count { it.value.mortgaged }
                        val houses = owned.values.sumOf { it.houses }
                        val hotels = owned.count { it.value.hotel }
                        Text(
                            stringResource(
                                R.string.review_player_properties,
                                player.name,
                                owned.size,
                                mortgaged,
                                houses,
                                hotels
                            ),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    TextButton(onClick = onGoToProperties) { Text(stringResource(R.string.action_edit)) }
                }
            }
        }

        if (state.freeParkingEnabled) {
            item {
                SectionCard(title = stringResource(R.string.free_parking_pot)) {
                    Text(
                        stringResource(R.string.pot_value_display, state.freeParkingPot.ifBlank { "0" }),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        if (issues.isNotEmpty()) {
            item {
                SectionCard(title = stringResource(R.string.review_warnings)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        issues.take(20).forEach { issue ->
                            val color = if (issue.severity == IssueSeverity.ERROR)
                                MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant
                            Text(
                                "• " + issue.text(board, state.players.map { it.name }),
                                style = MaterialTheme.typography.bodySmall,
                                color = color
                            )
                        }
                        Text(
                            stringResource(R.string.review_override_note),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WizardPropertyDialog(
    board: BoardConfig,
    space: BoardSpace,
    property: WizardProperty,
    playerNames: List<String>,
    onSave: (WizardProperty) -> Unit,
    onDismiss: () -> Unit
) {
    var ownerIndex by remember(space.id) { mutableStateOf(property.ownerIndex) }
    var mortgaged by remember(space.id) { mutableStateOf(property.mortgaged) }
    var houses by remember(space.id) { mutableStateOf(property.houses) }
    var hotel by remember(space.id) { mutableStateOf(property.hotel) }
    val canBuild = space.type == com.monopolytracker.domain.model.SpaceType.PROPERTY

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(board.spaceName(space)) },
        text = {
            Column(
                Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(stringResource(R.string.owner), style = MaterialTheme.typography.labelMedium)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = ownerIndex == null,
                        onClick = { ownerIndex = null },
                        label = { Text(stringResource(R.string.unowned)) }
                    )
                    playerNames.forEachIndexed { index, name ->
                        FilterChip(
                            selected = ownerIndex == index,
                            onClick = { ownerIndex = index },
                            label = { Text(name.ifBlank { stringResource(R.string.player_number, index + 1) }) }
                        )
                    }
                }
                SwitchRow(
                    label = stringResource(R.string.mortgaged),
                    checked = mortgaged,
                    onCheckedChange = { mortgaged = it }
                )
                if (canBuild) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.houses), modifier = Modifier.weight(1f))
                        OutlinedButton(onClick = { if (houses > 0) houses-- }, enabled = houses > 0) {
                            Text("−")
                        }
                        Text(
                            "  $houses  ",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        OutlinedButton(
                            onClick = { if (houses < 4) { houses++; hotel = false } },
                            enabled = houses < 4
                        ) {
                            Text("+")
                        }
                    }
                    SwitchRow(
                        label = stringResource(R.string.hotel),
                        checked = hotel,
                        onCheckedChange = {
                            hotel = it
                            if (it) houses = 0
                        }
                    )
                }
                if (mortgaged && (houses > 0 || hotel)) {
                    Text(
                        stringResource(R.string.warning_mortgaged_buildings),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                val data = space.property
                if (data != null) {
                    Text(
                        stringResource(
                            R.string.property_reference,
                            board.currency.symbol + data.price,
                            board.currency.symbol + data.mortgageValue
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(WizardProperty(ownerIndex, mortgaged, houses, hotel))
            }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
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
