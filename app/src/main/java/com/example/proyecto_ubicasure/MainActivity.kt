package com.example.proyecto_ubicasure

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.rememberNavController
import com.example.proyecto_ubicasure.login.UserPreferences
import com.example.proyecto_ubicasure.nav.AppNavigation

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MainApp()
        }
    }
}

@Composable
fun MainApp() {
    val context = LocalContext.current
    val userPrefs = remember { UserPreferences(context) }
    val email by userPrefs.email.collectAsState(initial = "No user")
    val navController = rememberNavController()

    // Si no hay usuario logueado, mostrar LoginScreen como inicio
    val startDestination = if (email == "No user") "login" else "home"

    AppNavigation(navController = navController, startDestination = startDestination)
}
