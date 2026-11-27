package com.example.proyecto_ubicasure.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavController
import com.example.proyecto_ubicasure.viewModels.RegisterMemberViewModel

@Composable
fun RegisterMemberScreen(navController: NavController) {
    val context = LocalContext.current
    val model: RegisterMemberViewModel = viewModel(factory = viewModelFactory {
        initializer { RegisterMemberViewModel(context) }
    })
    val state by model.state.collectAsState()
    var email by rememberSaveable { mutableStateOf("") }
    var fullName by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    BackHandler(enabled = state.isLoading || state.generatedCode != null) { }

    Scaffold(topBar = { StationPageHeader("Nuevo miembro", onBack = { navController.popBackStack() },
        enabled = !state.isLoading && state.generatedCode == null) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState())
            .padding(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Text("Registra a un miembro de tu estación y genera su clave de acceso.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            StationSectionCard("Datos del miembro", Icons.Default.PersonAdd) {
                OutlinedTextField(fullName, { fullName = it }, label = { Text("Nombre completo") },
                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                    modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !state.isLoading,
                    shape = RoundedCornerShape(12.dp))
                OutlinedTextField(email, { email = it }, label = { Text("Correo electrónico") },
                    leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !state.isLoading,
                    shape = RoundedCornerShape(12.dp))
                OutlinedTextField(phone, { phone = it }, label = { Text("Teléfono") },
                    leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    supportingText = { Text("8 dígitos, con +502 opcional") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !state.isLoading,
                    shape = RoundedCornerShape(12.dp))
            }
            state.errorMessage?.let { StationInlineError(it) }
            Button(onClick = { model.registerMember(email.trim(), fullName.trim(), phone.trim()) },
                enabled = !state.isLoading && email.isNotBlank() && fullName.isNotBlank() && phone.isNotBlank(),
                modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp), shape = RoundedCornerShape(12.dp)) {
                if (state.isLoading) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary)
                else {
                    Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Registrar y generar clave")
                }
            }
            TextButton(onClick = { navController.popBackStack() }, enabled = !state.isLoading,
                modifier = Modifier.fillMaxWidth()) { Text("Cancelar") }
        }
    }
    state.generatedCode?.let { code ->
        AlertDialog(onDismissRequest = {}, shape = RoundedCornerShape(24.dp),
            icon = { Icon(Icons.Default.Key, contentDescription = null) },
            title = { Text("Miembro registrado", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("El miembro fue registrado correctamente. Su clave de acceso es:")
                    SelectionContainer { Text(code, style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) }
                    Text("Guarda o comparte esta clave ahora. No podrá consultarse nuevamente.",
                        style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = { Button(onClick = { navController.popBackStack() }) { Text("Entendido") } })
    }
}
