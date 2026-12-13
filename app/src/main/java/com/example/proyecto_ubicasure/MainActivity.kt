package com.example.proyecto_ubicasure

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.proyecto_ubicasure.login.UserPreferences
import com.example.proyecto_ubicasure.nav.AppNavigation
import com.example.proyecto_ubicasure.notifications.AlertDestination
import com.example.proyecto_ubicasure.notifications.AlertNotifications
import com.example.proyecto_ubicasure.notifications.PushRegistration
import com.example.proyecto_ubicasure.tracking.LocationSharingManager
import kotlinx.coroutines.flow.MutableStateFlow
import com.example.proyecto_ubicasure.network.SessionInvalidations

class MainActivity : ComponentActivity() {
    private val notificationTarget = MutableStateFlow<AlertDestination?>(null)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LocationSharingManager.initialize(this)
        AlertNotifications.createChannel(this)
        notificationTarget.value = AlertDestination.fromIntent(intent)
        setContent {
            val target by notificationTarget.collectAsState()
            MainApp(target) {
                notificationTarget.value = null
                intent.removeExtra("alertId")
                intent.removeExtra("latitude")
                intent.removeExtra("longitude")
            }
        }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        notificationTarget.value = AlertDestination.fromIntent(intent)
    }
    override fun onResume() {
        super.onResume()
        if (PushRegistration.isSignedIn(this)) PushRegistration.enqueue(this)
    }
}

@Composable
fun MainApp(notificationTarget: AlertDestination? = null, onNotificationHandled: () -> Unit = {}) {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context.applicationContext) }
    val session by prefs.session.collectAsState(initial = null)
    val currentSession = session
    if (currentSession == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val navController = rememberNavController()
    val startDestination = remember { if (currentSession.isSignedIn) "home" else "login" }
    val entry by navController.currentBackStackEntryAsState()
    LaunchedEffect(currentSession.email, currentSession.token, currentSession.stationId) {
        PushRegistration.onSessionChanged(context, currentSession.isSignedIn, currentSession.email, currentSession.stationId)
        if (!currentSession.isSignedIn && currentSession.token.isNotBlank()) prefs.clearUserIfToken(currentSession.token)
    }
    AppNavigation(navController, startDestination)
    LaunchedEffect(Unit) {
        SessionInvalidations.tokens.collect { invalidToken ->
            prefs.clearUserIfToken(invalidToken)
        }
    }
    LaunchedEffect(currentSession.isSignedIn, entry?.destination?.route) {
        if (!currentSession.isSignedIn && entry != null && entry?.destination?.route != "login") {
            navController.navigate("login") { popUpTo(0) { inclusive = true }; launchSingleTop = true }
        }
    }
    LaunchedEffect(notificationTarget, currentSession.isSignedIn, entry?.destination?.route) {
        if (notificationTarget != null && currentSession.isSignedIn && entry != null && entry?.destination?.route != "login") {
            val target = notificationTarget
            navController.navigate("map?alertId=${Uri.encode(target.alertId ?: "")}&lat=${target.latitude ?: ""}&lon=${target.longitude ?: ""}") { launchSingleTop = true }
            onNotificationHandled()
        }
    }
}
