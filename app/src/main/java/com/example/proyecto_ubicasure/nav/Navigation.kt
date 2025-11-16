package com.example.proyecto_ubicasure.nav

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.example.proyecto_ubicasure.screens.*
import com.example.proyecto_ubicasure.login.LoginScreen

sealed class Screen(val route: String) {
    object Login : Screen("login")
    object Home : Screen("home")
    object Map : Screen("map")
    object Chat : Screen("chat")
    object Members : Screen("members")
    object Messages : Screen("messages/{chatId}/{usuario}")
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
        composable(Screen.Home.route) { HomeScreen(navController) }
        composable(Screen.Map.route) { MapScreen(navController) }
        composable(Screen.Chat.route) { ChatScreen(navController) }
        composable(Screen.Members.route) { MembersScreen(navController) }
        composable("register_member") { RegisterMemberScreen(navController) }
        composable("reports") { ReportsScreen(navController) }
        composable("report_form") { ReportFormScreen(navController) }

        composable(
            route = "messages/{chatId}/{usuario}",
            arguments = listOf(
                navArgument("chatId") { type = NavType.StringType },
                navArgument("usuario") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val chatId = backStackEntry.arguments?.getString("chatId") ?: ""
            val usuario = backStackEntry.arguments?.getString("usuario") ?: ""
            MessagesScreen(
                chatId = chatId,
                usuario = usuario,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
