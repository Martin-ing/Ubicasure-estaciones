package com.example.proyecto_ubicasure.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.proyecto_ubicasure.viewModels.ChatUserProfileState

@Composable
fun ChatUserInfoDialog(state: ChatUserProfileState, onDismiss: () -> Unit, onRetry: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, shape = RoundedCornerShape(24.dp),
        icon = { Icon(Icons.Default.Person, contentDescription = null) },
        title = { Text("Información del usuario") },
        text = {
            val profile = state.profile
            when {
                state.loading -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                profile != null -> Column(Modifier.fillMaxWidth().heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    StationDetailRow("Nombre completo", profile.fullName.orEmpty())
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        Column(Modifier.weight(1f)) {
                            StationDetailRow("Edad", profile.age?.let { "$it años" }.orEmpty())
                        }
                        Column(Modifier.weight(1f)) {
                            StationDetailRow("Tipo de sangre", profile.bloodType.orEmpty())
                        }
                    }
                    StationDetailRow("Fecha de nacimiento", profile.birthDate.orEmpty())
                    Divider()
                    StationDetailRow("Teléfono", profile.phone.orEmpty())
                    StationDetailRow("Correo electrónico", profile.email.orEmpty())
                    if (!profile.telegramUsername.isNullOrBlank()) {
                        StationDetailRow("Telegram", profile.telegramUsername)
                    }
                    UserReliabilityBadge(profile.reliability)
                }
                else -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    StationInlineError(state.error ?: "No se pudo consultar la información del usuario.", onRetry)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } })
}
