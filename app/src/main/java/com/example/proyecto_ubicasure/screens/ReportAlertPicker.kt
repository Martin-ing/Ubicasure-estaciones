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
        it.entries.any { alert -> alert.userEmail.contains(search.trim(), ignoreCase = true) ||
            alert.userName.orEmpty().contains(search.trim(), ignoreCase = true) }
    }
    AlertDialog(onDismissRequest = onDismiss, shape = RoundedCornerShape(24.dp),
        title = { Text("Seleccionar incidente atendido") },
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
                        "No hay incidentes atendidos pendientes de reporte en tu estación."
                        else "No se encontraron incidentes con esos datos.", style = MaterialTheme.typography.bodyMedium)
                    else -> LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(filtered, key = { it.selectionKey }) { alert ->
                            OutlinedCard(onClick = { onSelect(alert) }, modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(if (alert.entries.size > 1) "Alerta combinada" else "Alerta individual", fontWeight = FontWeight.SemiBold)
                                    val people = alert.entries.distinctBy { it.userEmail.lowercase(java.util.Locale.ROOT) }
                                    Text(reportGroupLabel(alert.entries.size, people.size), style = MaterialTheme.typography.bodyMedium)
                                    Text(people.take(3).joinToString(", ") { it.userName?.takeIf(String::isNotBlank) ?: it.userEmail } +
                                        if (people.size > 3) " y ${people.size - 3} más" else "", style = MaterialTheme.typography.bodySmall)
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
