package com.monopolytracker.data.board

import com.monopolytracker.domain.model.BoardConfig
import com.monopolytracker.domain.model.BoardSpace
import com.monopolytracker.domain.model.SpaceType

object BoardConfigValidator {

    const val SUPPORTED_SCHEMA_VERSION = 1
    const val DEFAULT_SPACE_COUNT = 40

    fun validate(board: BoardConfig) {
        val problems = mutableListOf<String>()

        if (board.schemaVersion != SUPPORTED_SCHEMA_VERSION) {
            problems += "Unsupported schema version ${board.schemaVersion}, expected $SUPPORTED_SCHEMA_VERSION"
        }
        if (board.boardId.isBlank()) problems += "Board id is empty"
        if (board.dataVersion < 1) problems += "Board data version must be at least 1"
        if (board.displayName.en.isBlank() || board.displayName.bn.isBlank()) {
            problems += "Board display name must be filled in both languages"
        }
        if (board.currency.symbol.isBlank()) problems += "Currency symbol is empty"
        if (board.rules.railwayRents.isEmpty()) problems += "Railway rent table is empty"
        if (board.rules.utilityMultipliers.isEmpty()) problems += "Utility multiplier table is empty"

        if (board.spaces.size != DEFAULT_SPACE_COUNT) {
            problems += "Board must have $DEFAULT_SPACE_COUNT spaces, found ${board.spaces.size}"
        }
        val expectedIndices = (0 until DEFAULT_SPACE_COUNT).toSet()
        val indices = board.spaces.map { it.index }.toSet()
        if (indices != expectedIndices) {
            problems += "Space indices must run from 0 to ${DEFAULT_SPACE_COUNT - 1} without gaps"
        }
        if (board.spaces.map { it.id }.toSet().size != board.spaces.size) {
            problems += "Space ids are not unique"
        }
        if (board.spaces.map { it.index }.toSet().size != board.spaces.size) {
            problems += "Space indices are not unique"
        }
        if (board.spaces.map { it.row to it.column }.toSet().size != board.spaces.size) {
            problems += "Space grid positions are not unique"
        }
        board.spaces.forEach { space ->
            problems += spaceProblems(board, space)
        }

        if (problems.isNotEmpty()) {
            throw BoardConfigException(
                "Board ${board.boardId} is invalid:\n" + problems.joinToString("\n") { "- $it" }
            )
        }
    }

    private fun spaceProblems(board: BoardConfig, space: BoardSpace): List<String> {
        val problems = mutableListOf<String>()
        val label = "${space.id} (index ${space.index})"
        if (space.id.isBlank()) problems += "Space at index ${space.index} has an empty id"
        if (space.name.en.isBlank() || space.name.bn.isBlank()) {
            problems += "Space $label needs a name in both languages"
        }
        if (space.row !in 0..10 || space.column !in 0..10) {
            problems += "Space $label has a grid position outside the 11x11 board"
        }
        when (space.type) {
            SpaceType.PROPERTY -> {
                if (space.property == null) problems += "Property $label has no price data"
                if (space.groupId == null) problems += "Property $label has no colour group"
                if (space.groupId != null && board.group(space.groupId) == null) {
                    problems += "Property $label references missing group '${space.groupId}'"
                }
                val property = space.property
                if (property != null) {
                    if (property.price <= 0) problems += "Property $label has a price of zero"
                    if (property.mortgageValue <= 0) problems += "Property $label has a mortgage value of zero"
                    if (property.buildingCost <= 0) problems += "Property $label has a building cost of zero"
                    if (property.rentWithHouses.size != 4) {
                        problems += "Property $label must have four house rent steps"
                    }
                    if (property.rentWithHotel <= 0) problems += "Property $label has no hotel rent"
                }
            }

            SpaceType.RAILWAY, SpaceType.UTILITY -> {
                if (space.property == null) problems += "${space.type} $label has no price data"
                if (space.groupId != null) problems += "${space.type} $label must not belong to a colour group"
            }

            SpaceType.TAX -> {
                if (space.taxAmount <= 0) problems += "Tax space $label has no amount"
            }

            else -> {
                if (space.property != null) problems += "Space $label is not purchasable but has price data"
            }
        }
        return problems
    }
}
