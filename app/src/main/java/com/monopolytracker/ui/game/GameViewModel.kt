package com.monopolytracker.ui.game

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.monopolytracker.AppContainer
import com.monopolytracker.data.repository.JailReleaseMethod
import com.monopolytracker.data.repository.NegativeCashError
import com.monopolytracker.data.repository.PropertyChange
import com.monopolytracker.data.repository.RentOutcome
import com.monopolytracker.data.repository.TradeOffer
import com.monopolytracker.domain.rules.BuildDirection
import com.monopolytracker.domain.model.DigitStyle
import com.monopolytracker.domain.model.GameState
import com.monopolytracker.domain.model.GameStatus
import com.monopolytracker.domain.model.SpaceType
import com.monopolytracker.domain.model.TransactionType
import com.monopolytracker.domain.rules.RentBlockReason
import com.monopolytracker.ui.components.UiMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LastMove(
    val playerId: Long,
    val spaceId: String,
    val diceTotal: Int? = null
)

/**
 * Shown when an action would take a player's cash below zero. Confirming repeats the same
 * action with the negative cash allowed.
 */
data class NegativeCashPrompt(
    val playerName: String,
    val cash: Long,
    val payment: Long,
    val onConfirm: () -> Unit
)

class GameViewModel(
    private val container: AppContainer,
    val gameId: Long
) : ViewModel() {

    private val repository = container.gameRepository

    val state: StateFlow<GameState?> = repository.observeGameState(gameId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _message = MutableStateFlow<UiMessage?>(null)
    val message: StateFlow<UiMessage?> = _message.asStateFlow()

    private val _lastMove = MutableStateFlow<LastMove?>(null)
    val lastMove: StateFlow<LastMove?> = _lastMove.asStateFlow()

    private val _negativePrompt = MutableStateFlow<NegativeCashPrompt?>(null)
    val negativePrompt: StateFlow<NegativeCashPrompt?> = _negativePrompt.asStateFlow()

    private val _turnMessage = MutableStateFlow<String?>(null)
    val turnMessage: StateFlow<String?> = _turnMessage.asStateFlow()

    fun dismissTurnMessage() {
        _turnMessage.value = null
    }

    fun dismissNegativePrompt() {
        _negativePrompt.value = null
    }

    fun confirmNegativePrompt() {
        val prompt = _negativePrompt.value ?: return
        _negativePrompt.value = null
        prompt.onConfirm()
    }

    /**
     * Runs a money action. If it fails because cash would go below zero, the viewer sees a
     * confirmation prompt and the action runs again with the negative cash allowed.
     */
    private fun <T> cashAware(
        onResult: (Result<T>) -> Unit,
        action: suspend (allowNegative: Boolean) -> Result<T>
    ) {
        viewModelScope.launch {
            val result = action(false)
            val error = result.exceptionOrNull() as? NegativeCashError
            if (error == null) {
                onResult(result)
            } else {
                _negativePrompt.value = NegativeCashPrompt(
                    playerName = error.playerName,
                    cash = error.cash,
                    payment = error.payment,
                    onConfirm = {
                        viewModelScope.launch { onResult(action(true)) }
                    }
                )
            }
        }
    }

    private fun saved(onSuccess: () -> Unit = {}) = { result: Result<*> ->
        if (result.isSuccess) {
            _message.value = UiMessage.SAVED
            onSuccess()
        } else {
            _message.value = UiMessage.GENERIC_ERROR
        }
    }

    fun dismissMessage() {
        _message.value = null
    }

    fun clearLastMove() {
        _lastMove.value = null
    }

    fun move(
        playerId: Long,
        destination: Int,
        diceTotal: Int?,
        collectGoSalary: Boolean = true
    ) {
        viewModelScope.launch {
            repository.movePlayer(gameId, playerId, destination, diceTotal, collectGoSalary)
                .fold(
                    onSuccess = {
                        val space = repository.boardOf(gameId)?.spaceAt(destination)
                        if (space != null && (space.type.isPurchasable || space.type == SpaceType.TAX)) {
                            _lastMove.value = LastMove(playerId, space.id, diceTotal)
                        }
                    },
                    onFailure = { _message.value = UiMessage.GENERIC_ERROR }
                )
        }
    }

    fun collectRent(
        spaceId: String,
        payerId: Long,
        diceTotal: Int?,
        allowNegative: Boolean = false
    ) {
        viewModelScope.launch {
            when (val outcome = repository.collectRent(gameId, spaceId, payerId, diceTotal, allowNegative)) {
                is RentOutcome.Recorded -> _message.value = UiMessage.RENT_RECORDED
                is RentOutcome.NeedsDiceTotal -> _message.value = UiMessage.RENT_NEEDS_DICE
                is RentOutcome.Blocked -> _message.value = when (outcome.reason) {
                    RentBlockReason.MORTGAGED -> UiMessage.RENT_BLOCKED_MORTGAGED
                    RentBlockReason.UNOWNED -> UiMessage.RENT_BLOCKED_UNOWNED
                    RentBlockReason.NOT_RENTABLE -> UiMessage.RENT_BLOCKED_UNOWNED
                }

                is RentOutcome.InsufficientCash -> {
                    _negativePrompt.value = NegativeCashPrompt(
                        playerName = state.value?.player(payerId)?.name ?: "",
                        cash = outcome.available,
                        payment = outcome.amount,
                        onConfirm = {
                            collectRent(spaceId, payerId, diceTotal, allowNegative = true)
                        }
                    )
                }

                is RentOutcome.Failed -> _message.value = UiMessage.GENERIC_ERROR
            }
        }
    }

    fun addToDebt(creditorId: Long, debtorId: Long, amount: Long) {
        viewModelScope.launch {
            repository.addToDebt(gameId, creditorId, debtorId, amount).fold(
                onSuccess = { _message.value = UiMessage.SAVED },
                onFailure = { _message.value = UiMessage.GENERIC_ERROR }
            )
        }
    }

    fun quickBuy(spaceId: String, buyerId: Long, onSuccess: () -> Unit = {}) {
        cashAware(saved(onSuccess)) { allow ->
            repository.quickBuy(gameId, spaceId, buyerId, allowNegative = allow)
        }
    }

    fun lendMoney(lenderId: Long, borrowerId: Long, amount: Long, onSuccess: () -> Unit = {}) {
        if (amount <= 0) {
            _message.value = UiMessage.AMOUNT_REQUIRED
            return
        }
        if (lenderId == borrowerId) {
            _message.value = UiMessage.SAME_PLAYER
            return
        }
        cashAware(saved(onSuccess)) { allow ->
            repository.lendMoney(gameId, lenderId, borrowerId, amount, allowNegative = allow)
        }
    }

    fun collectDebt(debtId: Long) {
        viewModelScope.launch {
            repository.collectDebt(gameId, debtId).fold(
                onSuccess = { _message.value = UiMessage.SAVED },
                onFailure = { _message.value = UiMessage.GENERIC_ERROR }
            )
        }
    }

    fun trade(offer: TradeOffer, onSuccess: () -> Unit = {}) {
        cashAware(
            onResult = { result ->
                result.fold(
                    onSuccess = {
                        _message.value = UiMessage.SAVED
                        onSuccess()
                    },
                    onFailure = { _message.value = UiMessage.TRADE_FAILED }
                )
            },
            action = { allow -> repository.trade(gameId, offer, allowNegative = allow) }
        )
    }

    fun settleAuction(
        spaceId: String,
        winnerId: Long?,
        amount: Long,
        onSuccess: () -> Unit = {}
    ) {
        cashAware(saved(onSuccess)) { allow ->
            repository.settleAuction(gameId, spaceId, winnerId, amount, allowNegative = allow)
        }
    }

    fun buildGroup(
        groupId: String,
        direction: BuildDirection,
        count: Int,
        recordMoney: Boolean = true,
        onSuccess: () -> Unit = {}
    ) {
        cashAware(
            onResult = { result ->
                result.fold(
                    onSuccess = {
                        _message.value = UiMessage.SAVED
                        onSuccess()
                    },
                    onFailure = { _message.value = UiMessage.GROUP_BUILD_FAILED }
                )
            },
            action = { allow ->
                repository.buildGroup(gameId, groupId, direction, count, recordMoney, allowNegative = allow)
            }
        )
    }

    fun settleBankruptcy(playerId: Long, creditorId: Long?, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            repository.settleBankruptcy(gameId, playerId, creditorId).fold(
                onSuccess = {
                    _message.value = UiMessage.SAVED
                    onSuccess()
                },
                onFailure = { _message.value = UiMessage.GENERIC_ERROR }
            )
        }
    }

    fun applyProperty(change: PropertyChange, onSuccess: () -> Unit = {}) {
        cashAware(
            onResult = { result ->
                result.fold(
                    onSuccess = {
                        _message.value = UiMessage.SAVED
                        onSuccess()
                    },
                    onFailure = { _message.value = UiMessage.PROPERTY_INVALID }
                )
            },
            action = { allow ->
                repository.applyPropertyChange(gameId, change.copy(allowNegative = allow))
            }
        )
    }

    fun transfer(
        type: TransactionType,
        fromPlayerId: Long?,
        toPlayerId: Long?,
        amount: Long,
        onSuccess: () -> Unit = {}
    ) {
        if (amount <= 0) {
            _message.value = UiMessage.AMOUNT_REQUIRED
            return
        }
        if (fromPlayerId != null && fromPlayerId == toPlayerId) {
            _message.value = UiMessage.SAME_PLAYER
            return
        }
        cashAware(saved(onSuccess)) { allow ->
            repository.transferMoney(
                gameId = gameId,
                type = type,
                fromPlayerId = fromPlayerId,
                toPlayerId = toPlayerId,
                amount = amount,
                allowNegative = allow
            )
        }
    }

    fun setJail(playerId: Long, inJail: Boolean, jailTurns: Int = 0) {
        viewModelScope.launch {
            repository.setJail(gameId, playerId, inJail, jailTurns)
                .onFailure { _message.value = UiMessage.GENERIC_ERROR }
        }
    }

    fun releaseFromJail(playerId: Long, method: JailReleaseMethod) {
        cashAware(
            onResult = { result ->
                result.onFailure {
                    _message.value = if (method == JailReleaseMethod.USED_CARD) UiMessage.NO_JAIL_CARD
                    else UiMessage.GENERIC_ERROR
                }
            },
            action = { allow -> repository.releaseFromJail(gameId, playerId, method, allowNegative = allow) }
        )
    }

    fun changeJailCards(playerId: Long, delta: Int) {
        viewModelScope.launch {
            repository.changeJailCards(gameId, playerId, delta)
                .onFailure { _message.value = UiMessage.GENERIC_ERROR }
        }
    }

    fun setBankrupt(playerId: Long, bankrupt: Boolean) {
        viewModelScope.launch {
            repository.setBankrupt(gameId, playerId, bankrupt)
                .onFailure { _message.value = UiMessage.GENERIC_ERROR }
        }
    }

    fun setCurrentPlayer(playerId: Long) {
        viewModelScope.launch {
            repository.setCurrentPlayer(gameId, playerId)
                .onFailure { _message.value = UiMessage.GENERIC_ERROR }
        }
    }

    fun endTurn() {
        viewModelScope.launch {
            repository.endTurn(gameId).fold(
                onSuccess = { nextPlayerId ->
                    _turnMessage.value = state.value?.player(nextPlayerId)?.name
                },
                onFailure = { _message.value = UiMessage.NO_ACTIVE_PLAYER }
            )
        }
    }

    fun exportGame(onReady: (String) -> Unit) {
        viewModelScope.launch {
            repository.exportGame(gameId).fold(
                onSuccess = { json -> onReady(json) },
                onFailure = { _message.value = UiMessage.GENERIC_ERROR }
            )
        }
    }

    fun setCash(playerId: Long, newCash: Long, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            repository.setCash(gameId, playerId, newCash).fold(
                onSuccess = { onSuccess() },
                onFailure = { _message.value = UiMessage.GENERIC_ERROR }
            )
        }
    }

    fun contributeToPot(playerId: Long, amount: Long, onSuccess: () -> Unit = {}) {
        if (amount <= 0) {
            _message.value = UiMessage.AMOUNT_REQUIRED
            return
        }
        cashAware(
            onResult = { result ->
                result.fold(
                    onSuccess = { onSuccess() },
                    onFailure = {
                        _message.value = if (state.value?.game?.freeParkingEnabled == false)
                            UiMessage.POT_DISABLED else UiMessage.GENERIC_ERROR
                    }
                )
            },
            action = { allow ->
                repository.contributeToPot(gameId, playerId, amount, allowNegative = allow)
            }
        )
    }

    fun payoutPot(playerId: Long) {
        viewModelScope.launch {
            repository.payoutPot(gameId, playerId).onFailure {
                _message.value = UiMessage.POT_EMPTY
            }
        }
    }

    fun setFreeParkingEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setFreeParkingEnabled(gameId, enabled)
                .onFailure { _message.value = UiMessage.GENERIC_ERROR }
        }
    }

    fun setDigitStyle(style: DigitStyle) {
        viewModelScope.launch { repository.setDigitStyle(gameId, style) }
    }

    fun setHouseSaleFullPrice(fullPrice: Boolean) {
        viewModelScope.launch { repository.setHouseSaleFullPrice(gameId, fullPrice) }
    }

    fun setStatus(status: GameStatus) {
        viewModelScope.launch {
            repository.setGameStatus(gameId, status)
                .onFailure { _message.value = UiMessage.GENERIC_ERROR }
        }
    }

    fun undo() {
        viewModelScope.launch {
            repository.undoLast(gameId).fold(
                onSuccess = {
                    _lastMove.value = null
                    _message.value = UiMessage.UNDONE
                },
                onFailure = { _message.value = UiMessage.NOTHING_TO_UNDO }
            )
        }
    }
}
