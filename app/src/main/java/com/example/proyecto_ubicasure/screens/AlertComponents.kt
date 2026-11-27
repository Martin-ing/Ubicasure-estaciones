package com.example.proyecto_ubicasure.screens

import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import coil.compose.rememberAsyncImagePainter
import com.example.proyecto_ubicasure.notifications.AlertRefreshEvents
import com.example.proyecto_ubicasure.viewModels.*
import kotlinx.coroutines.delay

/** Solo actualiza mientras esta pantalla está visible y la actividad está en primer plano. */
@Composable
fun RefreshAlertsWhenVisible(onRefresh: () -> Unit) {
    val context = LocalContext.current
    val owner = remember(context) {
        generateSequence(context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<LifecycleOwner>().firstOrNull()
    }
    var resumed by remember(owner) { mutableStateOf(owner?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) == true) }
    val refresh by rememberUpdatedState(onRefresh)
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, _ -> resumed = owner?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) == true }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }
    LaunchedEffect(resumed) {
        if (resumed) while (true) { refresh(); delay(30_000) }
    }
    LaunchedEffect(resumed) {
        if (resumed) AlertRefreshEvents.changes.collect { refresh() }
    }
}

private fun analysisLabel(result: IncidentAnalysis?): String = when (result?.incidentDetected) {
    true -> "Incidente detectado${result.incidentType?.let { ": $it" } ?: ""}"
    false -> "Sin incidentes detectados"
    null -> "Análisis no disponible"
}

@Composable
fun AlertDetailsDialog(
    alert: Alert,
    station: String,
    actionsViewModel: AlertActionsViewModel,
    onDismiss: () -> Unit,
    onAttendanceUpdated: (List<String>) -> Unit,
    onStartChat: () -> Unit,
    onShareLocation: (() -> Unit)? = null
) {
    val state by actionsViewModel.state.collectAsState()
    val context = LocalContext.current
    LaunchedEffect(alert.alertId, alert.email) { actionsViewModel.clear() }
    val alreadyAttending = station.isNotBlank() && station in alert.attendingStations
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Alerta de emergencia") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(alert.email, fontWeight = FontWeight.SemiBold)
                UserReliabilityBadge(alert.reliability)
                alert.withinCoverage?.let { Text(if (it) "Dentro de la cobertura de tu estación" else "Fuera de la cobertura de tu estación") }
                alert.createdAt?.let { Text("Creada: $it") }
                Text("Estaciones atendiendo: ${alert.attendingStations.joinToString().ifBlank { "Ninguna registrada" }}")
                if (alert.images.isEmpty()) Text("Esta alerta no incluye imágenes.")
                alert.images.forEachIndexed { index, url ->
                    Divider()
                    Text("Imagen ${index + 1}", fontWeight = FontWeight.SemiBold)
                    Image(painter = rememberAsyncImagePainter(url), contentDescription = "Imagen de la alerta", modifier = Modifier.fillMaxWidth().height(170.dp), contentScale = ContentScale.Fit)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }) { Text("Abrir imagen") }
                        TextButton(onClick = { actionsViewModel.viewAnalysis(alert, index) }, enabled = !state.attending && state.analysis?.loading != true) {
                            Text("Ver análisis con IA")
                        }
                    }
                }
                if (alert.alertId == null) Text("No se pudo cargar la información necesaria para atender esta alerta.")
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                state.notice?.let { Text(it, color = Color(0xFF23713D)) }
                Button(
                    onClick = { actionsViewModel.attend(alert, onAttendanceUpdated) },
                    enabled = alert.alertId != null && station.isNotBlank() && !alreadyAttending && !state.attending && state.analysis?.loading != true,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(when { state.attending -> "Registrando…"; alreadyAttending -> "Tu estación está atendiendo"; else -> "Atender alerta" }) }
                if (alreadyAttending && alert.alertId != null && onShareLocation != null) {
                    OutlinedButton(onClick = onShareLocation, modifier = Modifier.fillMaxWidth(),
                        enabled = !state.attending && state.analysis?.loading != true) { Text("Compartir mi ubicación") }
                }
                OutlinedButton(onClick = onStartChat, modifier = Modifier.fillMaxWidth()) { Text("Iniciar chat") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } }
    )
    state.analysis?.let { analysis ->
        AlertDialog(
            onDismissRequest = actionsViewModel::closeAnalysis,
            title = { Text("Análisis con IA") },
            text = {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Imagen ${analysis.imageIndex + 1}", fontWeight = FontWeight.SemiBold)
                    when {
                        analysis.loading -> {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                            Text("Consultando el análisis guardado...")
                        }
                        analysis.error != null -> {
                            Text(analysis.error, color = MaterialTheme.colorScheme.error)
                            TextButton(onClick = { actionsViewModel.viewAnalysis(alert, analysis.imageIndex) }) { Text("Reintentar") }
                        }
                        analysis.result != null -> Text(analysisLabel(analysis.result))
                        else -> Text("No hay un análisis con IA disponible para esta imagen.")
                    }
                }
            },
            confirmButton = { TextButton(onClick = actionsViewModel::closeAnalysis) { Text("Cerrar") } }
        )
    }
}
