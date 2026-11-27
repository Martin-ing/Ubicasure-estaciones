package com.example.proyecto_ubicasure.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.proyecto_ubicasure.login.UserPreferences
import com.example.proyecto_ubicasure.viewModels.Member
import com.example.proyecto_ubicasure.viewModels.MembersViewModel
import com.example.proyecto_ubicasure.viewModels.MembersViewModelFactory

@Composable
fun MembersScreen(navController: NavController) {
    val context = LocalContext.current
    val userPrefs = remember(context) { UserPreferences(context.applicationContext) }
    val model: MembersViewModel = viewModel(factory = MembersViewModelFactory(userPrefs))
    val stationId by userPrefs.stationId.collectAsState(initial = 0L)
    val station by userPrefs.station.collectAsState(initial = "")
    val position by userPrefs.position.collectAsState(initial = "")
    val state by model.state.collectAsState()
    var memberToEdit by remember { mutableStateOf<Member?>(null) }
    val canManage = position == "Jefe de Estacion"
    val busy = state.isLoading || state.resettingEmail != null || state.updatingEmail != null
    val lifecycle = remember(navController) { navController.getBackStackEntry("members").lifecycle }
    ChatUpdatesEffect(stationId.toString(), lifecycle,
        onStart = { if (stationId > 0L) model.fetchMembers(stationId) }, onStop = {})

    Scaffold(topBar = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { StationPageHeader("Miembros", onBack = { navController.popBackStack() }) }
            IconButton(onClick = { model.fetchMembers(stationId) }, enabled = !busy && stationId > 0L,
                modifier = Modifier.statusBarsPadding().padding(end = 12.dp)) {
                Icon(Icons.Default.Refresh, contentDescription = "Actualizar miembros")
            }
        }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (station.isNotBlank()) Text(station, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            StationActionButton("Registrar nuevo miembro", Icons.Default.PersonAdd,
                onClick = { navController.navigate("register_member") }, enabled = canManage && !busy,
                supportingText = "Crea su cuenta y genera una clave de acceso")
            if (!canManage) Text("El jefe de estación puede registrar y editar miembros.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            state.resetError?.let { StationInlineError(it) }
            when {
                state.isLoading -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                state.error != null -> StationEmptyState(Icons.Default.Group, "No pudimos cargar los miembros",
                    state.error.orEmpty(), Modifier.weight(1f), "Reintentar", { model.fetchMembers(stationId) })
                state.members.isEmpty() -> StationEmptyState(Icons.Default.Group, "Todavía no hay miembros",
                    "Los miembros registrados en tu estación aparecerán aquí.", Modifier.weight(1f))
                else -> LazyColumn(modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item { Text("${state.members.size} miembros de la estación",
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    items(state.members, key = { it.email }) { member ->
                        MemberCard(member, isResetting = state.resettingEmail == member.email,
                            canEdit = canManage, actionsEnabled = !busy,
                            onResetCode = { model.resetCode(member.email) }, onEdit = { memberToEdit = member })
                    }
                }
            }
        }
    }
    state.generatedCode?.let { code ->
        AlertDialog(onDismissRequest = model::clearGeneratedCode, shape = RoundedCornerShape(24.dp),
            icon = { Icon(Icons.Default.Key, contentDescription = null) },
            title = { Text("Nueva clave de acceso") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("La clave anterior fue invalidada. Guarda o comparte esta nueva clave ahora, ya que no podrá consultarse nuevamente.")
                    SelectionContainer { Text(code, style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) }
                }
            },
            confirmButton = { Button(onClick = model::clearGeneratedCode) { Text("Entendido") } })
    }
    memberToEdit?.let { member ->
        EditMemberDialog(member, isLoading = state.updatingEmail == member.email,
            error = state.updateError, onDismiss = { memberToEdit = null },
            onSave = { fullName, phone ->
                model.updateMember(member.email, fullName, phone, stationId, onSuccess = { memberToEdit = null })
            })
    }
}

@Composable
fun MemberCard(member: Member, isResetting: Boolean, canEdit: Boolean,
    onResetCode: () -> Unit, onEdit: () -> Unit, actionsEnabled: Boolean = true) {
    OutlinedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                    Icon(Icons.Default.Person, contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.padding(13.dp).size(24.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(member.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(member.email, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)) {
                Text(member.position, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            StationDetailRow("Teléfono", member.phone)
            if (canEdit) {
                Divider(color = MaterialTheme.colorScheme.outlineVariant)
                OutlinedButton(onClick = onResetCode, enabled = actionsEnabled && !isResetting,
                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    if (isResetting) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (isResetting) "Generando clave..." else "Generar nueva clave")
                }
                TextButton(onClick = onEdit, enabled = actionsEnabled, modifier = Modifier.align(Alignment.End)) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Editar miembro")
                }
            }
        }
    }
}

@Composable
fun EditMemberDialog(member: Member, isLoading: Boolean, error: String?, onDismiss: () -> Unit,
    onSave: (fullName: String, phone: String) -> Unit) {
    var fullName by remember(member) { mutableStateOf(member.fullName) }
    var phone by remember(member) { mutableStateOf(member.phone) }
    AlertDialog(onDismissRequest = { if (!isLoading) onDismiss() }, shape = RoundedCornerShape(24.dp),
        icon = { Icon(Icons.Default.Edit, contentDescription = null) },
        title = { Text("Editar miembro", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                StationDetailRow("Correo electrónico", member.email)
                OutlinedTextField(fullName, { fullName = it }, label = { Text("Nombre completo") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !isLoading,
                    shape = RoundedCornerShape(12.dp))
                OutlinedTextField(phone, { phone = it }, label = { Text("Teléfono") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !isLoading,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), shape = RoundedCornerShape(12.dp))
                if (error != null) StationInlineError(error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !isLoading) { Text("Cancelar") } },
        confirmButton = {
            Button(onClick = { onSave(fullName.trim(), phone.trim()) },
                enabled = !isLoading && fullName.isNotBlank() && phone.isNotBlank()) {
                if (isLoading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary)
                else Text("Guardar")
            }
        })
}
