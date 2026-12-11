package com.monopolytracker.data.board

import android.content.res.AssetManager
import com.monopolytracker.domain.model.BoardConfig
import com.monopolytracker.domain.model.BoardLanguage

data class BoardEdition(
    val boardId: String,
    val displayName: String,
    val secondaryName: String,
    val language: BoardLanguage,
    val verified: Boolean,
    val error: String? = null
)

class BoardRepository(private val assets: AssetManager) {

    private val loader = BoardJsonLoader(assets)
    private val cache = mutableMapOf<String, BoardConfig>()

    val boardIds: List<String> by lazy { loader.boardIds() }

    fun load(boardId: String): BoardConfig =
        cache.getOrPut(boardId) { loader.load(boardId) }

    fun loadOrNull(boardId: String): BoardConfig? = runCatching { load(boardId) }.getOrNull()

    fun editions(): List<BoardEdition> = boardIds.map { boardId ->
        runCatching { load(boardId) }.fold(
            onSuccess = { board ->
                BoardEdition(
                    boardId = board.boardId,
                    displayName = board.displayName.resolve(board.primaryLanguage),
                    secondaryName = board.displayName.resolve(
                        if (board.primaryLanguage == BoardLanguage.BN) BoardLanguage.EN else BoardLanguage.BN
                    ),
                    language = board.primaryLanguage,
                    verified = board.verified
                )
            },
            onFailure = { error ->
                BoardEdition(
                    boardId = boardId,
                    displayName = boardId,
                    secondaryName = "",
                    language = BoardLanguage.EN,
                    verified = false,
                    error = error.message
                )
            }
        )
    }
}
