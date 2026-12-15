package com.monopolytracker.data.repository

import com.monopolytracker.domain.model.BoardConfig
import com.monopolytracker.domain.model.GameEventType
import com.monopolytracker.domain.model.GameStatus
import com.monopolytracker.domain.model.SpaceType
import com.monopolytracker.domain.model.TransactionType

/**
 * Checks an imported game file against the board and the game rules.
 *
 * The import keeps every entry that is valid and repairs what it can. Each change or dropped
 * entry is added to [issues], so the user sees a report after the import.
 */
internal object GameImportValidator {

    fun validate(
        raw: GameArchive,
        board: BoardConfig,
        issues: MutableList<ImportIssue>
    ): GameArchive {
        val startIndex = board.spaces.firstOrNull { it.type == SpaceType.GO }?.index ?: 0

        val seenSeats = mutableSetOf<Int>()
        val players = raw.players
            .filter { player ->
                if (seenSeats.add(player.seatIndex)) true
                else {
                    issues += ImportIssue(ImportIssueCode.DUPLICATE_SEAT, player.seatIndex.toString())
                    false
                }
            }
            .map { player ->
                var fixed = player
                if (board.spaceAt(player.position) == null) {
                    fixed = fixed.copy(position = startIndex)
                    issues += ImportIssue(ImportIssueCode.INVALID_POSITION, player.name)
                }
                if (player.jailTurns < 0 || player.jailCards < 0) {
                    fixed = fixed.copy(
                        jailTurns = player.jailTurns.coerceAtLeast(0),
                        jailCards = player.jailCards.coerceAtLeast(0)
                    )
                }
                fixed
            }
        val seats = players.map { it.seatIndex }.toSet()

        val archivedBySpace = mutableMapOf<String, ArchiveProperty>()
        raw.properties.forEach { property ->
            val space = board.space(property.spaceId)
            if (space == null || !space.type.isPurchasable) {
                issues += ImportIssue(ImportIssueCode.UNKNOWN_SPACE, property.spaceId)
                return@forEach
            }
            if (archivedBySpace.containsKey(property.spaceId)) {
                issues += ImportIssue(ImportIssueCode.DUPLICATE_PROPERTY, board.spaceName(space))
                return@forEach
            }
            archivedBySpace[property.spaceId] = property
        }

        val cleaned = mutableMapOf<String, ArchiveProperty>()
        board.purchasableSpaces().forEach { space ->
            val saved = archivedBySpace[space.id] ?: return@forEach
            val name = board.spaceName(space)
            var ownerSeat = saved.ownerSeat
            if (ownerSeat != null && ownerSeat !in seats) {
                issues += ImportIssue(ImportIssueCode.UNKNOWN_OWNER, name)
                ownerSeat = null
            }
            var mortgaged = saved.mortgaged
            var houses = saved.houses
            var hotel = saved.hotel

            if (!space.type.isBuildingEligible) {
                if (houses != 0 || hotel) {
                    issues += ImportIssue(ImportIssueCode.BUILDINGS_NOT_ALLOWED, name)
                    houses = 0
                    hotel = false
                }
            } else {
                if (hotel && houses != 0) {
                    issues += ImportIssue(ImportIssueCode.INVALID_BUILDINGS, name)
                    houses = 0
                }
                if (!hotel && (houses < 0 || houses > 4)) {
                    issues += ImportIssue(ImportIssueCode.INVALID_BUILDINGS, name)
                    houses = houses.coerceIn(0, 4)
                }
            }

            if (ownerSeat == null) {
                if (mortgaged) {
                    issues += ImportIssue(ImportIssueCode.MORTGAGED_WITHOUT_OWNER, name)
                    mortgaged = false
                }
                if (houses > 0 || hotel) {
                    issues += ImportIssue(ImportIssueCode.BUILDINGS_WITHOUT_OWNER, name)
                    houses = 0
                    hotel = false
                }
            }
            if (mortgaged && (houses > 0 || hotel)) {
                issues += ImportIssue(ImportIssueCode.MORTGAGED_WITH_BUILDINGS, name)
                houses = 0
                hotel = false
            }

            cleaned[space.id] = ArchiveProperty(
                spaceId = space.id,
                ownerSeat = ownerSeat,
                mortgaged = mortgaged,
                houses = houses,
                hotel = hotel
            )
        }

        // Buildings need the full colour group in one hand.
        board.purchasableSpaces().forEach { space ->
            val state = cleaned[space.id] ?: return@forEach
            if (!space.type.isBuildingEligible || !state.hasBuildings || space.groupId == null) return@forEach
            val owner = state.ownerSeat
            val ownsGroup = owner != null && board.spacesOfGroup(space.groupId).all { member ->
                val memberState = cleaned[member.id]
                memberState?.ownerSeat == owner
            }
            if (!ownsGroup) {
                issues += ImportIssue(ImportIssueCode.BUILDINGS_WITHOUT_MONOPOLY, board.spaceName(space))
                cleaned[space.id] = state.copy(houses = 0, hotel = false)
            }
        }

        val debts = raw.debts.filter { debt ->
            val creditor = debt.creditorSeat
            val debtor = debt.debtorSeat
            val valid = creditor != null && debtor != null &&
                creditor in seats && debtor in seats &&
                creditor != debtor && debt.amount > 0
            if (!valid) issues += ImportIssue(ImportIssueCode.INVALID_DEBT)
            valid
        }

        val transactions = raw.transactions.mapNotNull { item ->
            val typeValid = TransactionType.entries.any { it.name == item.type }
            if (!typeValid || item.amount <= 0) {
                issues += ImportIssue(ImportIssueCode.INVALID_TRANSACTION, item.type)
                return@mapNotNull null
            }
            var fromSeat = item.fromSeat
            var toSeat = item.toSeat
            if (fromSeat != null && fromSeat !in seats) {
                fromSeat = null
                issues += ImportIssue(ImportIssueCode.INVALID_TRANSACTION, item.type)
            }
            if (toSeat != null && toSeat !in seats) {
                toSeat = null
                issues += ImportIssue(ImportIssueCode.INVALID_TRANSACTION, item.type)
            }
            item.copy(fromSeat = fromSeat, toSeat = toSeat)
        }

        val events = raw.events.mapNotNull { item ->
            val typeValid = GameEventType.entries.any { it.name == item.type }
            if (!typeValid) {
                issues += ImportIssue(ImportIssueCode.INVALID_EVENT, item.type)
                return@mapNotNull null
            }
            var playerSeat = item.playerSeat
            if (playerSeat != null && playerSeat !in seats) {
                playerSeat = null
                issues += ImportIssue(ImportIssueCode.INVALID_EVENT, item.type)
            }
            item.copy(playerSeat = playerSeat)
        }

        val status = if (GameStatus.entries.any { it.name == raw.status }) {
            raw.status
        } else {
            issues += ImportIssue(ImportIssueCode.INVALID_GAME_FIELD, "status")
            GameStatus.ACTIVE.name
        }
        var gameFieldsFixed = false
        val turnNumber = if (raw.turnNumber < 1) {
            gameFieldsFixed = true
            1
        } else raw.turnNumber
        val housesInBank = if (raw.housesInBank < 0) {
            gameFieldsFixed = true
            0
        } else raw.housesInBank
        val hotelsInBank = if (raw.hotelsInBank < 0) {
            gameFieldsFixed = true
            0
        } else raw.hotelsInBank
        val freeParkingPot = if (raw.freeParkingPot < 0) {
            gameFieldsFixed = true
            0L
        } else raw.freeParkingPot
        if (gameFieldsFixed) {
            issues += ImportIssue(ImportIssueCode.INVALID_GAME_FIELD, "game")
        }

        return raw.copy(
            status = status,
            turnNumber = turnNumber,
            housesInBank = housesInBank,
            hotelsInBank = hotelsInBank,
            freeParkingPot = freeParkingPot,
            players = players,
            properties = board.purchasableSpaces().mapNotNull { cleaned[it.id] },
            debts = debts,
            transactions = transactions,
            events = events
        )
    }
}

private val ArchiveProperty.hasBuildings: Boolean
    get() = houses > 0 || hotel
