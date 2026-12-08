package com.mathblade.app
import com.mathblade.R

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        val language = SettingsRepository.readLanguageBlocking(newBase)
        super.attachBaseContext(SettingsRepository.wrapLocale(newBase, language))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val vm: GameViewModel by viewModels()
        setContent {
            MathBladeTheme {
                val loaded by vm.saveLoaded.collectAsState()
                val corrupted by vm.saveCorrupted.collectAsState()
                if (!loaded) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.common_loading), color = GameColors.ink)
                    }
                } else if (corrupted) {
                    IncompatibleSaveScreen(vm)
                } else {
                    MathBladeNav(vm)
                }
            }
        }
    }
}

private const val NAV_DURATION = 300

private fun AnimatedContentTransitionScope<NavBackStackEntry>.navEnter() =
    fadeIn(animationSpec = tween(NAV_DURATION)) +
        slideInHorizontally(animationSpec = tween(NAV_DURATION)) { it / 4 }

private fun AnimatedContentTransitionScope<NavBackStackEntry>.navExit() =
    fadeOut(animationSpec = tween(NAV_DURATION)) +
        slideOutHorizontally(animationSpec = tween(NAV_DURATION)) { -it / 4 }

private fun AnimatedContentTransitionScope<NavBackStackEntry>.navPopEnter() =
    fadeIn(animationSpec = tween(NAV_DURATION)) +
        slideInHorizontally(animationSpec = tween(NAV_DURATION)) { -it / 4 }

private fun AnimatedContentTransitionScope<NavBackStackEntry>.navPopExit() =
    fadeOut(animationSpec = tween(NAV_DURATION)) +
        slideOutHorizontally(animationSpec = tween(NAV_DURATION)) { it / 4 }

/**
 * Навигация игры. Нижней панели «Арена / Карты» здесь больше нет: она
 * нависала над списком лагеря и перекрывала последние плитки. Эти два
 * раздела стали обычными плитками сетки «Дела» в [CampScreen].
 */
@Composable
private fun MathBladeNav(vm: GameViewModel) {
    val navController = rememberNavController()
    val notice by vm.notice.collectAsState()

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(navController = navController, startDestination = "camp") {
            composable("camp",
                enterTransition = { navEnter() },
                exitTransition = { navExit() },
                popEnterTransition = { navPopEnter() },
                popExitTransition = { navPopExit() }
            ) { CampScreen(vm, navController) }
            composable(
                route = "battle/{regionId}",
                arguments = listOf(navArgument("regionId") { type = NavType.IntType }),
                enterTransition = { navEnter() },
                exitTransition = { navExit() },
                popEnterTransition = { navPopEnter() },
                popExitTransition = { navPopExit() }
            ) { entry ->
                val regionId = entry.arguments?.getInt("regionId") ?: 1
                BattleScreen(vm, navController, regionId)
            }
            composable("quests",
                enterTransition = { navEnter() },
                exitTransition = { navExit() },
                popEnterTransition = { navPopEnter() },
                popExitTransition = { navPopExit() }
            ) { QuestLogScreen(vm, navController) }
            composable("daily",
                enterTransition = { navEnter() },
                exitTransition = { navExit() },
                popEnterTransition = { navPopEnter() },
                popExitTransition = { navPopExit() }
            ) { DailyScreen(vm, navController) }
            composable("forge",
                enterTransition = { navEnter() },
                exitTransition = { navExit() },
                popEnterTransition = { navPopEnter() },
                popExitTransition = { navPopExit() }
            ) { ForgeScreen(vm, navController) }
            composable("chest",
                enterTransition = { navEnter() },
                exitTransition = { navExit() },
                popEnterTransition = { navPopEnter() },
                popExitTransition = { navPopExit() }
            ) { ChestScreen(vm, navController) }
            composable("hall",
                enterTransition = { navEnter() },
                exitTransition = { navExit() },
                popEnterTransition = { navPopEnter() },
                popExitTransition = { navPopExit() }
            ) { HallScreen(vm, navController) }
            composable("settings",
                enterTransition = { navEnter() },
                exitTransition = { navExit() },
                popEnterTransition = { navPopEnter() },
                popExitTransition = { navPopExit() }
            ) { SettingsScreen(vm, navController) }
            composable("death",
                enterTransition = { navEnter() },
                exitTransition = { navExit() },
                popEnterTransition = { navPopEnter() },
                popExitTransition = { navPopExit() }
            ) { DeathScreen(vm, navController) }
            composable("victory",
                enterTransition = { navEnter() },
                exitTransition = { navExit() },
                popEnterTransition = { navPopEnter() },
                popExitTransition = { navPopExit() }
            ) { VictoryScreen(vm, navController) }
            composable("arena",
                enterTransition = { navEnter() },
                exitTransition = { navExit() },
                popEnterTransition = { navPopEnter() },
                popExitTransition = { navPopExit() }
            ) { ArenaScreen(vm, navController) }
            composable("arena_deck",
                enterTransition = { navEnter() },
                exitTransition = { navExit() },
                popEnterTransition = { navPopEnter() },
                popExitTransition = { navPopExit() }
            ) { ArenaDeckScreen(vm, navController) }
            composable(
                route = "arena_match/{botId}",
                arguments = listOf(navArgument("botId") { type = NavType.StringType }),
                enterTransition = { navEnter() },
                exitTransition = { navExit() },
                popEnterTransition = { navPopEnter() },
                popExitTransition = { navPopExit() }
            ) { entry ->
                val botId = entry.arguments?.getString("botId") ?: "bot_recruit"
                ArenaMatchScreen(vm, navController, botId)
            }
        }
        if (notice != null) {
            LaunchedEffect(notice) {
                delay(2500)
                vm.consumeNotice()
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .safeDrawingPadding()
                    .padding(Spacing.lg)
                    .background(GameColors.surface, shape = RoundedCornerShape(Radii.sm))
                    .padding(horizontal = Spacing.lg, vertical = Spacing.sm)
            ) {
                Text(text = stringResource(notice!!), color = GameColors.ink)
            }
        }
    }
}