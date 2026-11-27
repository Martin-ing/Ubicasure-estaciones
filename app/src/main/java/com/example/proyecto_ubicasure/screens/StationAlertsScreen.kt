package com.example.proyecto_ubicasure.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.proyecto_ubicasure.login.UserPreferences
import com.example.proyecto_ubicasure.viewModels.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StationAlertsScreen(navController: NavController,
    model: StationAlertsViewModel = viewModel(),
    actions: AlertActionsViewModel = viewModel(),
    chats: MapViewModel = viewModel()) {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context.applicationContext) }
    val station by prefs.station.collectAsState(initial = "")
    val state by model.state.collectAsState()
    var selected by remember { mutableStateOf<Alert?>(null) }
    var chatError by remember { mutableStateOf<String?>(null) }
    RefreshAlertsWhenVisible { model.load() }
    Scaffold(topBar = {
        TopAppBar(title = { Text("Alertas de mi estación") },
            navigationIcon = { IconButton(onClick = { navController.popBackStack() }) { Icon(Icons.Default.ArrowBack, "Volver") } },
            actions = { IconButton(onClick = { model.load() }) { Icon(Icons.Default.Refresh, "Actualizar") } })
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(station, fontWeight = FontWeight.SemiBold)
            Text("Alertas activas que tu estación está atendiendo.")
            if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            (chatError ?: state.error)?.let { message ->
                Text(message, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = { chatError = null; model.load() }) { Text("Reintentar") }
            }
            if (!state.loading && state.error == null && state.alerts.isEmpty()) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { Text("Tu estación no tiene alertas activas asignadas.") }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(state.alerts) { alert ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Alerta de emergencia", fontWeight = FontWeight.Bold)
                                Text(alert.email)
                                alert.createdAt?.let { Text("${MessageTimeline.dayLabel(it)}, ${MessageTimeline.timeLabel(it)}",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                UserReliabilityBadge(alert.reliability)
                                TextButton(onClick = { selected = alert }) { Text("Ver detalle") }
                            }
                        }
                    }
                }
            }
        }
    }
    selected?.let { original ->
        val fresh = state.alerts.firstOrNull { original.alertId != null && it.alertId == original.alertId } ?: original
        AlertDetailsDialog(fresh, station, actions,
            onDismiss = { selected = null; actions.clear() },
            onAttendanceUpdated = { selected = fresh.copy(attendingStations = it); model.load() },
            onStartChat = {
                chats.createChat(station, fresh.email, navController,
                    onSuccess = { selected = null; actions.clear() }, onError = { chatError = it; selected = null })
            })
    }
}
