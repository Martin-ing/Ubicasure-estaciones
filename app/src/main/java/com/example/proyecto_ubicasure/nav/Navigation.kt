package com.example.proyecto_ubicasure.nav

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.example.proyecto_ubicasure.screens.*
import com.example.proyecto_ubicasure.login.LoginScreen
import android.net.Uri

fun messagesRoute(chatId: String, station: String, userEmail: String, userName: String = "", anchorAt: String? = null,
    anchorSource: String? = null): String =
    "messages/${Uri.encode(chatId)}/${Uri.encode(station)}/${Uri.encode(userEmail)}" +
        "?userName=${Uri.encode(userName)}&anchorAt=${Uri.encode(anchorAt.orEmpty())}&anchorSource=${Uri.encode(anchorSource.orEmpty())}"

sealed class Screen(val route: String) {
    object Login : Screen("login")
    object Home : Screen("home")
    object Map : Screen("map")
    object Chat : Screen("chat")
    object Members : Screen("members")
    object Messages : Screen("messages/{chatId}/{usuario}/{userEmail}?userName={userName}&anchorAt={anchorAt}&anchorSource={anchorSource}")
}

@Composable
fun AppNavigation(
    navController: NavHostController,
    startDestination: String
) {
    NavHost(
        navController = navController,
        startDestination = startDestination
    ) {
        composable(Screen.Login.route) { LoginScreen(navController) }
        composable(Screen.Home.route) { StationScreenTheme { HomeScreen(navController) } }
        composable(
            route = "map?alertId={alertId}&lat={lat}&lon={lon}",
            arguments = listOf(
                navArgument("alertId") { type = NavType.StringType; defaultValue = "" },
                navArgument("lat") { type = NavType.StringType; defaultValue = "" },
                navArgument("lon") { type = NavType.StringType; defaultValue = "" }
            )
        ) { entry ->
            StationScreenTheme {
                MapScreen(
                    navController,
                    initialAlertId = entry.arguments?.getString("alertId")?.takeIf { it.isNotBlank() },
                    initialLatitude = entry.arguments?.getString("lat")?.toDoubleOrNull(),
                    initialLongitude = entry.arguments?.getString("lon")?.toDoubleOrNull()
                )
            }
        }
        composable("station_alerts") { StationScreenTheme { StationAlertsScreen(navController) } }
        composable("settings") { StationScreenTheme { StationSettingsScreen(navController) } }
        composable("station_administration") { StationScreenTheme { StationAdministrationScreen(navController) } }
        composable("station_coverage") { StationScreenTheme { CoverageEditorScreen(navController) } }
        composable("notification_settings") { StationScreenTheme { NotificationSettingsScreen(navController) } }
        composable(Screen.Chat.route) { StationScreenTheme { ChatScreen(navController) } }
        composable(Screen.Members.route) { StationScreenTheme { MembersScreen(navController) } }
        composable("register_member") { StationScreenTheme { RegisterMemberScreen(navController) } }
        composable("reports") { StationScreenTheme { ReportsScreen(navController) } }
        composable("report_form") { StationScreenTheme { ReportFormScreen(navController) } }

        composable(
            route = Screen.Messages.route,
            arguments = listOf(
                navArgument("chatId") { type = NavType.StringType },
                navArgument("usuario") { type = NavType.StringType },
                navArgument("userEmail") { type = NavType.StringType },
                navArgument("userName") { type = NavType.StringType; defaultValue = "" },
                navArgument("anchorAt") { type = NavType.StringType; defaultValue = "" },
                navArgument("anchorSource") { type = NavType.StringType; defaultValue = "" }
            )
        ) { backStackEntry ->
            val chatId = backStackEntry.arguments?.getString("chatId") ?: ""
            val usuario = backStackEntry.arguments?.getString("usuario") ?: ""
            val userEmail = backStackEntry.arguments?.getString("userEmail") ?: ""
            StationScreenTheme { MessagesScreen(
                chatId = chatId,
                usuario = usuario,
                userEmail = userEmail,
                userName = backStackEntry.arguments?.getString("userName").orEmpty(),
                anchorAt = backStackEntry.arguments?.getString("anchorAt")?.takeIf { it.isNotBlank() },
                anchorSource = backStackEntry.arguments?.getString("anchorSource").orEmpty(),
                lifecycle = backStackEntry.lifecycle,
                onBack = { navController.popBackStack() }
            ) }
        }
    }
}
