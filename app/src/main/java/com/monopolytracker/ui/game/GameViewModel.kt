package com.monopolytracker.ui.game

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.monopolytracker.AppContainer
import com.monopolytracker.data.repository.JailReleaseMethod
import com.monopolytracker.data.repository.PropertyChange
import com.monopolytracker.data.repository.RentOutcome
import com.monopolytracker.data.repository.TradeOffer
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

data class RentDebtPrompt(
    val spaceId: String,
    val payerId: Long,
    val ownerId: Long,
    val amount: Long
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

    private val _rentDebtPrompt = MutableStateFlow<RentDebtPrompt?>(null)
    val rentDebtPrompt: StateFlow<RentDebtPrompt?> = _rentDebtPrompt.asStateFlow()

    private val _turnMessage = MutableStateFlow<String?>(null)
    val turnMessage: StateFlow<String?> = _turnMessage.asStateFlow()

    fun dismissTurnMessage() {
        _turnMessage.value = null
    }

    fun dismissRentDebtPrompt() {
        _rentDebtPrompt.value = null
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

    fun collectRent(spaceId: String, payerId: Long, diceTotal: Int?) {
        viewModelScope.launch {
            when (val outcome = repository.collectRent(gameId, spaceId, payerId, diceTotal)) {
                is RentOutcome.Recorded -> _message.value = UiMessage.RENT_RECORDED
                is RentOutcome.NeedsDiceTotal -> _message.value = UiMessage.RENT_NEEDS_DICE
                is RentOutcome.Blocked -> _message.value = when (outcome.reason) {
                    RentBlockReason.MORTGAGED -> UiMessage.RENT_BLOCKED_MORTGAGED
                    RentBlockReason.UNOWNED -> UiMessage.RENT_BLOCKED_UNOWNED
                    RentBlockReason.NOT_RENTABLE -> UiMessage.RENT_BLOCKED_UNOWNED
                }

                is RentOutcome.InsufficientCash -> {
                    val current = state.value
                    val ownerId = current?.property(spaceId)?.ownerId
                    if (ownerId != null) {
                        _rentDebtPrompt.value = RentDebtPrompt(
                            spaceId = spaceId,
                            payerId = payerId,
                            ownerId = ownerId,
                            amount = outcome.amount
                        )
                    } else {
                        _message.value = UiMessage.GENERIC_ERROR
                    }
                }

                is RentOutcome.Failed -> _message.value = UiMessage.GENERIC_ERROR
            }
        }
    }

    fun confirmRentDebt() {
        val prompt = _rentDebtPrompt.value ?: return
        viewModelScope.launch {
            repository.addToDebt(gameId, prompt.ownerId, prompt.payerId, prompt.amount).fold(
                onSuccess = {
                    _rentDebtPrompt.value = null
                    _message.value = UiMessage.SAVED
                },
                onFailure = {
                    _rentDebtPrompt.value = null
                    _message.value = UiMessage.GENERIC_ERROR
                }
            )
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

    fun quickBuy(spaceId: String, buyerId: Long) {
        viewModelScope.launch {
            repository.quickBuy(gameId, spaceId, buyerId).fold(
                onSuccess = { _message.value = UiMessage.SAVED },
                onFailure = { _message.value = UiMessage.GENERIC_ERROR }
            )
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
        viewModelScope.launch {
            repository.lendMoney(gameId, lenderId, borrowerId, amount).fold(
                onSuccess = {
                    _message.value = UiMessage.SAVED
                    onSuccess()
                },
                onFailure = { _message.value = UiMessage.GENERIC_ERROR }
            )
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
        viewModelScope.launch {
            repository.trade(gameId, offer).fold(
                onSuccess = {
                    _message.value = UiMessage.SAVED
                    onSuccess()
                },
                onFailure = { _message.value = UiMessage.TRADE_FAILED }
            )
        }
    }

    fun settleAuction(
        spaceId: String,
        winnerId: Long?,
        amount: Long,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repository.settleAuction(gameId, spaceId, winnerId, amount).fold(
                onSuccess = {
                    _message.value = UiMessage.SAVED
                    onSuccess()
                },
                onFailure = { _message.value = UiMessage.GENERIC_ERROR }
            )
        }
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
        viewModelScope.launch {
            repository.applyPropertyChange(gameId, change).fold(
                onSuccess = {
                    _message.value = UiMessage.SAVED
                    onSuccess()
                },
                onFailure = { _message.value = UiMessage.PROPERTY_INVALID }
            )
        }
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
        viewModelScope.launch {
            repository.transferMoney(
                gameId = gameId,
                type = type,
                fromPlayerId = fromPlayerId,
                toPlayerId = toPlayerId,
                amount = amount
            ).fold(
                onSuccess = {
                    _message.value = UiMessage.SAVED
                    onSuccess()
                },
                onFailure = { _message.value = UiMessage.GENERIC_ERROR }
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
        viewModelScope.launch {
            repository.releaseFromJail(gameId, playerId, method).onFailure {
                _message.value = if (method == JailReleaseMethod.USED_CARD) UiMessage.NO_JAIL_CARD
                else UiMessage.GENERIC_ERROR
            }
        }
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
        viewModelScope.launch {
            repository.contributeToPot(gameId, playerId, amount).fold(
                onSuccess = { onSuccess() },
                onFailure = {
                    _message.value = if (state.value?.game?.freeParkingEnabled == false)
                        UiMessage.POT_DISABLED else UiMessage.GENERIC_ERROR
                }
            )
        }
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
