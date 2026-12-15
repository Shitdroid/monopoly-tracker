package com.monopolytracker.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.monopolytracker.R
import com.monopolytracker.domain.model.GameState
import com.monopolytracker.ui.game.NegativeCashPrompt

/**
 * Confirmation shown when a payment would take a player's cash below zero.
 */
@Composable
fun NegativeCashDialog(
    state: GameState,
    prompt: NegativeCashPrompt,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val money = rememberMoneyFormatter(state.board, state.game.digitStyle)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.negative_cash_title)) },
        text = {
            Text(
                stringResource(
                    R.string.negative_cash_body,
                    prompt.playerName,
                    money.format(prompt.cash),
                    money.format(prompt.payment),
                    money.format(prompt.cash - prompt.payment)
                )
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.negative_cash_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
