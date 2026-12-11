package com.monopolytracker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.monopolytracker.domain.model.BoardConfig
import com.monopolytracker.domain.model.BoardSpace
import com.monopolytracker.domain.model.GameState
import com.monopolytracker.domain.model.Player
import com.monopolytracker.domain.model.PropertyState
import com.monopolytracker.domain.model.SpaceType

@Composable
fun BoardOverview(
    board: BoardConfig,
    state: GameState,
    onSpaceClick: (BoardSpace) -> Unit,
    modifier: Modifier = Modifier
) {
    val spacesByCell = remember(board) { board.spaces.associateBy { it.row to it.column } }
    val playersBySpace = remember(state.players) {
        state.players.filter { !it.bankrupt }.groupBy { it.position }
    }

    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        scale = (scale * zoomChange).coerceIn(1f, 3f)
        offset = if (scale <= 1f) androidx.compose.ui.geometry.Offset.Zero else offset + panChange
    }

    Column(
        modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y)
            .transformable(state = transformState)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFFDCEFE2))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
            .padding(2.dp)
    ) {
        for (row in 0..10) {
            Row(Modifier.weight(1f).fillMaxWidth()) {
                for (column in 0..10) {
                    Box(Modifier.weight(1f).fillMaxHeight().padding(1.dp)) {
                        val space = spacesByCell[row to column]
                        if (space != null) {
                            BoardCell(
                                space = space,
                                board = board,
                                propertyState = state.property(space.id),
                                owner = state.ownerOf(space.id),
                                players = playersBySpace[space.index].orEmpty(),
                                onClick = { onSpaceClick(space) }
                            )
                        } else if (row in 1..9 && column in 1..9) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .background(Color(0xFFEAF6EE), RoundedCornerShape(2.dp))
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BoardCell(
    space: BoardSpace,
    board: BoardConfig,
    propertyState: PropertyState,
    owner: Player?,
    players: List<Player>,
    onClick: () -> Unit
) {
    val groupColor = board.group(space.groupId)?.colorHex?.let { Color(android.graphics.Color.parseColor(it)) }
    val isCorner = space.row == 0 || space.row == 10 || space.column == 0 || space.column == 10
    Box(
        Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(2.dp))
            .background(if (isCorner) Color(0xFFF6EEDD) else Color.White)
            .border(0.5.dp, Color(0xFF9A9488), RoundedCornerShape(2.dp))
            .clickable(onClick = onClick)
    ) {
        if (groupColor != null) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.32f)
                    .background(groupColor)
            )
        }
        Column(
            Modifier.fillMaxSize().padding(1.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                label(space, board),
                style = MaterialTheme.typography.labelSmall,
                fontSize = 7.sp,
                maxLines = 1,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        if (owner != null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .border(1.5.dp, owner.token.color(), RoundedCornerShape(2.dp))
            )
        }
        Row(
            Modifier.align(Alignment.BottomEnd).padding(1.dp),
            horizontalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            if (propertyState.mortgaged) {
                Text("M", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
            }
            if (propertyState.hotel) {
                Text("H", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            } else if (propertyState.houses > 0) {
                Text(
                    propertyState.houses.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            players.take(3).forEach { player ->
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(player.token.color())
                )
            }
        }
    }
}

private fun label(space: BoardSpace, board: BoardConfig): String {
    val useBangla = board.primaryLanguage == com.monopolytracker.domain.model.BoardLanguage.BN
    val text = if (useBangla) space.name.bn else space.name.en
    return when (space.type) {
        SpaceType.GO -> if (useBangla) "GO" else "GO"
        SpaceType.JAIL -> if (useBangla) "জেল" else "JAIL"
        SpaceType.FREE_PARKING -> if (useBangla) "বি" else "P"
        SpaceType.GO_TO_JAIL -> if (useBangla) "!জ" else "!J"
        SpaceType.CHANCE -> "?"
        SpaceType.COMMUNITY_CHEST -> if (useBangla) "ভ" else "CC"
        SpaceType.TAX -> if (useBangla) "কর" else "TAX"
        else -> if (text.length > 6) text.take(4) else text
    }
}
