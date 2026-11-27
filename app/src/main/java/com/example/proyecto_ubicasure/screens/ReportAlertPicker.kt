package com.example.proyecto_ubicasure.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.proyecto_ubicasure.viewModels.ReportCandidate
import com.example.proyecto_ubicasure.viewModels.MessageTimeline

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportAlertPicker(candidates: List<ReportCandidate>, loading: Boolean, error: String?,
    onSelect: (ReportCandidate) -> Unit, onDismiss: () -> Unit, onRetry: () -> Unit) {
    var search by remember { mutableStateOf("") }
    val filtered = candidates.filter {
        it.userEmail.contains(search.trim(), ignoreCase = true) ||
            it.userName.orEmpty().contains(search.trim(), ignoreCase = true)
    }
    AlertDialog(onDismissRequest = onDismiss, shape = RoundedCornerShape(24.dp),
        title = { Text("Seleccionar alerta atendida") },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(search, { search = it }, modifier = Modifier.fillMaxWidth(),
                    label = { Text("Nombre o correo") }, singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) }, shape = RoundedCornerShape(12.dp))
                when {
                    loading -> Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    error != null -> StationInlineError(error, onRetry)
                    filtered.isEmpty() -> Text(if (candidates.isEmpty())
                        "No hay alertas atendidas disponibles en tu estación."
                        else "No se encontraron alertas con esos datos.", style = MaterialTheme.typography.bodyMedium)
                    else -> LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(filtered, key = { it.alertId }) { alert ->
                            OutlinedCard(onClick = { onSelect(alert) }, modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Alerta atendida", fontWeight = FontWeight.SemiBold)
                                    Text(alert.userName?.takeIf { it.isNotBlank() } ?: alert.userEmail,
                                        style = MaterialTheme.typography.bodyMedium)
                                    if (!alert.userName.isNullOrBlank()) Text(alert.userEmail,
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(if (alert.hasImages) "Con imagen adjunta" else "Sin imagen adjunta",
                                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                    alert.createdAt?.let { Text("${MessageTimeline.dayLabel(it)}, ${MessageTimeline.timeLabel(it)}", style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } })
}
