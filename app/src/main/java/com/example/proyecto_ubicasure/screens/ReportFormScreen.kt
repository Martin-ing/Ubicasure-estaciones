package com.example.proyecto_ubicasure.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavController
import com.example.proyecto_ubicasure.login.UserPreferences
import com.example.proyecto_ubicasure.viewModels.ReportFormViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportFormScreen(
    navController: NavController
) {
    val context = LocalContext.current
    val userPrefs = remember { UserPreferences(context) }

    val viewModel: ReportFormViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                ReportFormViewModel(userPrefs)
            }
        }
    )

    val station by userPrefs.station.collectAsState(initial = "")
    val memberCode by userPrefs.code.collectAsState(initial = "")

    var userEmail by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }

    var isTruthful by remember {
        mutableStateOf<Boolean?>(null)
    }

    val state by viewModel.state.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(
        state.successMessage,
        state.errorMessage
    ) {
        state.successMessage?.let {
            snackbarHostState.showSnackbar(it)
            navController.popBackStack()
        }

        state.errorMessage?.let {
            snackbarHostState.showSnackbar(it)
        }
    }

    Scaffold(
        snackbarHost = {
            SnackbarHost(snackbarHostState)
        }
    ) { innerPadding ->

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            Text(
                text = "Nuevo Reporte",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 24.dp)
            )

            OutlinedTextField(
                value = userEmail,
                onValueChange = { userEmail = it },
                label = {
                    Text("Correo del usuario atendido")
                },
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email
                ),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = content,
                onValueChange = { content = it },
                label = {
                    Text("Contenido del reporte")
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp),
                maxLines = 8
            )

            Spacer(modifier = Modifier.height(24.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {

                Text(
                    text = "¿El reporte fue verídico?",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {

                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = isTruthful == true,
                            onClick = {
                                isTruthful = true
                            }
                        )

                        Text(
                            text = "Sí",
                            fontSize = 16.sp
                        )
                    }

                    Spacer(modifier = Modifier.width(32.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = isTruthful == false,
                            onClick = {
                                isTruthful = false
                            }
                        )

                        Text(
                            text = "No",
                            fontSize = 16.sp
                        )
                    }
                }
            }
            Spacer(
                modifier = Modifier.height(24.dp)
            )

            Button(
                onClick = {

                    val truthfulValue = isTruthful
                        ?: return@Button

                    viewModel.sendReport(
                        stationName = station,
                        memberEmail = memberCode.trim(),
                        userEmail = userEmail.trim(),
                        content = content.trim(),
                        isTruthful = truthfulValue
                    )
                },
                modifier = Modifier.fillMaxWidth(),

                enabled =
                    !state.isLoading &&
                            station.isNotBlank() &&
                            memberCode.isNotBlank() &&
                            userEmail.isNotBlank() &&
                            content.isNotBlank() &&
                            isTruthful != null
            ) {

                if (state.isLoading) {

                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp
                    )

                } else {

                    Text("Enviar reporte")
                }
            }

            Spacer(
                modifier = Modifier.height(16.dp)
            )

            TextButton(
                onClick = {
                    navController.popBackStack()
                },
                enabled = !state.isLoading
            ) {
                Text("Cancelar")
            }
        }
    }
}