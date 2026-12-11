package com.monopolytracker.data.repository

import com.monopolytracker.data.local.DebtEntity
import com.monopolytracker.data.local.GameEntity
import com.monopolytracker.data.local.PlayerEntity
import com.monopolytracker.data.local.PropertyStateEntity
import org.json.JSONArray
import org.json.JSONObject

internal data class GameSnapshot(
    val currentPlayerId: Long?,
    val freeParkingPot: Long,
    val turnNumber: Int,
    val status: String,
    val housesInBank: Int,
    val hotelsInBank: Int,
    val players: List<PlayerEntity>,
    val properties: List<PropertyStateEntity>,
    val debts: List<DebtEntity>
)

internal object SnapshotCodec {

    fun encode(
        game: GameEntity,
        players: List<PlayerEntity>,
        properties: List<PropertyStateEntity>,
        debts: List<DebtEntity>
    ): String {
        val playersJson = JSONArray()
        players.forEach { player ->
            playersJson.put(
                JSONObject().apply {
                    put("id", player.id)
                    put("gameId", player.gameId)
                    put("seatIndex", player.seatIndex)
                    put("name", player.name)
                    put("tokenColor", player.tokenColor)
                    put("cash", player.cash)
                    put("position", player.position)
                    put("inJail", player.inJail)
                    put("jailTurns", player.jailTurns)
                    put("jailCards", player.jailCards)
                    put("bankrupt", player.bankrupt)
                }
            )
        }
        val propertiesJson = JSONArray()
        properties.forEach { property ->
            propertiesJson.put(
                JSONObject().apply {
                    put("id", property.id)
                    put("gameId", property.gameId)
                    put("spaceId", property.spaceId)
                    put("ownerId", property.ownerId ?: JSONObject.NULL)
                    put("mortgaged", property.mortgaged)
                    put("houses", property.houses)
                    put("hotel", property.hotel)
                }
            )
        }
        val debtsJson = JSONArray()
        debts.forEach { debt ->
            debtsJson.put(
                JSONObject().apply {
                    put("id", debt.id)
                    put("gameId", debt.gameId)
                    put("creditorId", debt.creditorId)
                    put("debtorId", debt.debtorId)
                    put("amount", debt.amount)
                    put("createdAt", debt.createdAt)
                }
            )
        }
        return JSONObject().apply {
            put("currentPlayerId", game.currentPlayerId ?: JSONObject.NULL)
            put("freeParkingPot", game.freeParkingPot)
            put("turnNumber", game.turnNumber)
            put("status", game.status)
            put("housesInBank", game.housesInBank)
            put("hotelsInBank", game.hotelsInBank)
            put("players", playersJson)
            put("properties", propertiesJson)
            put("debts", debtsJson)
        }.toString()
    }

    fun decode(json: String): GameSnapshot {
        val root = JSONObject(json)
        val playersJson = root.getJSONArray("players")
        val players = (0 until playersJson.length()).map { index ->
            val item = playersJson.getJSONObject(index)
            PlayerEntity(
                id = item.getLong("id"),
                gameId = item.getLong("gameId"),
                seatIndex = item.getInt("seatIndex"),
                name = item.getString("name"),
                tokenColor = item.getString("tokenColor"),
                cash = item.getLong("cash"),
                position = item.getInt("position"),
                inJail = item.getBoolean("inJail"),
                jailTurns = item.getInt("jailTurns"),
                jailCards = item.getInt("jailCards"),
                bankrupt = item.getBoolean("bankrupt")
            )
        }
        val propertiesJson = root.getJSONArray("properties")
        val properties = (0 until propertiesJson.length()).map { index ->
            val item = propertiesJson.getJSONObject(index)
            PropertyStateEntity(
                id = item.getLong("id"),
                gameId = item.getLong("gameId"),
                spaceId = item.getString("spaceId"),
                ownerId = if (item.isNull("ownerId")) null else item.getLong("ownerId"),
                mortgaged = item.getBoolean("mortgaged"),
                houses = item.getInt("houses"),
                hotel = item.getBoolean("hotel")
            )
        }
        val debtsJson = root.optJSONArray("debts")
        val debts = if (debtsJson == null) emptyList() else {
            (0 until debtsJson.length()).map { index ->
                val item = debtsJson.getJSONObject(index)
                DebtEntity(
                    id = item.getLong("id"),
                    gameId = item.getLong("gameId"),
                    creditorId = item.getLong("creditorId"),
                    debtorId = item.getLong("debtorId"),
                    amount = item.getLong("amount"),
                    createdAt = item.getLong("createdAt")
                )
            }
        }
        return GameSnapshot(
            currentPlayerId = if (root.isNull("currentPlayerId")) null else root.getLong("currentPlayerId"),
            freeParkingPot = root.getLong("freeParkingPot"),
            turnNumber = root.getInt("turnNumber"),
            status = root.getString("status"),
            housesInBank = root.getInt("housesInBank"),
            hotelsInBank = root.getInt("hotelsInBank"),
            players = players,
            properties = properties,
            debts = debts
        )
    }
}
