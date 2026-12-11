package com.monopolytracker.data.board

import android.content.res.AssetManager
import com.monopolytracker.domain.model.BoardConfig
import com.monopolytracker.domain.model.BoardCurrency
import com.monopolytracker.domain.model.BoardGroup
import com.monopolytracker.domain.model.BoardLanguage
import com.monopolytracker.domain.model.BoardProperty
import com.monopolytracker.domain.model.BoardRules
import com.monopolytracker.domain.model.BoardSpace
import com.monopolytracker.domain.model.LocalizedText
import com.monopolytracker.domain.model.SpaceType
import org.json.JSONObject

class BoardConfigException(message: String) : Exception(message)

class BoardJsonLoader(private val assets: AssetManager) {

    fun boardIds(): List<String> {
        val files = assets.list(BOARD_DIRECTORY) ?: return emptyList()
        return files.filter { it.endsWith(".json") }.map { it.removeSuffix(".json") }.sorted()
    }

    fun load(boardId: String): BoardConfig {
        val raw = runCatching {
            assets.open("$BOARD_DIRECTORY/$boardId.json").bufferedReader().use { it.readText() }
        }.getOrElse { error ->
            throw BoardConfigException("Cannot read board asset $boardId: ${error.message}")
        }
        val json = runCatching { JSONObject(raw) }
            .getOrElse { error -> throw BoardConfigException("Board $boardId is not valid JSON: ${error.message}") }
        val board = try {
            parse(json)
        } catch (error: BoardConfigException) {
            throw error
        } catch (error: Exception) {
            throw BoardConfigException("Board $boardId has a malformed field: ${error.message}")
        }
        BoardConfigValidator.validate(board)
        return board
    }

    private fun parse(json: JSONObject): BoardConfig {
        val rulesJson = json.getJSONObject("rules")
        val currencyJson = json.getJSONObject("currency")

        val rules = BoardRules(
            startingCash = rulesJson.getLong("startingCash"),
            goSalary = rulesJson.getLong("goSalary"),
            jailFine = rulesJson.getLong("jailFine"),
            houseSupply = rulesJson.getInt("houseSupply"),
            hotelSupply = rulesJson.getInt("hotelSupply"),
            railwayRents = rulesJson.getJSONArray("railwayRents").toLongList(),
            utilityMultipliers = rulesJson.getJSONArray("utilityMultipliers").toIntList(),
            mortgageInterestPercent = rulesJson.optInt("mortgageInterestPercent", 10),
            doubleRentOnMonopoly = rulesJson.optBoolean("doubleRentOnMonopoly", true)
        )

        val groupsJson = json.getJSONArray("groups")
        val groups = (0 until groupsJson.length()).map { index ->
            val groupJson = groupsJson.getJSONObject(index)
            BoardGroup(
                id = groupJson.getString("id"),
                name = groupJson.localized("name"),
                colorHex = groupJson.getString("color")
            )
        }

        val spacesJson = json.getJSONArray("spaces")
        val spaces = (0 until spacesJson.length()).map { index ->
            val spaceJson = spacesJson.getJSONObject(index)
            val typeName = spaceJson.getString("type")
            val type = SpaceType.fromConfig(typeName)
                ?: throw BoardConfigException("Unknown space type '$typeName' at index $index")
            val grid = spaceJson.getJSONObject("grid")
            val propertyJson = spaceJson.optJSONObject("property")
            BoardSpace(
                id = spaceJson.getString("id"),
                index = spaceJson.getInt("index"),
                type = type,
                name = spaceJson.localized("name"),
                groupId = spaceJson.optString("group").takeIf { it.isNotEmpty() },
                property = propertyJson?.let { parseProperty(it) },
                taxAmount = spaceJson.optLong("amount", 0L),
                row = grid.getInt("row"),
                column = grid.getInt("column")
            )
        }

        return BoardConfig(
            schemaVersion = json.getInt("schemaVersion"),
            boardId = json.getString("boardId"),
            dataVersion = json.getInt("dataVersion"),
            primaryLanguage = BoardLanguage.fromCode(json.optString("primaryLanguage")),
            verified = json.optBoolean("verified", false),
            displayName = json.localized("displayNames"),
            currency = BoardCurrency(
                code = currencyJson.getString("code"),
                symbol = currencyJson.getString("symbol")
            ),
            rules = rules,
            groups = groups,
            spaces = spaces
        )
    }

    private fun parseProperty(json: JSONObject): BoardProperty = BoardProperty(
        price = json.getLong("price"),
        mortgageValue = json.getLong("mortgageValue"),
        buildingCost = json.getLong("buildingCost"),
        baseRent = json.getLong("baseRent"),
        rentWithHouses = json.getJSONArray("rentWithHouses").toLongList(),
        rentWithHotel = json.getLong("rentWithHotel")
    )

    private fun JSONObject.localized(key: String): LocalizedText {
        val value = getJSONObject(key)
        return LocalizedText(
            en = value.optString("en"),
            bn = value.optString("bn")
        )
    }

    companion object {
        private const val BOARD_DIRECTORY = "boards"
    }
}

private fun org.json.JSONArray.toLongList(): List<Long> = (0 until length()).map { getLong(it) }

private fun org.json.JSONArray.toIntList(): List<Int> = (0 until length()).map { getInt(it) }
