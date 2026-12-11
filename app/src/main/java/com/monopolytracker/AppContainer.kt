package com.monopolytracker

import android.content.Context
import com.monopolytracker.data.board.BoardRepository
import com.monopolytracker.data.local.AppDatabase
import com.monopolytracker.data.repository.GameRepository

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val boardRepository: BoardRepository by lazy { BoardRepository(appContext.assets) }

    val database: AppDatabase by lazy { AppDatabase.get(appContext) }

    val gameRepository: GameRepository by lazy { GameRepository(database, boardRepository) }
}
