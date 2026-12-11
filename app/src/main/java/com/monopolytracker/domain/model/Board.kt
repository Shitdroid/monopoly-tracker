package com.monopolytracker.domain.model

enum class SpaceType {
    GO, PROPERTY, RAILWAY, UTILITY, TAX, CHANCE, COMMUNITY_CHEST, JAIL, FREE_PARKING, GO_TO_JAIL;

    val isPurchasable: Boolean
        get() = this == PROPERTY || this == RAILWAY || this == UTILITY

    val isBuildingEligible: Boolean
        get() = this == PROPERTY

    companion object {
        fun fromConfig(value: String): SpaceType? = entries.firstOrNull { it.name == value }
    }
}

enum class BoardLanguage {
    EN, BN;

    companion object {
        fun fromCode(code: String?): BoardLanguage = if (code == "bn") BN else EN
    }
}

data class LocalizedText(val en: String, val bn: String) {
    fun resolve(language: BoardLanguage): String =
        if (language == BoardLanguage.BN) bn else en
}

data class BoardCurrency(val code: String, val symbol: String)

data class BoardRules(
    val startingCash: Long,
    val goSalary: Long,
    val jailFine: Long,
    val houseSupply: Int,
    val hotelSupply: Int,
    val railwayRents: List<Long>,
    val utilityMultipliers: List<Int>,
    val mortgageInterestPercent: Int,
    val doubleRentOnMonopoly: Boolean
)

data class BoardProperty(
    val price: Long,
    val mortgageValue: Long,
    val buildingCost: Long,
    val baseRent: Long,
    val rentWithHouses: List<Long>,
    val rentWithHotel: Long
)

data class BoardGroup(
    val id: String,
    val name: LocalizedText,
    val colorHex: String
)

data class BoardSpace(
    val id: String,
    val index: Int,
    val type: SpaceType,
    val name: LocalizedText,
    val groupId: String?,
    val property: BoardProperty?,
    val taxAmount: Long,
    val row: Int,
    val column: Int
)

data class BoardConfig(
    val schemaVersion: Int,
    val boardId: String,
    val dataVersion: Int,
    val primaryLanguage: BoardLanguage,
    val verified: Boolean,
    val displayName: LocalizedText,
    val currency: BoardCurrency,
    val rules: BoardRules,
    val groups: List<BoardGroup>,
    val spaces: List<BoardSpace>
) {
    private val spacesById: Map<String, BoardSpace> = spaces.associateBy { it.id }
    private val spacesByIndex: Map<Int, BoardSpace> = spaces.associateBy { it.index }
    private val groupsById: Map<String, BoardGroup> = groups.associateBy { it.id }

    fun space(id: String): BoardSpace? = spacesById[id]

    fun spaceAt(index: Int): BoardSpace? = spacesByIndex[index]

    fun group(id: String?): BoardGroup? = id?.let { groupsById[it] }

    fun spacesOfGroup(groupId: String): List<BoardSpace> =
        spaces.filter { it.groupId == groupId }.sortedBy { it.index }

    fun purchasableSpaces(): List<BoardSpace> =
        spaces.filter { it.type.isPurchasable }.sortedBy { it.index }

    fun groupsWithMembers(): List<Pair<BoardGroup, List<BoardSpace>>> =
        groups.map { group -> group to spacesOfGroup(group.id) }.filter { it.second.isNotEmpty() }

    fun spaceName(space: BoardSpace): String = space.name.resolve(primaryLanguage)

    fun groupName(group: BoardGroup): String = group.name.resolve(primaryLanguage)
}
