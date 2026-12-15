package com.monopolytracker.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.monopolytracker.R

enum class UiMessage {
    GENERIC_ERROR,
    NOTHING_TO_UNDO,
    NO_JAIL_CARD,
    POT_DISABLED,
    POT_EMPTY,
    SAME_PLAYER,
    AMOUNT_REQUIRED,
    NO_ACTIVE_PLAYER,
    PROPERTY_INVALID,
    UNDONE,
    SAVED,
    TRADE_FAILED,
    RENT_RECORDED,
    RENT_BLOCKED_MORTGAGED,
    RENT_BLOCKED_UNOWNED,
    RENT_NEEDS_DICE,
    GROUP_BUILD_FAILED
}

@Composable
fun UiMessage.text(): String = stringResource(
    when (this) {
        UiMessage.GENERIC_ERROR -> R.string.message_generic_error
        UiMessage.NOTHING_TO_UNDO -> R.string.message_nothing_to_undo
        UiMessage.NO_JAIL_CARD -> R.string.message_no_jail_card
        UiMessage.POT_DISABLED -> R.string.message_pot_disabled
        UiMessage.POT_EMPTY -> R.string.message_pot_empty
        UiMessage.SAME_PLAYER -> R.string.message_same_player
        UiMessage.AMOUNT_REQUIRED -> R.string.message_amount_required
        UiMessage.NO_ACTIVE_PLAYER -> R.string.message_no_active_player
        UiMessage.PROPERTY_INVALID -> R.string.message_property_invalid
        UiMessage.UNDONE -> R.string.message_undone
        UiMessage.SAVED -> R.string.message_saved
        UiMessage.TRADE_FAILED -> R.string.message_trade_failed
        UiMessage.RENT_RECORDED -> R.string.message_rent_recorded
        UiMessage.RENT_BLOCKED_MORTGAGED -> R.string.message_rent_mortgaged
        UiMessage.RENT_BLOCKED_UNOWNED -> R.string.message_rent_unowned
        UiMessage.RENT_NEEDS_DICE -> R.string.message_rent_needs_dice
        UiMessage.GROUP_BUILD_FAILED -> R.string.message_group_build_failed
    }
)
