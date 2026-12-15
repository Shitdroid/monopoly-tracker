package com.monopolytracker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.monopolytracker.domain.model.BoardConfig
import com.monopolytracker.domain.model.BoardCurrency
import com.monopolytracker.domain.model.DigitStyle
import com.monopolytracker.domain.model.Player
import com.monopolytracker.domain.model.TokenColor
import com.monopolytracker.domain.rules.MoneyFormat

fun TokenColor.color(): Color = Color(android.graphics.Color.parseColor(hex))

/** A short haptic tap for key action buttons. */
@Composable
fun rememberHaptic(): () -> Unit {
    val haptics = LocalHapticFeedback.current
    return remember(haptics) {
        { haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
    }
}

@Composable
fun PlayerName(
    player: Player,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    fontWeight: FontWeight? = null,
    maxLines: Int = 1
) {
    Text(
        player.name,
        modifier = modifier,
        style = style,
        color = player.token.color(),
        fontWeight = fontWeight,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis
    )
}

class MoneyFormatter(private val currency: BoardCurrency, private val digitStyle: DigitStyle) {
    fun format(amount: Long): String = MoneyFormat.money(amount, currency, digitStyle)
    fun formatPlain(amount: Long): String = MoneyFormat.digits(amount, digitStyle)
}

fun rememberMoneyFormatter(board: BoardConfig, digitStyle: DigitStyle): MoneyFormatter =
    MoneyFormatter(board.currency, digitStyle)

@Composable
fun PlayerDot(token: TokenColor, size: Int = 12, selected: Boolean = false) {
    Box(
        Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(token.color())
            .then(
                if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                else Modifier.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
            )
    )
}

@Composable
fun PlayerCard(
    player: Player,
    board: BoardConfig,
    digitStyle: DigitStyle,
    isCurrent: Boolean,
    isSelected: Boolean,
    trailing: String? = null,
    onClick: () -> Unit
) {
    val money = rememberMoneyFormatter(board, digitStyle)
    Card(
        modifier = Modifier
            .width(150.dp)
            .padding(end = 8.dp)
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (isCurrent) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surface
        ),
        border = if (isSelected) CardDefaults.outlinedCardBorder() else null
    ) {
        Column(Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PlayerDot(player.token, 14)
                Spacer(Modifier.width(6.dp))
                PlayerName(
                    player = player,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                money.format(player.cash),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(2.dp))
            Text(
                trailing ?: if (player.bankrupt) stringBankrupt() else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun stringBankrupt(): String = androidx.compose.ui.res.stringResource(com.monopolytracker.R.string.status_bankrupt)

@Composable
fun SectionCard(
    title: String?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            if (title != null) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
            }
            content()
        }
    }
}

@Composable
fun InfoRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier
) {
    Row(modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = valueColor, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun GroupSwatch(colorHex: String, modifier: Modifier = Modifier) {
    val color = Color(android.graphics.Color.parseColor(colorHex))
    Box(
        modifier
            .size(14.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(color)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(3.dp))
    )
}

@Composable
fun SearchField(value: String, onValueChange: (String) -> Unit, label: String, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(dismissLabel) } }
    )
}

@Composable
fun PlayerFilterRow(
    players: List<Player>,
    selectedId: Long?,
    onSelect: (Long?) -> Unit,
    allLabel: String
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FilterChip(selected = selectedId == null, onClick = { onSelect(null) }, label = { Text(allLabel) })
        players.forEach { player ->
            FilterChip(
                selected = selectedId == player.id,
                onClick = { onSelect(player.id) },
                label = { PlayerName(player = player, style = MaterialTheme.typography.labelLarge) },
                leadingIcon = { PlayerDot(player.token, 10) }
            )
        }
    }
}

@Composable
fun EmptyState(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
