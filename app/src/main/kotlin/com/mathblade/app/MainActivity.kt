package com.mathblade.app
import com.mathblade.R

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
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
                        Text(stringResource(R.string.common_loading))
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

@Composable
private fun MathBladeNav(vm: GameViewModel) {
    val navController = rememberNavController()
    val notice by vm.notice.collectAsState()
    val backStack by navController.currentBackStackEntryAsState()
    val route = backStack?.destination?.route

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(navController = navController, startDestination = "camp") {
            composable("camp") { CampScreen(vm, navController) }
            composable(
                route = "battle/{regionId}",
                arguments = listOf(navArgument("regionId") { type = NavType.IntType })
            ) { entry ->
                val regionId = entry.arguments?.getInt("regionId") ?: 1
                BattleScreen(vm, navController, regionId)
            }
            composable("quests") { QuestLogScreen(vm, navController) }
            composable("daily") { DailyScreen(vm, navController) }
            composable("forge") { ForgeScreen(vm, navController) }
            composable("chest") { ChestScreen(vm, navController) }
            composable("hall") { HallScreen(vm, navController) }
            composable("settings") { SettingsScreen(vm, navController) }
            composable("death") { DeathScreen(vm, navController) }
            composable("victory") { VictoryScreen(vm, navController) }
            composable("arena") { ArenaScreen(vm, navController) }
            composable("arena_deck") { ArenaDeckScreen(vm, navController) }
            composable(
                route = "arena_match/{botId}",
                arguments = listOf(navArgument("botId") { type = NavType.StringType })
            ) { entry ->
                val botId = entry.arguments?.getString("botId") ?: "bot_recruit"
                ArenaMatchScreen(vm, navController, botId)
            }
        }
        if (route == "camp") {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color(0xE612100C))
                    .padding(8.dp)
            ) {
                Button(
                    onClick = { navController.navigate("arena") },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF3050B0), contentColor = Color(0xFFF2EAD8)
                    )
                ) { Text(stringResource(R.string.camp_arena)) }
                Spacer(modifier = Modifier.padding(4.dp))
                Button(
                    onClick = { navController.navigate("arena_deck") },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF2A241C), contentColor = Color(0xFFF2EAD8)
                    )
                ) { Text(stringResource(R.string.camp_deck)) }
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
                    .padding(16.dp)
                    .background(Color(0xFF1E1A14), shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Text(text = stringResource(notice!!))
            }
        }
    }
}
