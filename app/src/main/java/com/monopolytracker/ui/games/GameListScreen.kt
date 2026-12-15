package com.monopolytracker.ui.games

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.ui.text.intl.Locale
import com.monopolytracker.AppContainer
import com.monopolytracker.R
import com.monopolytracker.data.repository.ImportReport
import com.monopolytracker.domain.model.GameStatus
import com.monopolytracker.ui.components.ConfirmDialog
import com.monopolytracker.ui.components.EmptyState
import com.monopolytracker.ui.components.text
import java.text.SimpleDateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameListScreen(
    container: AppContainer,
    onNewGame: () -> Unit,
    onRecordExisting: () -> Unit,
    onOpenGame: (Long) -> Unit
) {
    val viewModel: GameListViewModel = viewModel(
        factory = viewModelFactory { initializer { GameListViewModel(container) } }
    )
    val games by viewModel.games.collectAsStateWithLifecycle()
    var languageMenuOpen by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<GameCard?>(null) }
    var importReport by remember { mutableStateOf<ImportReport?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val json = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)
                        ?.bufferedReader()
                        ?.use { it.readText() }
                }.getOrNull()
            }
            if (json.isNullOrBlank()) {
                snackbarHostState.showSnackbar(context.getString(R.string.import_failed))
                return@launch
            }
            viewModel.importGame(json) { report ->
                if (report == null) {
                    scope.launch {
                        snackbarHostState.showSnackbar(context.getString(R.string.import_failed))
                    }
                } else if (report.issues.isEmpty()) {
                    onOpenGame(report.gameId)
                } else {
                    importReport = report
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    TextButton(onClick = { languageMenuOpen = true }) {
                        Text(
                            if (Locale.current.language == "bn") stringResource(R.string.language_bangla)
                            else stringResource(R.string.language_english)
                        )
                    }
                    DropdownMenu(
                        expanded = languageMenuOpen,
                        onDismissRequest = { languageMenuOpen = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.language_english)) },
                            onClick = {
                                languageMenuOpen = false
                                AppCompatDelegate.setApplicationLocales(
                                    LocaleListCompat.forLanguageTags("en")
                                )
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.language_bangla)) },
                            onClick = {
                                languageMenuOpen = false
                                AppCompatDelegate.setApplicationLocales(
                                    LocaleListCompat.forLanguageTags("bn")
                                )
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
                Text(
                    stringResource(R.string.game_list_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            item {
                Button(onClick = onNewGame, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.new_game))
                }
            }
            item {
                OutlinedButton(onClick = onRecordExisting, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.record_existing_game))
                }
            }
            item {
                OutlinedButton(
                    onClick = { importLauncher.launch(arrayOf("*/*")) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.import_game))
                }
            }
            if (games.isEmpty()) {
                item { EmptyState(stringResource(R.string.no_games_body)) }
            } else {
                item {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.saved_games),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                items(games, key = { it.game.id }) { card ->
                    GameRow(
                        card = card,
                        onClick = { onOpenGame(card.game.id) },
                        onDelete = { deleteTarget = card }
                    )
                }
            }
        }
    }

    importReport?.let { report ->
        AlertDialog(
            onDismissRequest = { importReport = null },
            title = { Text(stringResource(R.string.import_report_title)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(stringResource(R.string.import_report_body, report.issues.size))
                    Spacer(Modifier.height(6.dp))
                    report.issues.take(20).forEach { issue ->
                        Text(
                            "• " + issue.text(),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }
                    if (report.issues.size > 20) {
                        Text(
                            stringResource(R.string.import_issues_more, report.issues.size - 20),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val gameId = report.gameId
                    importReport = null
                    onOpenGame(gameId)
                }) {
                    Text(stringResource(R.string.import_report_open))
                }
            },
            dismissButton = {
                TextButton(onClick = { importReport = null }) {
                    Text(stringResource(R.string.import_report_close))
                }
            }
        )
    }

    val target = deleteTarget
    if (target != null) {
        ConfirmDialog(
            title = stringResource(R.string.delete_game_title),
            text = stringResource(R.string.delete_game_body, target.game.name),
            confirmLabel = stringResource(R.string.action_delete),
            dismissLabel = stringResource(R.string.action_cancel),
            onConfirm = {
                viewModel.deleteGame(target.game.id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null }
        )
    }
}

@Composable
private fun GameRow(card: GameCard, onClick: () -> Unit, onDelete: () -> Unit) {
    val board = card.board
    val formatter = remember { SimpleDateFormat("d MMM yyyy, HH:mm", java.util.Locale.getDefault()) }
    Card(onClick = onClick, colors = CardDefaults.cardColors()) {
        Row(
            Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        card.game.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (card.game.status != GameStatus.ACTIVE) {
                        Text(
                            "  ·  " + stringResource(
                                if (card.game.status == GameStatus.PAUSED) R.string.status_paused
                                else R.string.status_completed
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    board?.displayName?.resolve(board.primaryLanguage) ?: card.game.boardId,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    stringResource(
                        R.string.game_card_meta,
                        formatter.format(Date(card.game.createdAt)),
                        stringResource(R.string.turn_number, card.game.turnNumber)
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.action_delete))
            }
        }
    }
}
