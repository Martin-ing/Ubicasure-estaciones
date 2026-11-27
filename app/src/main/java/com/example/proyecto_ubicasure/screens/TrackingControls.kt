package com.example.proyecto_ubicasure.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.proyecto_ubicasure.tracking.LocationSharingManager
import com.example.proyecto_ubicasure.tracking.TrackingPhase
import com.example.proyecto_ubicasure.tracking.TrackingTarget
import java.text.DateFormat
import java.util.Date

/** Se muestra sobre el mapa. El servicio mantiene el envío al salir de la pantalla. */
@Composable
fun TrackingControls(
    offeredAlert: TrackingTarget?,
    onOfferHandled: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val state by LocationSharingManager.state.collectAsState()
    var pendingId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingUser by rememberSaveable { mutableStateOf("") }
    var uiError by rememberSaveable { mutableStateOf<String?>(null) }
    var needsLocationSettings by rememberSaveable { mutableStateOf(false) }

    fun startPending() {
        val id = pendingId ?: return
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val enabled = runCatching {
            manager.isProviderEnabled(LocationManager.GPS_PROVIDER) || manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }.getOrDefault(false)
        if (!enabled) {
            uiError = "Activa la ubicación del teléfono para compartirla con el usuario."
            needsLocationSettings = true
            return
        }
        needsLocationSettings = false
        uiError = LocationSharingManager.start(context, TrackingTarget(id, pendingUser))
        if (uiError == null) pendingId = null
    }

    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        // A foreground service may run even if notification permission is denied.
        startPending()
    }
    fun afterLocationPermission() {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else startPending()
    }
    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            afterLocationPermission()
        } else uiError = "Permite la ubicación precisa para transmitirla. Puedes habilitarla en los permisos de la app."
    }
    fun requestStart(target: TrackingTarget) {
        pendingId = target.alertId
        pendingUser = target.userEmail
        uiError = null
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            afterLocationPermission()
        } else locationPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.target != null && state.phase != TrackingPhase.IDLE) {
            Surface(shape = MaterialTheme.shapes.medium, shadowElevation = 5.dp,
                color = if (state.phase == TrackingPhase.CONNECTION_LOST) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surface) {
                Column(Modifier.fillMaxWidth().heightIn(max = 260.dp).verticalScroll(rememberScrollState()).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(when (state.phase) {
                        TrackingPhase.SHARING -> "Compartiendo ubicación"
                        TrackingPhase.WAITING_LOCATION -> "Buscando tu ubicación"
                        TrackingPhase.CONNECTING -> "Conectando seguimiento"
                        TrackingPhase.CONNECTION_LOST -> "Conexión perdida"
                        else -> "Transmisión finalizada"
                    }, fontWeight = FontWeight.Bold)
                    Text(state.target?.userEmail?.takeIf(String::isNotBlank)?.let { "Usuario: $it" } ?: "Seguimiento de alerta",
                        style = MaterialTheme.typography.bodySmall)
                    state.message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    if (state.phase == TrackingPhase.SHARING) state.lastUpdateAt?.let {
                        Text("Último envío confirmado: ${DateFormat.getTimeInstance(DateFormat.MEDIUM).format(Date(it))}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (state.isRunning) {
                        Button(onClick = { LocationSharingManager.stop(context) }, modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)) {
                            Text("Dejar de transmitir")
                        }
                    } else {
                        if (state.canRetry) Button(onClick = { state.target?.let { requestStart(it) } }, modifier = Modifier.fillMaxWidth()) {
                            Text("Volver a transmitir")
                        }
                        TextButton(onClick = { LocationSharingManager.stop(context) }) { Text("Cerrar aviso") }
                    }
                }
            }
        }
        uiError?.let { message ->
            Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.medium) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text(message)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (needsLocationSettings) TextButton(onClick = {
                            runCatching { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
                        }) { Text("Activar ubicación") }
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                            TextButton(onClick = {
                                runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))) }
                            }) { Text("Permisos") }
                        }
                        if (pendingId != null) TextButton(onClick = {
                            pendingId?.let { requestStart(TrackingTarget(it, pendingUser)) }
                        }) { Text("Reintentar") }
                        TextButton(onClick = { uiError = null; pendingId = null }) { Text("Cerrar") }
                    }
                }
            }
        }
    }

    offeredAlert?.let { target ->
        val switching = state.isRunning && state.target?.alertId != target.alertId
        AlertDialog(
            onDismissRequest = onOfferHandled,
            title = { Text("Compartir ubicación") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Tu estación está atendiendo esta alerta. ¿Deseas compartir tu ubicación en tiempo real con el usuario que la envió?")
                target.userEmail.takeIf(String::isNotBlank)?.let { Text("Usuario: $it") }
                Text("Se enviará cada 5 segundos, incluso al salir del mapa. Puedes detenerla cuando llegues a tu destino.")
                if (switching) Text("Ya compartes tu ubicación para otra alerta. Si continúas, se cerrará esa transmisión para iniciar esta.")
            } },
            confirmButton = { TextButton(onClick = { onOfferHandled(); requestStart(target) }) { Text("Sí, compartir") } },
            dismissButton = { TextButton(onClick = onOfferHandled) { Text("Ahora no") } }
        )
    }
}
