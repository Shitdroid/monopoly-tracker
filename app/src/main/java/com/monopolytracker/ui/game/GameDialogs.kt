package com.monopolytracker.ui.game

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.monopolytracker.R
import com.monopolytracker.domain.model.BoardSpace
import com.monopolytracker.domain.model.DigitStyle
import com.monopolytracker.domain.model.GameState
import com.monopolytracker.domain.model.Player
import com.monopolytracker.domain.model.SpaceType
import com.monopolytracker.domain.model.TransactionType
import com.monopolytracker.domain.rules.MoneyFormat
import com.monopolytracker.domain.rules.RentCalculator
import com.monopolytracker.domain.rules.RentCalculation
import com.monopolytracker.ui.components.AmountKeypad
import com.monopolytracker.ui.components.SpaceList
import com.monopolytracker.ui.components.rememberHaptic
import com.monopolytracker.ui.components.rememberMoneyFormatter

@Composable
fun MoveDialog(
    state: GameState,
    initialPlayerId: Long?,
    onDismiss: () -> Unit,
    onConfirm: (playerId: Long, spaceIndex: Int, diceTotal: Int?) -> Unit
) {
    val activePlayers = state.activePlayers
    var playerId by remember {
        mutableStateOf(initialPlayerId ?: activePlayers.firstOrNull()?.id)
    }
    var destination by remember { mutableStateOf<BoardSpace?>(null) }
    var diceText by remember { mutableStateOf("") }
    val money = rememberMoneyFormatter(state.board, state.game.digitStyle)
    val haptic = rememberHaptic()

    fun autoDestination(player: Player?, dice: Int) {
        if (player == null || dice <= 0 || state.board.spaces.isEmpty()) return
        val target = (player.position + dice) % state.board.spaces.size
        destination = state.board.spaceAt(target)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.move_player)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.player), style = MaterialTheme.typography.labelMedium)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    activePlayers.forEach { player ->
                        FilterChip(
                            selected = playerId == player.id,
                            onClick = {
                                playerId = player.id
                                diceText.toIntOrNull()?.let { autoDestination(player, it) }
                            },
                            label = { Text(player.name) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = diceText,
                    onValueChange = { value ->
                        diceText = value.filter { it.isDigit() }.take(2)
                        diceText.toIntOrNull()?.let { autoDestination(state.player(playerId), it) }
                    },
                    label = { Text(stringResource(R.string.dice_total)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(
                        R.string.destination_value,
                        destination?.let { state.board.spaceName(it) } ?: stringResource(R.string.none_selected)
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(4.dp))
                SpaceList(
                    board = state.board,
                    selectedIndex = destination?.index,
                    onSelect = { destination = it }
                )
                val player = state.player(playerId)
                if (player != null) {
                    Text(
                        stringResource(
                            R.string.current_position_value,
                            state.board.spaceAt(player.position)?.let { state.board.spaceName(it) } ?: ""
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        stringResource(R.string.go_salary_hint, money.format(state.board.rules.goSalary)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val target = destination
                    val payer = playerId
                    if (target != null && payer != null) {
                        haptic()
                        onConfirm(payer, target.index, diceText.toIntOrNull())
                    }
                },
                enabled = destination != null && playerId != null
            ) {
                Text(stringResource(R.string.action_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

@Composable
fun RentDialog(
    state: GameState,
    initialSpaceId: String?,
    onDismiss: () -> Unit,
    onRecord: (spaceId: String, payerId: Long, diceTotal: Int?) -> Unit,
    onAddDebt: (spaceId: String, payerId: Long, ownerId: Long, amount: Long) -> Unit
) {
    var spaceId by remember { mutableStateOf(initialSpaceId) }
    var payerId by remember {
        mutableStateOf(
            state.activePlayers.firstOrNull { it.id != state.property(initialSpaceId ?: "").ownerId }?.id
        )
    }
    var diceText by remember { mutableStateOf("") }
    val money = rememberMoneyFormatter(state.board, state.game.digitStyle)
    val haptic = rememberHaptic()
    val space = spaceId?.let { state.board.space(it) }
    val calculation = if (space != null) {
        RentCalculator.calculateForState(state, space.id, diceText.toIntOrNull())
    } else null
    val owner = space?.let { state.ownerOf(it.id) }
    val needsDice = space?.type == SpaceType.UTILITY

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.collect_rent)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    stringResource(
                        R.string.property_value,
                        space?.let { state.board.spaceName(it) } ?: stringResource(R.string.none_selected)
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                SpaceList(
                    board = state.board,
                    selectedIndex = space?.index,
                    onSelect = {
                        spaceId = it.id
                        payerId = state.activePlayers.firstOrNull { player ->
                            player.id != state.property(it.id).ownerId
                        }?.id
                    },
                    filter = { it.type.isPurchasable }
                )
                Spacer(Modifier.height(8.dp))
                if (space != null) {
                    Text(
                        stringResource(
                            R.string.owner_value,
                            owner?.name ?: stringResource(R.string.unowned)
                        ),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (needsDice) {
                        OutlinedTextField(
                            value = diceText,
                            onValueChange = { value -> diceText = value.filter { ch -> ch.isDigit() }.take(2) },
                            label = { Text(stringResource(R.string.dice_total)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Text(stringResource(R.string.payer), style = MaterialTheme.typography.labelMedium)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        state.activePlayers.filter { it.id != owner?.id }.forEach { player ->
                            FilterChip(
                                selected = payerId == player.id,
                                onClick = { payerId = player.id },
                                label = { Text(player.name) }
                            )
                        }
                    }
                    val calc = calculation
                    if (calc != null) {
                        HorizontalDivider(Modifier.padding(vertical = 6.dp))
                        RentSummary(state = state, calculation = calc, money = money::format)
                        val payer = state.player(payerId)
                        val creditor = owner
                        if (payer != null && creditor != null && calc.amount > payer.cash) {
                            Text(
                                stringResource(
                                    R.string.debt_not_enough_cash,
                                    money.format(payer.cash)
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                            OutlinedButton(
                                onClick = { onAddDebt(space.id, payer.id, creditor.id, calc.amount) }
                            ) {
                                Text(stringResource(R.string.move_to_debt))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            val calc = calculation
            TextButton(
                onClick = {
                    val target = space
                    val payer = payerId
                    if (target != null && payer != null && calc != null) {
                        haptic()
                        onRecord(target.id, payer, diceText.toIntOrNull())
                    }
                },
                enabled = calc != null && calc.amount > 0 && payerId != null
            ) {
                Text(stringResource(R.string.action_confirm_payment))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

@Composable
fun RentSummary(state: GameState, calculation: RentCalculation, money: (Long) -> String) {
    val explanation = calculation.explanation
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (calculation.blockedReason != null) {
            val text = when (calculation.blockedReason) {
                com.monopolytracker.domain.rules.RentBlockReason.MORTGAGED ->
                    stringResource(R.string.rent_blocked_mortgaged)

                com.monopolytracker.domain.rules.RentBlockReason.UNOWNED ->
                    stringResource(R.string.rent_blocked_unowned)

                com.monopolytracker.domain.rules.RentBlockReason.NOT_RENTABLE ->
                    stringResource(R.string.rent_blocked_not_rentable)
            }
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        if (calculation.needsDiceTotal) {
            Text(
                stringResource(R.string.rent_needs_dice),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
        Text(
            stringResource(R.string.rent_amount, money(calculation.amount)),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        when {
            explanation.hotel -> Text(
                stringResource(R.string.rent_basis_hotel),
                style = MaterialTheme.typography.labelSmall
            )

            explanation.houses > 0 -> Text(
                stringResource(R.string.rent_basis_houses, explanation.houses),
                style = MaterialTheme.typography.labelSmall
            )

            explanation.ownedRailways > 0 -> Text(
                stringResource(R.string.rent_basis_railways, explanation.ownedRailways),
                style = MaterialTheme.typography.labelSmall
            )

            explanation.ownedUtilities > 0 -> Text(
                stringResource(
                    R.string.rent_basis_utilities,
                    explanation.ownedUtilities,
                    explanation.utilityMultiplier,
                    explanation.diceTotal
                ),
                style = MaterialTheme.typography.labelSmall
            )

            else -> Text(
                stringResource(R.string.rent_basis_base, money(explanation.baseAmount)),
                style = MaterialTheme.typography.labelSmall
            )
        }
        if (explanation.monopolyDoubled) {
            Text(
                stringResource(R.string.rent_basis_monopoly),
                style = MaterialTheme.typography.labelSmall
            )
        }
        Text(
            stringResource(R.string.rent_confirm_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun PlayerDetailDialog(
    state: GameState,
    player: Player,
    onDismiss: () -> Unit,
    onSetJail: (Boolean) -> Unit,
    onRelease: (com.monopolytracker.data.repository.JailReleaseMethod) -> Unit,
    onChangeCards: (Int) -> Unit,
    onSetBankrupt: (Boolean) -> Unit,
    onSettleBankruptcy: () -> Unit,
    onSetCurrentPlayer: () -> Unit,
    onSetCash: (Long) -> Unit
) {
    var cashText by remember(player.id, player.cash) { mutableStateOf(player.cash.toString()) }
    val money = rememberMoneyFormatter(state.board, state.game.digitStyle)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(player.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    stringResource(
                        R.string.position_value,
                        state.board.spaceAt(player.position)?.let { state.board.spaceName(it) } ?: ""
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    money.format(player.cash),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = cashText,
                    onValueChange = { cashText = it.filter { ch -> ch.isDigit() } },
                    label = { Text(stringResource(R.string.correct_cash)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                TextButton(onClick = {
                    MoneyFormat.parseAmount(cashText)?.let(onSetCash)
                }) {
                    Text(stringResource(R.string.apply_cash_correction))
                }
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.jail_cards) + ": " + player.jailCards,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(onClick = { onChangeCards(-1) }) { Text("−") }
                    Spacer(Modifier.width(6.dp))
                    OutlinedButton(onClick = { onChangeCards(1) }) { Text("+") }
                }
                Spacer(Modifier.height(6.dp))
                if (player.inJail) {
                    Text(stringResource(R.string.in_jail), style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = { onRelease(com.monopolytracker.data.repository.JailReleaseMethod.PAID_FINE) }) {
                        Text(stringResource(R.string.pay_jail_fine, money.format(state.board.rules.jailFine)))
                    }
                    Button(
                        onClick = { onRelease(com.monopolytracker.data.repository.JailReleaseMethod.USED_CARD) },
                        enabled = player.jailCards > 0
                    ) {
                        Text(stringResource(R.string.use_jail_card))
                    }
                    OutlinedButton(onClick = {
                        onRelease(com.monopolytracker.data.repository.JailReleaseMethod.ROLLED_DOUBLES)
                    }) {
                        Text(stringResource(R.string.released_by_doubles))
                    }
                } else {
                    OutlinedButton(onClick = { onSetJail(true) }) {
                        Text(stringResource(R.string.send_to_jail))
                    }
                }
                Spacer(Modifier.height(6.dp))
                TextButton(onClick = { onSetBankrupt(!player.bankrupt) }) {
                    Text(
                        if (player.bankrupt) stringResource(R.string.mark_active)
                        else stringResource(R.string.mark_bankrupt)
                    )
                }
                if (!player.bankrupt) {
                    TextButton(onClick = onSettleBankruptcy) {
                        Text(stringResource(R.string.settle_bankruptcy))
                    }
                    TextButton(onClick = onSetCurrentPlayer) {
                        Text(stringResource(R.string.make_current_player))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
        }
    )
}

@Composable
fun PotContributeDialog(
    state: GameState,
    onDismiss: () -> Unit,
    onConfirm: (playerId: Long, amount: Long) -> Unit
) {
    var playerId by remember { mutableStateOf(state.activePlayers.firstOrNull()?.id) }
    var amountText by remember { mutableStateOf("") }
    val haptic = rememberHaptic()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_to_pot)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    state.activePlayers.forEach { player ->
                        FilterChip(
                            selected = playerId == player.id,
                            onClick = { playerId = player.id },
                            label = { Text(player.name) }
                        )
                    }
                }
                AmountKeypad(
                    value = amountText,
                    onValueChange = { amountText = it },
                    currency = state.board.currency,
                    digitStyle = state.game.digitStyle,
                    presets = listOf(10, 20, 50, 100, 200, 500, 1000)
                )
            }
        },
        confirmButton = {
            val payer = playerId
            TextButton(
                onClick = {
                    val amount = MoneyFormat.parseAmount(amountText)
                    if (payer != null && amount != null && amount > 0) {
                        haptic()
                        onConfirm(payer, amount)
                    }
                },
                enabled = playerId != null && (MoneyFormat.parseAmount(amountText) ?: 0L) > 0
            ) {
                Text(stringResource(R.string.action_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

@Composable
fun LendMoneyDialog(
    state: GameState,
    onDismiss: () -> Unit,
    onConfirm: (lenderId: Long, borrowerId: Long, amount: Long) -> Unit
) {
    var lenderId by remember { mutableStateOf(state.activePlayers.firstOrNull()?.id) }
    var borrowerId by remember { mutableStateOf(state.activePlayers.getOrNull(1)?.id) }
    var amountText by remember { mutableStateOf("") }
    val haptic = rememberHaptic()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.lend_money)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.lender), style = MaterialTheme.typography.labelMedium)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    state.activePlayers.forEach { player ->
                        FilterChip(
                            selected = lenderId == player.id,
                            onClick = { lenderId = player.id },
                            label = { Text(player.name) }
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.borrower), style = MaterialTheme.typography.labelMedium)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    state.activePlayers.forEach { player ->
                        FilterChip(
                            selected = borrowerId == player.id,
                            onClick = { borrowerId = player.id },
                            label = { Text(player.name) }
                        )
                    }
                }
                AmountKeypad(
                    value = amountText,
                    onValueChange = { amountText = it },
                    currency = state.board.currency,
                    digitStyle = state.game.digitStyle,
                    presets = listOf(100, 200, 500, 1000, 2000, 5000)
                )
            }
        },
        confirmButton = {
            val lender = lenderId
            val borrower = borrowerId
            TextButton(
                onClick = {
                    val amount = MoneyFormat.parseAmount(amountText)
                    if (lender != null && borrower != null && amount != null && amount > 0) {
                        haptic()
                        onConfirm(lender, borrower, amount)
                    }
                },
                enabled = lenderId != null && borrowerId != null &&
                    lenderId != borrowerId && (MoneyFormat.parseAmount(amountText) ?: 0L) > 0
            ) {
                Text(stringResource(R.string.action_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

@Composable
fun LastMovePrompt(
    state: GameState,
    lastMove: LastMove,
    onDismiss: () -> Unit,
    onCollectRent: () -> Unit,
    onRecordTax: () -> Unit,
    onEditProperty: () -> Unit,
    onBuy: () -> Unit
) {
    val space = state.board.space(lastMove.spaceId) ?: return
    val owner = state.ownerOf(space.id)
    val player = state.player(lastMove.playerId)
    val haptic = rememberHaptic()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(state.board.spaceName(space)) },
        text = {
            Column {
                Text(
                    stringResource(
                        R.string.move_result,
                        player?.name ?: "",
                        state.board.spaceName(space)
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
                when {
                    space.type == SpaceType.TAX -> Text(
                        stringResource(R.string.tax_hint, state.board.currency.symbol + space.taxAmount),
                        style = MaterialTheme.typography.bodySmall
                    )

                    owner != null && owner.id != player?.id -> Text(
                        stringResource(R.string.owned_by_value, owner.name),
                        style = MaterialTheme.typography.bodySmall
                    )

                    space.type.isPurchasable && owner == null -> Text(
                        stringResource(R.string.unowned_purchase_hint),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            when {
                space.type == SpaceType.TAX -> TextButton(onClick = { haptic(); onRecordTax() }) {
                    Text(stringResource(R.string.record_tax))
                }

                space.type.isPurchasable && owner != null && owner.id != player?.id -> Row {
                    TextButton(onClick = { haptic(); onCollectRent() }) {
                        Text(stringResource(R.string.collect_rent))
                    }
                    TextButton(onClick = { haptic(); onEditProperty() }) {
                        Text(stringResource(R.string.action_edit))
                    }
                }

                space.type.isPurchasable && owner == null && player != null -> Row {
                    TextButton(onClick = { haptic(); onBuy() }) {
                        Text(stringResource(R.string.action_buy))
                    }
                    TextButton(onClick = { haptic(); onEditProperty() }) {
                        Text(stringResource(R.string.action_edit))
                    }
                }

                space.type.isPurchasable -> Row {
                    TextButton(onClick = onEditProperty) {
                        Text(stringResource(R.string.action_edit))
                    }
                }

                else -> TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_done))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_done)) }
        }
    )
}

val defaultTransferTypes: List<TransactionType> = listOf(
    TransactionType.RENT,
    TransactionType.GO_SALARY,
    TransactionType.TAX,
    TransactionType.PURCHASE,
    TransactionType.MORTGAGE,
    TransactionType.REPAYMENT,
    TransactionType.UNMORTGAGE,
    TransactionType.BUILDING,
    TransactionType.TRADE,
    TransactionType.LOAN,
    TransactionType.DEBT_COLLECTION,
    TransactionType.OTHER
)

fun TransactionType.labelRes(): Int = when (this) {
    TransactionType.RENT -> R.string.transaction_rent
    TransactionType.GO_SALARY -> R.string.transaction_go_salary
    TransactionType.TAX -> R.string.transaction_tax
    TransactionType.PURCHASE -> R.string.transaction_purchase
    TransactionType.MORTGAGE -> R.string.transaction_mortgage
    TransactionType.UNMORTGAGE -> R.string.transaction_unmortgage
    TransactionType.REPAYMENT -> R.string.transaction_repayment
    TransactionType.JAIL_FINE -> R.string.transaction_jail_fine
    TransactionType.BUILDING -> R.string.transaction_building
    TransactionType.BUILDING_SALE -> R.string.transaction_building_sale
    TransactionType.TRADE -> R.string.transaction_trade
    TransactionType.FREE_PARKING_POT -> R.string.transaction_pot
    TransactionType.POT_PAYOUT -> R.string.transaction_pot_payout
    TransactionType.CORRECTION -> R.string.transaction_correction
    TransactionType.LOAN -> R.string.transaction_loan
    TransactionType.DEBT_COLLECTION -> R.string.transaction_debt_collection
    TransactionType.OTHER -> R.string.transaction_other
}

@Composable
fun DigitStyleLabel(style: DigitStyle): String = when (style) {
    DigitStyle.WESTERN -> stringResource(R.string.digits_western)
    DigitStyle.BANGLA -> stringResource(R.string.digits_bangla)
}
