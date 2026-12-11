package com.monopolytracker.ui.setup

import android.content.SharedPreferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.monopolytracker.AppContainer
import com.monopolytracker.data.board.BoardEdition
import com.monopolytracker.data.repository.ExistingGameInput
import com.monopolytracker.data.repository.ExistingPlayerInput
import com.monopolytracker.data.repository.ExistingPropertyInput
import com.monopolytracker.domain.model.BoardConfig
import com.monopolytracker.domain.model.DigitStyle
import com.monopolytracker.domain.model.Game
import com.monopolytracker.domain.model.GameState
import com.monopolytracker.domain.model.GameStatus
import com.monopolytracker.domain.model.Player
import com.monopolytracker.domain.model.PropertyState
import com.monopolytracker.domain.model.SpaceType
import com.monopolytracker.domain.model.TokenColor
import com.monopolytracker.domain.rules.MoneyFormat
import com.monopolytracker.domain.rules.StateValidator
import com.monopolytracker.domain.rules.ValidationIssue
import com.monopolytracker.ui.components.UiMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

data class WizardPlayer(
    val name: String,
    val token: TokenColor,
    val cash: String,
    val position: Int,
    val inJail: Boolean,
    val jailTurns: String,
    val jailCards: String,
    val bankrupt: Boolean
)

data class WizardProperty(
    val ownerIndex: Int?,
    val mortgaged: Boolean,
    val houses: Int,
    val hotel: Boolean
)

data class WizardState(
    val boards: List<BoardEdition> = emptyList(),
    val board: BoardConfig? = null,
    val step: Int = 0,
    val gameName: String = "",
    val digitStyle: DigitStyle = DigitStyle.WESTERN,
    val freeParkingEnabled: Boolean = false,
    val freeParkingPot: String = "",
    val enforceInventory: Boolean = false,
    val houseSaleFullPrice: Boolean = false,
    val housesInBank: String = "",
    val hotelsInBank: String = "",
    val players: List<WizardPlayer> = emptyList(),
    val properties: Map<String, WizardProperty> = emptyMap(),
    val currentPlayerIndex: Int = 0,
    val saving: Boolean = false
) {
    val stepCount: Int get() = 3

    val playersValid: Boolean
        get() = players.size >= 2 && players.all {
            it.name.isNotBlank() && MoneyFormat.parseAmount(it.cash) != null
        }

    val canConfirm: Boolean get() = board != null && playersValid && !saving
}

class ExistingGameViewModel(
    private val container: AppContainer,
    private val prefs: SharedPreferences
) : ViewModel() {

    private val _state = MutableStateFlow(WizardState())
    val state: StateFlow<WizardState> = _state.asStateFlow()

    private val _message = MutableStateFlow<UiMessage?>(null)
    val message: StateFlow<UiMessage?> = _message.asStateFlow()

    init {
        val editions = container.boardRepository.editions()
        val board = editions.firstOrNull { it.error == null }
            ?.let { container.boardRepository.loadOrNull(it.boardId) }
        _state.value = WizardState(
            boards = editions,
            board = board,
            players = defaultPlayers(board),
            properties = defaultProperties(board),
            housesInBank = board?.rules?.houseSupply?.toString() ?: "",
            hotelsInBank = board?.rules?.hotelSupply?.toString() ?: ""
        )
        restoreDraft()
    }

    fun selectBoard(boardId: String) {
        val board = container.boardRepository.loadOrNull(boardId) ?: return
        val start = startIndex(board)
        update { current ->
            current.copy(
                board = board,
                properties = defaultProperties(board),
                players = current.players.map {
                    it.copy(position = if (board.spaceAt(it.position) == null) start else it.position)
                },
                housesInBank = board.rules.houseSupply.toString(),
                hotelsInBank = board.rules.hotelSupply.toString()
            )
        }
    }

    fun setGameName(value: String) = update { it.copy(gameName = value) }

    fun setDigitStyle(style: DigitStyle) = update { it.copy(digitStyle = style) }

    fun setFreeParking(enabled: Boolean) = update { it.copy(freeParkingEnabled = enabled) }

    fun setFreeParkingPot(value: String) = update { it.copy(freeParkingPot = value) }

    fun setEnforceInventory(enabled: Boolean) = update { it.copy(enforceInventory = enabled) }

    fun setHouseSaleFullPrice(enabled: Boolean) = update { it.copy(houseSaleFullPrice = enabled) }

    fun setHousesInBank(value: String) = update { it.copy(housesInBank = value) }

    fun setHotelsInBank(value: String) = update { it.copy(hotelsInBank = value) }

    fun updatePlayer(index: Int, transform: (WizardPlayer) -> WizardPlayer) = update { state ->
        state.copy(
            players = state.players.mapIndexed { playerIndex, player ->
                if (playerIndex == index) transform(player) else player
            }
        )
    }

    fun addPlayer() {
        val state = _state.value
        val board = state.board ?: return
        val usedTokens = state.players.map { it.token }.toSet()
        val token = TokenColor.entries.firstOrNull { it !in usedTokens } ?: TokenColor.GREY
        val player = WizardPlayer(
            name = "Player ${state.players.size + 1}",
            token = token,
            cash = board.rules.startingCash.toString(),
            position = startIndex(board),
            inJail = false,
            jailTurns = "0",
            jailCards = "0",
            bankrupt = false
        )
        update { it.copy(players = it.players + player) }
    }

    fun removePlayer(index: Int) {
        val state = _state.value
        if (state.players.size <= 2) return
        val players = state.players.filterIndexed { playerIndex, _ -> playerIndex != index }
        val properties = state.properties.mapValues { (_, property) ->
            when {
                property.ownerIndex == null -> property
                property.ownerIndex == index -> property.copy(ownerIndex = null)
                property.ownerIndex > index -> property.copy(ownerIndex = property.ownerIndex - 1)
                else -> property
            }
        }
        update {
            it.copy(
                players = players,
                properties = properties,
                currentPlayerIndex = it.currentPlayerIndex.coerceIn(0, players.lastIndex)
            )
        }
    }

    fun setCurrentPlayer(index: Int) = update {
        it.copy(currentPlayerIndex = index.coerceIn(0, (it.players.size - 1).coerceAtLeast(0)))
    }

    fun updateProperty(spaceId: String, transform: (WizardProperty) -> WizardProperty) = update { state ->
        val current = state.properties[spaceId] ?: WizardProperty(null, false, 0, false)
        state.copy(properties = state.properties + (spaceId to transform(current)))
    }

    fun goToStep(step: Int) {
        val state = _state.value
        if (step !in 0 until state.stepCount) return
        if (step > 0 && !state.playersValid) return
        update { it.copy(step = step) }
    }

    fun nextStep() {
        val state = _state.value
        if (state.step == 0 && !state.playersValid) return
        goToStep((state.step + 1).coerceAtMost(state.stepCount - 1))
    }

    fun previousStep() {
        goToStep((_state.value.step - 1).coerceAtLeast(0))
    }

    fun dismissMessage() {
        _message.value = null
    }

    fun issues(): List<ValidationIssue> {
        val state = _state.value
        val board = state.board ?: return emptyList()
        val players = state.players.mapIndexed { index, wizardPlayer ->
            Player(
                id = index.toLong() + 1,
                gameId = 0,
                seatIndex = index,
                name = wizardPlayer.name,
                token = wizardPlayer.token,
                cash = MoneyFormat.parseAmount(wizardPlayer.cash) ?: 0L,
                position = wizardPlayer.position,
                inJail = wizardPlayer.inJail,
                jailTurns = wizardPlayer.jailTurns.toIntOrNull() ?: 0,
                jailCards = wizardPlayer.jailCards.toIntOrNull() ?: 0,
                bankrupt = wizardPlayer.bankrupt
            )
        }
        val properties = state.properties.map { (spaceId, property) ->
            PropertyState(
                gameId = 0,
                spaceId = spaceId,
                ownerId = property.ownerIndex?.let { players.getOrNull(it)?.id },
                mortgaged = property.mortgaged,
                houses = property.houses,
                hotel = property.hotel
            )
        }
        val game = Game(
            id = 0,
            name = state.gameName,
            boardId = board.boardId,
            boardDataVersion = board.dataVersion,
            status = GameStatus.ACTIVE,
            currentPlayerId = players.getOrNull(state.currentPlayerIndex)?.id,
            freeParkingEnabled = state.freeParkingEnabled,
            freeParkingPot = MoneyFormat.parseAmount(state.freeParkingPot) ?: 0L,
            enforceInventory = state.enforceInventory,
            houseSaleFullPrice = state.houseSaleFullPrice,
            housesInBank = state.housesInBank.toIntOrNull() ?: board.rules.houseSupply,
            hotelsInBank = state.hotelsInBank.toIntOrNull() ?: board.rules.hotelSupply,
            digitStyle = state.digitStyle,
            turnNumber = 1,
            createdAt = 0
        )
        val gameState = GameState(
            game = game,
            board = board,
            players = players,
            properties = properties.associateBy { it.spaceId },
            transactions = emptyList(),
            events = emptyList(),
            canUndo = false
        )
        return StateValidator.gameIssues(gameState)
    }

    fun confirm(onCreated: (Long) -> Unit) {
        val state = _state.value
        val board = state.board ?: return
        if (!state.canConfirm) return
        update { it.copy(saving = true) }
        viewModelScope.launch {
            val input = ExistingGameInput(
                name = state.gameName.trim(),
                boardId = board.boardId,
                players = state.players.map {
                    ExistingPlayerInput(
                        name = it.name.trim(),
                        token = it.token,
                        cash = MoneyFormat.parseAmount(it.cash) ?: 0L,
                        position = it.position,
                        inJail = it.inJail,
                        jailTurns = it.jailTurns.toIntOrNull() ?: 0,
                        jailCards = it.jailCards.toIntOrNull() ?: 0,
                        bankrupt = it.bankrupt
                    )
                },
                properties = state.properties.map { (spaceId, property) ->
                    ExistingPropertyInput(
                        spaceId = spaceId,
                        ownerIndex = property.ownerIndex,
                        mortgaged = property.mortgaged,
                        houses = property.houses,
                        hotel = property.hotel
                    )
                },
                currentPlayerIndex = state.currentPlayerIndex,
                freeParkingEnabled = state.freeParkingEnabled,
                freeParkingPot = MoneyFormat.parseAmount(state.freeParkingPot) ?: 0L,
                enforceInventory = state.enforceInventory,
                houseSaleFullPrice = state.houseSaleFullPrice,
                housesInBank = state.housesInBank.toIntOrNull() ?: board.rules.houseSupply,
                hotelsInBank = state.hotelsInBank.toIntOrNull() ?: board.rules.hotelSupply,
                digitStyle = state.digitStyle
            )
            container.gameRepository.createExistingGame(input).fold(
                onSuccess = { gameId ->
                    clearDraft()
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

    private fun update(block: (WizardState) -> WizardState) {
        val next = block(_state.value)
        _state.value = next
        saveDraft(next)
    }

    private fun startIndex(board: BoardConfig): Int =
        board.spaces.firstOrNull { it.type == SpaceType.GO }?.index ?: 0

    private fun defaultPlayers(board: BoardConfig?): List<WizardPlayer> {
        val cash = board?.rules?.startingCash?.toString() ?: "1500"
        val start = board?.let { startIndex(it) } ?: 0
        return listOf(
            WizardPlayer("Player 1", TokenColor.RED, cash, start, false, "0", "0", false),
            WizardPlayer("Player 2", TokenColor.BLUE, cash, start, false, "0", "0", false)
        )
    }

    private fun defaultProperties(board: BoardConfig?): Map<String, WizardProperty> {
        if (board == null) return emptyMap()
        return board.purchasableSpaces().associate {
            it.id to WizardProperty(ownerIndex = null, mortgaged = false, houses = 0, hotel = false)
        }
    }

    private fun saveDraft(state: WizardState) {
        val board = state.board ?: return
        val playersJson = JSONArray()
        state.players.forEach { player ->
            playersJson.put(
                JSONObject().apply {
                    put("name", player.name)
                    put("token", player.token.name)
                    put("cash", player.cash)
                    put("position", player.position)
                    put("inJail", player.inJail)
                    put("jailTurns", player.jailTurns)
                    put("jailCards", player.jailCards)
                    put("bankrupt", player.bankrupt)
                }
            )
        }
        val propertiesJson = JSONArray()
        state.properties.forEach { (spaceId, property) ->
            propertiesJson.put(
                JSONObject().apply {
                    put("spaceId", spaceId)
                    put("ownerIndex", property.ownerIndex ?: JSONObject.NULL)
                    put("mortgaged", property.mortgaged)
                    put("houses", property.houses)
                    put("hotel", property.hotel)
                }
            )
        }
        val json = JSONObject().apply {
            put("boardId", board.boardId)
            put("gameName", state.gameName)
            put("step", state.step)
            put("digitStyle", state.digitStyle.name)
            put("freeParkingEnabled", state.freeParkingEnabled)
            put("freeParkingPot", state.freeParkingPot)
            put("enforceInventory", state.enforceInventory)
            put("housesInBank", state.housesInBank)
            put("hotelsInBank", state.hotelsInBank)
            put("players", playersJson)
            put("properties", propertiesJson)
            put("currentPlayerIndex", state.currentPlayerIndex)
        }
        prefs.edit().putString(DRAFT_KEY, json.toString()).apply()
    }

    private fun restoreDraft() {
        val raw = prefs.getString(DRAFT_KEY, null) ?: return
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return
        val boardId = json.optString("boardId")
        val board = container.boardRepository.loadOrNull(boardId) ?: return
        val savedProperties = mutableMapOf<String, WizardProperty>()
        val propertiesJson = json.optJSONArray("properties") ?: JSONArray()
        for (index in 0 until propertiesJson.length()) {
            val item = propertiesJson.getJSONObject(index)
            val spaceId = item.getString("spaceId")
            if (board.space(spaceId) == null) continue
            savedProperties[spaceId] = WizardProperty(
                ownerIndex = if (item.isNull("ownerIndex")) null else item.getInt("ownerIndex"),
                mortgaged = item.optBoolean("mortgaged", false),
                houses = item.optInt("houses", 0),
                hotel = item.optBoolean("hotel", false)
            )
        }
        val playersJson = json.optJSONArray("players") ?: JSONArray()
        val players = (0 until playersJson.length()).map { index ->
            val item = playersJson.getJSONObject(index)
            WizardPlayer(
                name = item.optString("name", "Player ${index + 1}"),
                token = TokenColor.fromName(item.optString("token")),
                cash = item.optString("cash", board.rules.startingCash.toString()),
                position = item.optInt("position", startIndex(board)),
                inJail = item.optBoolean("inJail", false),
                jailTurns = item.optString("jailTurns", "0"),
                jailCards = item.optString("jailCards", "0"),
                bankrupt = item.optBoolean("bankrupt", false)
            )
        }
        if (players.isEmpty()) return
        _state.value = _state.value.copy(
            board = board,
            gameName = json.optString("gameName", ""),
            step = json.optInt("step", 0).coerceIn(0, 2),
            digitStyle = runCatching { DigitStyle.valueOf(json.optString("digitStyle")) }
                .getOrDefault(DigitStyle.WESTERN),
            freeParkingEnabled = json.optBoolean("freeParkingEnabled", false),
            freeParkingPot = json.optString("freeParkingPot", ""),
            enforceInventory = json.optBoolean("enforceInventory", false),
            housesInBank = json.optString("housesInBank", board.rules.houseSupply.toString()),
            hotelsInBank = json.optString("hotelsInBank", board.rules.hotelSupply.toString()),
            players = players,
            properties = defaultProperties(board) + savedProperties,
            currentPlayerIndex = json.optInt("currentPlayerIndex", 0).coerceIn(0, players.lastIndex)
        )
    }

    private fun clearDraft() {
        prefs.edit().remove(DRAFT_KEY).apply()
    }

    companion object {
        const val PREFS_NAME = "existing_game_draft"
        private const val DRAFT_KEY = "draft_v1"
    }
}
