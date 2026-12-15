package com.monopolytracker.ui.game

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.monopolytracker.R
import com.monopolytracker.domain.model.GameState
import com.monopolytracker.domain.rules.BuildDirection
import com.monopolytracker.domain.rules.GroupBuildBlockReason
import com.monopolytracker.domain.rules.GroupBuildCalculator
import com.monopolytracker.ui.components.GroupSwatch
import com.monopolytracker.ui.components.rememberMoneyFormatter

private const val MAX_STEPS = 40

/**
 * Buys or sells houses for a whole colour group. The app adds or removes one building at a
 * time on the location with the fewest or most houses, so the split stays even and a fifth
 * house becomes a hotel.
 */
@Composable
fun BuildGroupDialog(
    state: GameState,
    initialGroupId: String?,
    onDismiss: () -> Unit,
    onConfirm: (groupId: String, direction: BuildDirection, count: Int, recordMoney: Boolean) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val groups = remember(state.board) {
        state.board.groupsWithMembers().filter { (_, spaces) -> spaces.any { it.type.isBuildingEligible } }
    }
    var groupId by remember(initialGroupId) {
        mutableStateOf(
            initialGroupId?.takeIf { id -> groups.any { it.first.id == id } }
                ?: groups.firstOrNull()?.first?.id
        )
    }
    var direction by remember { mutableStateOf(BuildDirection.BUY) }
    var count by remember { mutableStateOf(1) }
    var recordMoney by remember { mutableStateOf(true) }
    val money = rememberMoneyFormatter(state.board, state.game.digitStyle)
    val properties = state.properties.values
    val group = state.board.group(groupId)
    val spaces = groupId?.let { GroupBuildCalculator.spaces(state.board, it) }.orEmpty()

    fun planFor(stepCount: Int) = groupId?.let { id ->
        GroupBuildCalculator.plan(
            board = state.board,
            groupId = id,
            properties = properties,
            direction = direction,
            count = stepCount,
            houseSaleFullPrice = state.game.houseSaleFullPrice,
            gameId = state.game.id
        )
    }

    val maxCount = groupId?.let { id ->
        GroupBuildCalculator.plan(
            board = state.board,
            groupId = id,
            properties = properties,
            direction = direction,
            count = MAX_STEPS,
            houseSaleFullPrice = state.game.houseSaleFullPrice,
            gameId = state.game.id
        ).steps
    } ?: 0
    val safeCount = count.coerceIn(1, maxOf(1, maxCount))
    val plan = planFor(safeCount)
    val owner = plan?.ownerId?.let { state.player(it) }
    val blockedReason = plan?.blockedReason
    val blocked = blockedReason != null && blockedReason != GroupBuildBlockReason.NOTHING_CHANGED
    val showZero = plan != null && !blocked && plan.steps == 0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.group_build_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (groups.isEmpty() || group == null) {
                    Text(stringResource(R.string.group_build_empty))
                    return@Column
                }
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    groups.forEach { (candidate, _) ->
                        FilterChip(
                            selected = groupId == candidate.id,
                            onClick = {
                                groupId = candidate.id
                                count = 1
                            },
                            label = { Text(state.board.groupName(candidate)) },
                            leadingIcon = { GroupSwatch(candidate.colorHex) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = direction == BuildDirection.BUY,
                        onClick = {
                            direction = BuildDirection.BUY
                            count = 1
                        },
                        label = { Text(stringResource(R.string.group_buy)) }
                    )
                    FilterChip(
                        selected = direction == BuildDirection.SELL,
                        onClick = {
                            direction = BuildDirection.SELL
                            count = 1
                        },
                        label = { Text(stringResource(R.string.group_sell)) }
                    )
                }
                Spacer(Modifier.height(8.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (owner != null) {
                        Text(
                            owner.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    if (plan != null && !blocked) {
                        OutlinedButton(
                            onClick = { if (safeCount > 1) count = safeCount - 1 },
                            enabled = safeCount > 1
                        ) { Text("−") }
                        Text(
                            "  ${plan.steps}  ",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        OutlinedButton(
                            onClick = { if (safeCount < maxCount) count = safeCount + 1 },
                            enabled = safeCount < maxCount
                        ) { Text("+") }
                    }
                }

                if (blocked) {
                    Spacer(Modifier.height(8.dp))
                    val message = when (blockedReason) {
                        GroupBuildBlockReason.NOT_OWNED -> stringResource(R.string.group_build_not_owned)
                        GroupBuildBlockReason.MORTGAGED -> stringResource(R.string.group_build_mortgaged)
                        GroupBuildBlockReason.FULL -> stringResource(R.string.group_build_full)
                        GroupBuildBlockReason.NONE_LEFT -> stringResource(R.string.group_build_none)
                        else -> stringResource(R.string.group_build_failed_hint)
                    }
                    Text(
                        message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (plan != null && owner != null) {
                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider()
                    Spacer(Modifier.height(6.dp))
                    spaces.forEach { space ->
                        val before = state.property(space.id)
                        val after = plan.changes[space.id] ?: before
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                state.board.spaceName(space),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                buildingLabel(before),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (before.houses != after.houses || before.hotel != after.hotel) {
                                Text(
                                    "  →  ",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    buildingLabel(after),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    if (!blocked && plan.steps > 0) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (direction == BuildDirection.BUY) {
                                stringResource(R.string.group_buy_total, money.format(plan.totalMoney))
                            } else {
                                stringResource(R.string.group_sell_total, money.format(plan.totalMoney))
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (direction == BuildDirection.BUY && owner.cash < plan.totalMoney) {
                            Text(
                                stringResource(R.string.negative_cash_hint, money.format(plan.totalMoney - owner.cash)),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            stringResource(R.string.record_money_for_change),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(checked = recordMoney, onCheckedChange = { recordMoney = it })
                    }
                }
                if (showZero) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.group_build_failed_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            val id = groupId
            val currentPlan = plan
            TextButton(
                onClick = {
                    if (id != null && currentPlan != null && currentPlan.isValid) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onConfirm(id, direction, currentPlan.steps, recordMoney)
                    }
                },
                enabled = id != null && plan != null && plan.isValid && owner != null
            ) {
                if (plan != null && plan.isValid) {
                    Text(
                        if (direction == BuildDirection.BUY) {
                            stringResource(R.string.group_buy_confirm, plan.steps)
                        } else {
                            stringResource(R.string.group_sell_confirm, plan.steps)
                        }
                    )
                } else {
                    Text(stringResource(R.string.action_confirm))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

@Composable
private fun buildingLabel(property: com.monopolytracker.domain.model.PropertyState): String =
    when {
        property.hotel -> stringResource(R.string.hotel)
        property.houses > 0 -> stringResource(R.string.houses_value, property.houses)
        else -> stringResource(R.string.group_no_building)
    }
