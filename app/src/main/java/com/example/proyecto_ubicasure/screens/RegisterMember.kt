package com.example.proyecto_ubicasure.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavController
import com.example.proyecto_ubicasure.viewModels.RegisterMemberViewModel

@Composable
fun RegisterMemberScreen(navController: NavController) {
    val context = LocalContext.current

    val viewModel: RegisterMemberViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                RegisterMemberViewModel(context)
            }
        }
    )

    val state by viewModel.state.collectAsState()

    var email by remember { mutableStateOf("") }
    var fullName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {

        Text(
            text = "Registrar nuevo miembro",
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(24.dp))

        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("Correo electrónico") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = fullName,
            onValueChange = { fullName = it },
            label = { Text("Nombre completo") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it },
            label = { Text("Teléfono") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = {
                viewModel.registerMember(
                    email = email,
                    fullName = fullName,
                    phone = phone
                )
            },
            enabled = !state.isLoading,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
        ) {

            if (state.isLoading) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(24.dp)
                )
            } else {
                Text("Registrar")
            }
        }

        state.errorMessage?.let { error ->
            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = error,
                color = Color.Red,
                fontWeight = FontWeight.Medium
            )
        }
    }
    state.generatedCode?.let { code ->

        AlertDialog(
            onDismissRequest = {},

            title = {
                Text(
                    text = "Miembro registrado",
                    fontWeight = FontWeight.Bold
                )
            },

            text = {
                Column {

                    Text(
                        text = "El miembro fue registrado correctamente."
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "Su key de acceso es:",
                        fontWeight = FontWeight.Medium
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = code,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "Guarda o comparte esta key ahora. " +
                                "Por seguridad, no podrá consultarse nuevamente."
                    )
                }
            },

            confirmButton = {
                Button(
                    onClick = {
                        navController.popBackStack()
                    }
                ) {
                    Text("Entendido")
                }
            }
        )
    }
}