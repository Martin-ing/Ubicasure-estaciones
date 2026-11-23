package com.example.proyecto_ubicasure.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.proyecto_ubicasure.login.UserPreferences
import com.example.proyecto_ubicasure.notifications.PushRegistration
import com.example.proyecto_ubicasure.tracking.LocationSharingManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun StationSettingsScreen(navController: NavController) {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context.applicationContext) }
    val station by prefs.station.collectAsState(initial = "")
    val scope = rememberCoroutineScope()
    var showLogoutDialog by remember { mutableStateOf(false) }
    var loggingOut by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = loggingOut) { }
    Scaffold(
        topBar = { StationPageHeader("Configuración", onBack = { navController.popBackStack() }, enabled = !loggingOut) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            if (station.isNotBlank()) {
                Text(station, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            Text("Administra tus avisos y tu sesión.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            StationActionButton(
                "Notificaciones y canales", Icons.Default.Notifications,
                onClick = { navController.navigate("notification_settings") },
                supportingText = "Push, Telegram y SMS", enabled = !loggingOut
            )
            StationActionButton(
                if (loggingOut) "Cerrando sesión…" else "Cerrar sesión", Icons.Default.ExitToApp,
                onClick = { error = null; showLogoutDialog = true }, destructive = true, enabled = !loggingOut
            )
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { if (!loggingOut) showLogoutDialog = false },
            title = { Text("Cerrar sesión") },
            text = { Text("¿Estás seguro de que quieres cerrar sesión?") },
            confirmButton = {
                TextButton(enabled = !loggingOut, onClick = {
                    LocationSharingManager.stop(context.applicationContext)
                    loggingOut = true
                    scope.launch {
                        try {
                            PushRegistration.logout(context.applicationContext, prefs)
                            showLogoutDialog = false
                            navController.navigate("login") {
                                popUpTo(0) { inclusive = true }
                                launchSingleTop = true
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            showLogoutDialog = false
                            error = "No se pudo cerrar la sesión. Vuelve a intentarlo."
                        } finally {
                            loggingOut = false
                        }
                    }
                }) {
                    Text(if (loggingOut) "Cerrando sesión…" else "Cerrar sesión", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }, enabled = !loggingOut) { Text("Cancelar") }
            }
        )
    }
}
