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

sealed class Screen(val route: String) {
    object Login : Screen("login")
    object Home : Screen("home")
    object Map : Screen("map")
    object Chat : Screen("chat")
    object Members : Screen("members")
    object Messages : Screen("messages/{chatId}/{usuario}/{userEmail}")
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
        composable("station_alerts") { StationAlertsScreen(navController) }
        composable("settings") { StationScreenTheme { StationSettingsScreen(navController) } }
        composable("notification_settings") { StationScreenTheme { NotificationSettingsScreen(navController) } }
        composable(Screen.Chat.route) { ChatScreen(navController) }
        composable(Screen.Members.route) { MembersScreen(navController) }
        composable("register_member") { RegisterMemberScreen(navController) }
        composable("reports") { ReportsScreen(navController) }
        composable("report_form") { ReportFormScreen(navController) }

        composable(
            route = "messages/{chatId}/{usuario}/{userEmail}",
            arguments = listOf(
                navArgument("chatId") { type = NavType.StringType },
                navArgument("usuario") { type = NavType.StringType },
                navArgument("userEmail") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val chatId = backStackEntry.arguments?.getString("chatId") ?: ""
            val usuario = Uri.decode(backStackEntry.arguments?.getString("usuario") ?: "")
            val userEmail = Uri.decode(backStackEntry.arguments?.getString("userEmail") ?: "")
            MessagesScreen(
                chatId = chatId,
                usuario = usuario,
                userEmail = userEmail,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
