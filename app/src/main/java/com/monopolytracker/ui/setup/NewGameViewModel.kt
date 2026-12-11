package com.monopolytracker.ui.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.monopolytracker.AppContainer
import com.monopolytracker.data.board.BoardEdition
import com.monopolytracker.data.repository.NewGameInput
import com.monopolytracker.data.repository.NewPlayerInput
import com.monopolytracker.domain.model.BoardConfig
import com.monopolytracker.domain.model.DigitStyle
import com.monopolytracker.domain.model.SpaceType
import com.monopolytracker.domain.model.TokenColor
import com.monopolytracker.domain.rules.MoneyFormat
import com.monopolytracker.ui.components.UiMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SetupPlayerForm(
    val name: String,
    val token: TokenColor,
    val startingCash: String
)

data class NewGameState(
    val boards: List<BoardEdition> = emptyList(),
    val board: BoardConfig? = null,
    val gameName: String = "",
    val players: List<SetupPlayerForm> = emptyList(),
    val startingPlayerIndex: Int = 0,
    val freeParkingEnabled: Boolean = false,
    val enforceInventory: Boolean = false,
    val houseSaleFullPrice: Boolean = false,
    val digitStyle: DigitStyle = DigitStyle.WESTERN,
    val saving: Boolean = false
) {
    val canCreate: Boolean
        get() = board != null &&
            players.size >= 2 &&
            players.all { it.name.isNotBlank() && MoneyFormat.parseAmount(it.startingCash) != null } &&
            !saving
}

class NewGameViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(NewGameState())
    val state: StateFlow<NewGameState> = _state.asStateFlow()

    private val _message = MutableStateFlow<UiMessage?>(null)
    val message: StateFlow<UiMessage?> = _message.asStateFlow()

    private val tokenOrder = TokenColor.entries

    init {
        val editions = container.boardRepository.editions()
        val board = editions.firstOrNull { it.error == null }
            ?.let { container.boardRepository.loadOrNull(it.boardId) }
        _state.value = NewGameState(
            boards = editions,
            board = board,
            players = defaultPlayers(board)
        )
    }

    fun selectBoard(boardId: String) {
        val board = container.boardRepository.loadOrNull(boardId) ?: return
        _state.value = _state.value.copy(
            board = board,
            players = _state.value.players.map {
                it.copy(startingCash = board.rules.startingCash.toString())
            }
        )
    }

    fun setGameName(value: String) {
        _state.value = _state.value.copy(gameName = value)
    }

    fun updatePlayer(index: Int, transform: (SetupPlayerForm) -> SetupPlayerForm) {
        _state.value = _state.value.copy(
            players = _state.value.players.mapIndexed { playerIndex, player ->
                if (playerIndex == index) transform(player) else player
            }
        )
    }

    fun addPlayer() {
        val players = _state.value.players
        if (players.size >= tokenOrder.size) return
        val nextToken = tokenOrder.firstOrNull { token -> players.none { it.token == token } } ?: tokenOrder[0]
        val cash = _state.value.board?.rules?.startingCash?.toString() ?: "1500"
        _state.value = _state.value.copy(
            players = players + SetupPlayerForm(
                name = "Player ${players.size + 1}",
                token = nextToken,
                startingCash = cash
            )
        )
    }

    fun removePlayer(index: Int) {
        val state = _state.value
        if (state.players.size <= 2) return
        val players = state.players.filterIndexed { playerIndex, _ -> playerIndex != index }
        _state.value = state.copy(
            players = players,
            startingPlayerIndex = state.startingPlayerIndex.coerceIn(0, players.lastIndex)
        )
    }

    fun setStartingPlayer(index: Int) {
        _state.value = _state.value.copy(startingPlayerIndex = index)
    }

    fun setFreeParking(enabled: Boolean) {
        _state.value = _state.value.copy(freeParkingEnabled = enabled)
    }

    fun setEnforceInventory(enabled: Boolean) {
        _state.value = _state.value.copy(enforceInventory = enabled)
    }

    fun setHouseSaleFullPrice(enabled: Boolean) {
        _state.value = _state.value.copy(houseSaleFullPrice = enabled)
    }

    fun setDigitStyle(style: DigitStyle) {
        _state.value = _state.value.copy(digitStyle = style)
    }

    fun dismissMessage() {
        _message.value = null
    }

    fun create(onCreated: (Long) -> Unit) {
        val state = _state.value
        val board = state.board ?: return
        if (!state.canCreate) return
        _state.value = state.copy(saving = true)
        viewModelScope.launch {
            val input = NewGameInput(
                name = state.gameName.trim(),
                boardId = board.boardId,
                players = state.players.map {
                    NewPlayerInput(
                        name = it.name.trim(),
                        token = it.token,
                        startingCash = MoneyFormat.parseAmount(it.startingCash) ?: 0L
                    )
                },
                startingPlayerIndex = state.startingPlayerIndex,
                freeParkingEnabled = state.freeParkingEnabled,
                enforceInventory = state.enforceInventory,
                houseSaleFullPrice = state.houseSaleFullPrice,
                digitStyle = state.digitStyle
            )
            container.gameRepository.createNewGame(input).fold(
                onSuccess = { gameId ->
                    _state.value = _state.value.copy(saving = false)
                    onCreated(gameId)
                },
                onFailure = {
                    _state.value = _state.value.copy(saving = false)
                    _message.value = UiMessage.GENERIC_ERROR
                }
            )
        }
    }

    private fun defaultPlayers(board: BoardConfig?): List<SetupPlayerForm> {
        val cash = board?.rules?.startingCash?.toString() ?: "1500"
        return listOf(
            SetupPlayerForm("Player 1", TokenColor.RED, cash),
            SetupPlayerForm("Player 2", TokenColor.BLUE, cash)
        )
    }

    @Suppress("unused")
    private fun startSpaceIndex(board: BoardConfig): Int =
        board.spaces.firstOrNull { it.type == SpaceType.GO }?.index ?: 0
}
