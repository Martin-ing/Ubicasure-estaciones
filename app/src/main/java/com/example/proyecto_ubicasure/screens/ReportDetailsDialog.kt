package com.example.proyecto_ubicasure.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import com.example.proyecto_ubicasure.viewModels.*

@Composable
internal fun ReportDetailsDialog(report: Report, model: ReportDetailsViewModel, onDismiss: () -> Unit,
    onConversation: (ReportConversation) -> Unit) {
    val state by model.state.collectAsState()
    var expandedImage by remember(report.reportId) { mutableStateOf<String?>(null) }
    LaunchedEffect(report.reportId) { model.load(report) }
    DisposableEffect(report.reportId) { onDispose { model.clear() } }

    AlertDialog(onDismissRequest = onDismiss, shape = RoundedCornerShape(24.dp),
        title = { Text("Reporte #${report.reportId}", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                StationDetailRow("Generado por", report.memberEmail)
                StationDetailRow("Fecha", "${MessageTimeline.dayLabel(report.createdAt)}, ${MessageTimeline.timeLabel(report.createdAt)}")
                StationDetailRow("Contenido del reporte", report.content)
                if (state.loading || state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                state.error?.let { StationInlineError(it, onRetry = { model.load(report) }) }
                state.details?.let { details ->
                    Divider()
                    Text("Alertas del incidente", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    if (details.legacyUnlinked) {
                        Text("Este reporte anterior no tiene un incidente asociado. No es posible determinar qué alertas le corresponden.")
                        StationDetailRow("Usuario del reporte", report.userEmail)
                        when {
                            details.chatLookupUnavailable -> ConversationLookupError(enabled = !state.busy) { model.load(report) }
                            !details.chatId.isNullOrBlank() -> {
                                Button(onClick = { model.openConversation(report, null, onConversation) }, enabled = !state.busy,
                                    modifier = Modifier.fillMaxWidth()) { Text("Ver conversación") }
                                Text("Se abrirá cerca de la fecha del reporte.", style = MaterialTheme.typography.bodySmall)
                            }
                            else -> Text("No hay una conversación registrada con este usuario.")
                        }
                    } else {
                        Text(reportGroupLabel(details.alertCount, details.userCount))
                        if (details.alerts.isEmpty()) Text("Las alertas de este incidente no están disponibles.")
                        details.alerts.forEachIndexed { index, alert ->
                            OutlinedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("Alerta ${index + 1}", fontWeight = FontWeight.SemiBold)
                                    alert.userName?.takeIf { it.isNotBlank() }?.let { StationDetailRow("Usuario", it) }
                                    StationDetailRow("Correo", alert.userEmail)
                                    alert.createdAt?.let { StationDetailRow("Fecha de la alerta", "${MessageTimeline.dayLabel(it)}, ${MessageTimeline.timeLabel(it)}") }
                                    if (alert.images.isEmpty()) Text("Sin imagen adjunta.", style = MaterialTheme.typography.bodySmall)
                                    alert.images.forEachIndexed { imageIndex, url ->
                                        Text("Imagen ${imageIndex + 1}", style = MaterialTheme.typography.labelMedium)
                                        Image(rememberAsyncImagePainter(url), contentDescription = "Ampliar imagen adjunta de la alerta",
                                            modifier = Modifier.fillMaxWidth().height(180.dp).clickable { expandedImage = url }, contentScale = ContentScale.Fit)
                                    }
                                    when {
                                        alert.chatLookupUnavailable -> ConversationLookupError(enabled = !state.busy) { model.load(report) }
                                        !alert.chatId.isNullOrBlank() -> {
                                            Button(onClick = { model.openConversation(report, alert, onConversation) }, enabled = !state.busy,
                                                modifier = Modifier.fillMaxWidth()) {
                                                Text(if (state.busy && state.openingAlertId == alert.alertId) "Abriendo..." else "Ver conversación")
                                            }
                                            Text("Se abrirá cerca de la fecha de esta alerta.", style = MaterialTheme.typography.bodySmall)
                                        }
                                        else -> Text("No hay conversación registrada con este usuario.", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } })
    expandedImage?.let { ZoomableImageDialog(it, onDismiss = { expandedImage = null }) }
}

@Composable
private fun ConversationLookupError(enabled: Boolean, onRetry: () -> Unit) {
    Text("No se pudo consultar si existe una conversación. Las imágenes del reporte siguen disponibles.",
        style = MaterialTheme.typography.bodySmall)
    TextButton(onClick = onRetry, enabled = enabled) { Text("Reintentar consulta de conversación") }
}
