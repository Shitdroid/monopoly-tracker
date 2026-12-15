package com.monopolytracker.ui.properties

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.monopolytracker.domain.model.BoardConfig
import com.monopolytracker.domain.model.BoardSpace
import com.monopolytracker.domain.model.GameState
import com.monopolytracker.domain.model.SpaceType
import com.monopolytracker.ui.components.EmptyState
import com.monopolytracker.ui.components.GroupSwatch
import com.monopolytracker.ui.components.NegativeCashDialog
import com.monopolytracker.ui.components.PlayerDot
import com.monopolytracker.ui.components.SearchField
import com.monopolytracker.ui.components.text
import com.monopolytracker.ui.game.BuildGroupDialog
import com.monopolytracker.ui.game.GameViewModel
import com.monopolytracker.ui.game.labelRes

private enum class PropertyFilter { ALL, UNOWNED, MORTGAGED, BUILDINGS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PropertiesScreen(
    container: AppContainer,
    gameId: Long,
    onBack: () -> Unit,
    onOpenProperty: (String) -> Unit
) {
    val viewModel: GameViewModel = viewModel(
        key = "game-$gameId",
        factory = viewModelFactory { initializer { GameViewModel(container, gameId) } }
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val negativePrompt by viewModel.negativePrompt.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(PropertyFilter.ALL) }
    var ownerFilter by remember { mutableLongStateOf(-1L) }
    var buildGroupId by remember { mutableStateOf<String?>(null) }

    val messageText = message?.text()
    LaunchedEffect(message) {
        if (message != null && messageText != null) {
            snackbarHostState.showSnackbar(messageText)
            viewModel.dismissMessage()
        }
    }

    val gameState = state
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.properties)) },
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
        if (gameState == null) {
            EmptyState(stringResource(R.string.loading), Modifier.padding(innerPadding))
            return@Scaffold
        }
        val board = gameState.board
        fun matches(space: BoardSpace): Boolean {
            val property = gameState.property(space.id)
            val ownerOk = ownerFilter == -1L || property.ownerId == ownerFilter
            val filterOk = when (filter) {
                PropertyFilter.ALL -> true
                PropertyFilter.UNOWNED -> property.ownerId == null
                PropertyFilter.MORTGAGED -> property.mortgaged
                PropertyFilter.BUILDINGS -> property.hasBuildings
            }
            val queryOk = query.isBlank() ||
                board.spaceName(space).contains(query, ignoreCase = true) ||
                space.name.bn.contains(query, ignoreCase = true)
            return ownerOk && filterOk && queryOk
        }

        LazyColumn(
            modifier = Modifier.padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                SearchField(query, { query = it }, stringResource(R.string.search_properties))
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = filter == PropertyFilter.ALL,
                        onClick = { filter = PropertyFilter.ALL },
                        label = { Text(stringResource(R.string.filter_all)) }
                    )
                    FilterChip(
                        selected = filter == PropertyFilter.UNOWNED,
                        onClick = { filter = PropertyFilter.UNOWNED },
                        label = { Text(stringResource(R.string.unowned)) }
                    )
                    FilterChip(
                        selected = filter == PropertyFilter.MORTGAGED,
                        onClick = { filter = PropertyFilter.MORTGAGED },
                        label = { Text(stringResource(R.string.mortgaged)) }
                    )
                }
            }
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    FilterChip(
                        selected = filter == PropertyFilter.BUILDINGS,
                        onClick = { filter = PropertyFilter.BUILDINGS },
                        label = { Text(stringResource(R.string.with_buildings)) }
                    )
                    FilterChip(
                        selected = ownerFilter == -1L,
                        onClick = { ownerFilter = -1L },
                        label = { Text(stringResource(R.string.all_players)) }
                    )
                    gameState.players.forEach { player ->
                        FilterChip(
                            selected = ownerFilter == player.id,
                            onClick = { ownerFilter = player.id },
                            label = { Text(player.name) },
                            leadingIcon = { PlayerDot(player.token, 10) }
                        )
                    }
                }
            }

            board.groupsWithMembers().forEach { (group, spaces) ->
                val visible = spaces.filter { matches(it) }
                if (visible.isNotEmpty()) {
                    item(key = "group-${group.id}") {
                        Row(
                            Modifier.fillMaxWidth().padding(top = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GroupSwatch(group.colorHex)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                board.groupName(group),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            if (spaces.any { it.type == SpaceType.PROPERTY }) {
                                TextButton(onClick = { buildGroupId = group.id }) {
                                    Text(stringResource(R.string.group_build_button))
                                }
                            }
                        }
                    }
                    item(key = "members-${group.id}") {
                        Column {
                            visible.forEach { space ->
                                PropertyRow(
                                    board = board,
                                    state = gameState,
                                    space = space,
                                    onClick = { onOpenProperty(space.id) }
                                )
                                HorizontalDivider()
                            }
                        }
                    }
                }
            }

            val specials = board.purchasableSpaces().filter {
                (it.type == SpaceType.RAILWAY || it.type == SpaceType.UTILITY) && matches(it)
            }
            if (specials.isNotEmpty()) {
                item(key = "specials-header") {
                    Text(
                        stringResource(R.string.railways_and_utilities),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                item(key = "specials") {
                    Column {
                        specials.forEach { space ->
                            PropertyRow(
                                board = board,
                                state = gameState,
                                space = space,
                                onClick = { onOpenProperty(space.id) }
                            )
                            HorizontalDivider()
                        }
                    }
                }
            }

            if (board.purchasableSpaces().none { matches(it) }) {
                item { EmptyState(stringResource(R.string.no_properties_match)) }
            }
        }
    }

    if (gameState != null) {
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
    }
}

@Composable
private fun PropertyRow(
    board: BoardConfig,
    state: GameState,
    space: BoardSpace,
    onClick: () -> Unit
) {
    val property = state.property(space.id)
    val owner = state.player(property.ownerId)
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(board.spaceName(space), style = MaterialTheme.typography.bodyLarge)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (owner != null) {
                    PlayerDot(owner.token, 8)
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    buildString {
                        append(owner?.name ?: stringResource(R.string.unowned))
                        if (property.mortgaged) append(" · ${stringResource(R.string.mortgaged)}")
                        if (property.hotel) append(" · ${stringResource(R.string.hotel)}")
                        else if (property.houses > 0) append(" · ${property.houses} ${stringResource(R.string.houses)}")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Text(
            stringResource(R.string.action_edit),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
    }
}
