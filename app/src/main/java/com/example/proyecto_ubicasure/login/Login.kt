package com.example.proyecto_ubicasure.login

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(navController: NavController) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val userPrefs = remember { UserPreferences(context) }

    val loginViewModel: LoginViewModel = viewModel(
        factory = LoginViewModelFactory(userPrefs)
    )

    var code by remember { mutableStateOf("") }
    val loginState by loginViewModel.loginState.collectAsState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(loginState) {
        if (loginState == "success") {
            navController.navigate("home") {
                popUpTo("login") { inclusive = true }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "Ubicasure",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(32.dp))
            OutlinedTextField(
                value = code,
                onValueChange = {
                    if (it.length <= 6) code = it.filter { c -> c.isDigit() }
                },
                label = { Text("Código de 6 dígitos") },
                singleLine = true
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = {
                    scope.launch { loginViewModel.login(code) }
                },
                enabled = code.length == 6 && loginState != "loading"
            ) {
                Text(if (loginState == "loading") "Ingresando..." else "Ingresar")
            }

            if (loginState == "error" || loginState == "missing_station") {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = if (loginState == "missing_station") "No se pudo identificar tu estación. Contacta al administrador." else "Código inválido o error de conexión.",
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
