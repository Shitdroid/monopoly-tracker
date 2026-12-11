package com.monopolytracker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.monopolytracker.R
import com.monopolytracker.domain.model.BoardConfig
import com.monopolytracker.domain.model.BoardSpace

@Composable
fun SpaceList(
    board: BoardConfig,
    selectedIndex: Int?,
    onSelect: (BoardSpace) -> Unit,
    modifier: Modifier = Modifier,
    filter: (BoardSpace) -> Boolean = { true }
) {
    var query by remember { mutableStateOf("") }
    val spaces = remember(query, board, filter) {
        board.spaces.sortedBy { it.index }.filter { space ->
            filter(space) && (
                query.isBlank() ||
                    board.spaceName(space).contains(query, ignoreCase = true) ||
                    space.name.bn.contains(query, ignoreCase = true) ||
                    space.type.name.contains(query, ignoreCase = true)
                )
        }
    }
    Column(modifier) {
        SearchField(query, { query = it }, stringResource(R.string.search_board_spaces))
        LazyColumn(Modifier.fillMaxWidth().height(240.dp).padding(top = 4.dp)) {
            items(spaces, key = { it.id }) { space ->
                val isSelected = selectedIndex == space.index
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surface
                        )
                        .clickable { onSelect(space) }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(board.spaceName(space), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            stringResource(R.string.space_type_and_index, space.type.name, space.index),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isSelected) Text(stringResource(R.string.selected), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
