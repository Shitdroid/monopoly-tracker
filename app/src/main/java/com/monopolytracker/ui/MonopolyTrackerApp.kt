package com.monopolytracker.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.monopolytracker.MonopolyApp
import com.monopolytracker.ui.game.GameOverviewScreen
import com.monopolytracker.ui.games.GameListScreen
import com.monopolytracker.ui.history.HistoryScreen
import com.monopolytracker.ui.properties.PropertiesScreen
import com.monopolytracker.ui.properties.PropertyEditorScreen
import com.monopolytracker.ui.setup.ExistingGameScreen
import com.monopolytracker.ui.setup.NewGameScreen
import com.monopolytracker.ui.summary.SummaryScreen
import com.monopolytracker.ui.transfer.TransferScreen

private object Routes {
    const val GAMES = "games"
    const val NEW_GAME = "newGame"
    const val EXISTING_GAME = "existingGame"
    const val GAME = "game/{gameId}"
    const val PROPERTIES = "properties/{gameId}"
    const val PROPERTY = "property/{gameId}/{spaceId}"
    const val TRANSFER = "transfer/{gameId}"
    const val HISTORY = "history/{gameId}"
    const val SUMMARY = "summary/{gameId}"

    fun game(id: Long) = "game/$id"
    fun properties(id: Long) = "properties/$id"
    fun property(gameId: Long, spaceId: String) = "property/$gameId/$spaceId"
    fun transfer(id: Long) = "transfer/$id"
    fun history(id: Long) = "history/$id"
    fun summary(id: Long) = "summary/$id"
}

@Composable
fun MonopolyTrackerApp() {
    val context = LocalContext.current
    val container = (context.applicationContext as MonopolyApp).container
    val navController = rememberNavController()

    fun openGame(gameId: Long) {
        navController.navigate(Routes.game(gameId)) {
            popUpTo(Routes.GAMES)
        }
    }

    NavHost(navController = navController, startDestination = Routes.GAMES) {
        composable(Routes.GAMES) {
            GameListScreen(
                container = container,
                onNewGame = { navController.navigate(Routes.NEW_GAME) },
                onRecordExisting = { navController.navigate(Routes.EXISTING_GAME) },
                onOpenGame = { gameId -> openGame(gameId) }
            )
        }
        composable(Routes.NEW_GAME) {
            NewGameScreen(
                container = container,
                onBack = { navController.popBackStack() },
                onCreated = { gameId -> openGame(gameId) }
            )
        }
        composable(Routes.EXISTING_GAME) {
            ExistingGameScreen(
                container = container,
                onBack = { navController.popBackStack() },
                onCreated = { gameId -> openGame(gameId) }
            )
        }
        composable(
            route = Routes.GAME,
            arguments = listOf(navArgument("gameId") { type = NavType.LongType })
        ) { entry ->
            val gameId = entry.arguments?.getLong("gameId") ?: return@composable
            GameOverviewScreen(
                container = container,
                gameId = gameId,
                onBack = { navController.popBackStack() },
                onOpenProperties = { navController.navigate(Routes.properties(gameId)) },
                onOpenProperty = { spaceId -> navController.navigate(Routes.property(gameId, spaceId)) },
                onOpenTransfer = { navController.navigate(Routes.transfer(gameId)) },
                onOpenHistory = { navController.navigate(Routes.history(gameId)) },
                onOpenSummary = { navController.navigate(Routes.summary(gameId)) },
                onDeleted = { navController.popBackStack(Routes.GAMES, inclusive = false) }
            )
        }
        composable(
            route = Routes.PROPERTIES,
            arguments = listOf(navArgument("gameId") { type = NavType.LongType })
        ) { entry ->
            val gameId = entry.arguments?.getLong("gameId") ?: return@composable
            PropertiesScreen(
                container = container,
                gameId = gameId,
                onBack = { navController.popBackStack() },
                onOpenProperty = { spaceId -> navController.navigate(Routes.property(gameId, spaceId)) }
            )
        }
        composable(
            route = Routes.PROPERTY,
            arguments = listOf(
                navArgument("gameId") { type = NavType.LongType },
                navArgument("spaceId") { type = NavType.StringType }
            )
        ) { entry ->
            val gameId = entry.arguments?.getLong("gameId") ?: return@composable
            val spaceId = entry.arguments?.getString("spaceId") ?: return@composable
            PropertyEditorScreen(
                container = container,
                gameId = gameId,
                spaceId = spaceId,
                onBack = { navController.popBackStack() }
            )
        }
        composable(
            route = Routes.TRANSFER,
            arguments = listOf(navArgument("gameId") { type = NavType.LongType })
        ) { entry ->
            val gameId = entry.arguments?.getLong("gameId") ?: return@composable
            TransferScreen(
                container = container,
                gameId = gameId,
                onBack = { navController.popBackStack() }
            )
        }
        composable(
            route = Routes.SUMMARY,
            arguments = listOf(navArgument("gameId") { type = NavType.LongType })
        ) { entry ->
            val gameId = entry.arguments?.getLong("gameId") ?: return@composable
            SummaryScreen(
                container = container,
                gameId = gameId,
                onBack = { navController.popBackStack() }
            )
        }
        composable(
            route = Routes.HISTORY,
            arguments = listOf(navArgument("gameId") { type = NavType.LongType })
        ) { entry ->
            val gameId = entry.arguments?.getLong("gameId") ?: return@composable
            HistoryScreen(
                container = container,
                gameId = gameId,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
