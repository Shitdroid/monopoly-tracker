package com.monopolytracker.ui.game

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.monopolytracker.R
import com.monopolytracker.domain.model.GameState
import com.monopolytracker.domain.model.SpaceType
import com.monopolytracker.ui.components.PlayerName
import com.monopolytracker.ui.components.rememberMoneyFormatter

/**
 * A large, readable card for one board space. The board cells hold small text,
 * so a tap opens this card with the full name, owner and the rent table.
 */
@Composable
fun SpaceDetailDialog(
    state: GameState,
    spaceId: String,
    onDismiss: () -> Unit,
    onBuy: (Long) -> Unit,
    onAuction: () -> Unit,
    onCollectRent: () -> Unit,
    onGroupHouses: () -> Unit,
    onEdit: () -> Unit
) {
    val space = state.board.space(spaceId) ?: return
    val property = state.property(spaceId)
    val owner = state.player(property.ownerId)
    val group = state.board.group(space.groupId)
    val groupColor = group?.colorHex?.let { runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull() }
    val money = rememberMoneyFormatter(state.board, state.game.digitStyle)
    val symbol = state.board.currency.symbol
    val current = state.currentPlayer

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                if (groupColor != null) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(groupColor)
                    )
                    Spacer(Modifier.height(6.dp))
                }
                Text(
                    state.board.spaceName(space),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold
                )
                group?.let {
                    Text(
                        state.board.groupName(it),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.owner_value, "").trimEnd(':').trim() + ": ",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    if (owner != null) {
                        PlayerName(
                            player = owner,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    } else {
                        Text(
                            stringResource(R.string.unowned),
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
                if (property.mortgaged) {
                    Text(
                        stringResource(R.string.mortgaged),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                when {
                    property.hotel -> Text(stringResource(R.string.hotel), style = MaterialTheme.typography.bodyMedium)
                    property.houses > 0 -> Text(
                        stringResource(R.string.houses_value, property.houses),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                val data = space.property
                if (data != null) {
                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider()
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.price) + ": " + money.format(data.price),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        stringResource(R.string.mortgage_value) + ": " + money.format(data.mortgageValue),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (space.type == SpaceType.PROPERTY) {
                        Text(
                            stringResource(R.string.building_cost) + ": " + money.format(data.buildingCost),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.rent_base) + ": " + money.format(data.baseRent),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        data.rentWithHouses.forEachIndexed { index, rent ->
                            Text(
                                stringResource(R.string.rent_houses, index + 1) + ": " + money.format(rent),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        Text(
                            stringResource(R.string.rent_hotel) + ": " + money.format(data.rentWithHotel),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    if (space.type == SpaceType.RAILWAY) {
                        Spacer(Modifier.height(8.dp))
                        state.board.rules.railwayRents.forEachIndexed { index, rent ->
                            Text(
                                stringResource(R.string.rent_railways, index + 1) + ": " + money.format(rent),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                    if (space.type == SpaceType.UTILITY) {
                        Spacer(Modifier.height(8.dp))
                        state.board.rules.utilityMultipliers.forEachIndexed { index, multiplier ->
                            Text(
                                stringResource(R.string.rent_utilities, index + 1) + ": " +
                                    stringResource(R.string.rent_utility_value, multiplier),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
                if (space.type == SpaceType.TAX && space.taxAmount > 0) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.tax_hint, symbol + space.taxAmount),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (space.type.isPurchasable) {
                    if (property.ownerId == null && current != null) {
                        TextButton(onClick = { onBuy(current.id) }) {
                            Text(stringResource(R.string.action_buy))
                        }
                    }
                    if (property.ownerId == null) {
                        TextButton(onClick = onAuction) {
                            Text(stringResource(R.string.auction_action))
                        }
                    }
                    if (owner != null && current != null && owner.id != current.id) {
                        TextButton(onClick = onCollectRent) {
                            Text(stringResource(R.string.collect_rent))
                        }
                    }
                    if (space.type.isBuildingEligible && space.groupId != null) {
                        TextButton(onClick = onGroupHouses) {
                            Text(stringResource(R.string.group_build_button))
                        }
                    }
                    TextButton(onClick = onEdit) {
                        Text(stringResource(R.string.action_edit))
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        }
    )
}
