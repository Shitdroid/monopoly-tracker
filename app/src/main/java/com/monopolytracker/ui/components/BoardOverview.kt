package com.monopolytracker.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.monopolytracker.domain.model.BoardConfig
import com.monopolytracker.domain.model.BoardLanguage
import com.monopolytracker.domain.model.BoardSpace
import com.monopolytracker.domain.model.GameState
import com.monopolytracker.domain.model.Player
import com.monopolytracker.domain.model.PropertyState

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BoardOverview(
    board: BoardConfig,
    state: GameState,
    onSpaceClick: (BoardSpace) -> Unit,
    modifier: Modifier = Modifier,
    onSpaceLongClick: (BoardSpace) -> Unit = {}
) {
    val spacesByCell = remember(board) { board.spaces.associateBy { it.row to it.column } }
    val playersBySpace = remember(state.players) {
        state.players.filter { !it.bankrupt }.groupBy { it.position }
    }

    Column(
        modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(BoardCornerRadius))
            .background(Color(0xFFDCEFE2))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(BoardCornerRadius))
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
                                onClick = { onSpaceClick(space) },
                                onLongClick = { onSpaceLongClick(space) }
                            )
                        } else if (row in 1..9 && column in 1..9) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .background(Color(0xFFEAF6EE), RoundedCornerShape(CellCornerRadius))
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BoardCell(
    space: BoardSpace,
    board: BoardConfig,
    propertyState: PropertyState,
    owner: Player?,
    players: List<Player>,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val groupColor = board.group(space.groupId)?.colorHex?.let { Color(android.graphics.Color.parseColor(it)) }
    val isCorner = space.row == 0 || space.row == 10 || space.column == 0 || space.column == 10
    Box(
        Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(CellCornerRadius))
            .background(if (isCorner) Color(0xFFF6EEDD) else Color.White)
            .border(0.5.dp, Color(0xFF9A9488), RoundedCornerShape(CellCornerRadius))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Column(Modifier.fillMaxSize()) {
            // The bar height is reserved in every cell, so all labels start at the same level.
            Box(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(ColourBarHeight)
                    .background(groupColor ?: Color.Transparent)
            )
            Text(
                label(space, board),
                style = MaterialTheme.typography.labelSmall,
                fontSize = 7.sp,
                lineHeight = 8.sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 1.dp),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        if (owner != null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .border(1.5.dp, owner.token.color(), RoundedCornerShape(CellCornerRadius))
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

private val CellCornerRadius = 2.dp
private val BoardCornerRadius = CellCornerRadius
private const val ColourBarHeight = 0.24f

private fun label(space: BoardSpace, board: BoardConfig): String =
    if (board.primaryLanguage == BoardLanguage.BN) space.name.bn else space.name.en
