package com.monopolytracker.ui.games

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.monopolytracker.AppContainer
import com.monopolytracker.data.repository.ImportReport
import com.monopolytracker.domain.model.BoardConfig
import com.monopolytracker.domain.model.Game
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class GameCard(
    val game: Game,
    val board: BoardConfig?
)

class GameListViewModel(private val container: AppContainer) : ViewModel() {

    val games: StateFlow<List<GameCard>> = container.gameRepository.observeGames()
        .map { games ->
            games.map { game ->
                GameCard(game = game, board = container.boardRepository.loadOrNull(game.boardId))
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun deleteGame(gameId: Long) {
        viewModelScope.launch {
            container.gameRepository.deleteGame(gameId)
        }
    }

    fun importGame(json: String, onDone: (ImportReport?) -> Unit) {
        viewModelScope.launch {
            container.gameRepository.importGame(json).fold(
                onSuccess = { report -> onDone(report) },
                onFailure = { onDone(null) }
            )
        }
    }
}
