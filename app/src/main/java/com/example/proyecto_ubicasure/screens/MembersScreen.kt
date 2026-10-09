package com.example.proyecto_ubicasure.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.navigation.NavController
import com.example.proyecto_ubicasure.login.UserPreferences
import com.example.proyecto_ubicasure.viewModels.Member
import com.example.proyecto_ubicasure.viewModels.MembersViewModel
import com.example.proyecto_ubicasure.viewModels.MembersViewModelFactory

@Composable
fun MembersScreen(
    navController: NavController
) {
    val context = LocalContext.current
    val userPrefs = remember { UserPreferences(context) }
    val viewModel: MembersViewModel = viewModel(
        factory = MembersViewModelFactory(userPrefs)
    )
    val station by userPrefs.station.collectAsState(initial = "")
    val position by userPrefs.position.collectAsState(initial = "")

    val state by viewModel.state.collectAsState()
    var memberToEdit by remember {
        mutableStateOf<Member?>(null)
    }

    LaunchedEffect(station) {
        if (station.isNotEmpty()) {
            viewModel.fetchMembers(station)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Miembros",
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 24.dp)
        )

        Button(
            onClick = { navController.navigate("register_member") },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFFD9D9D9),
                contentColor = Color.Black
            ),
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp)
        ) {
            Text(
                text = "Generar clave para nuevo miembro",
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))
        
        when {
            state.isLoading -> {
                CircularProgressIndicator()
            }
            state.error != null -> {
                Text(
                    text = state.error!!,
                    color = Color.Red,
                    fontWeight = FontWeight.Medium
                )
            }
            state.members.isEmpty() -> {
                Text("No hay miembros registrados para esta estación.")
            }
            else -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(state.members) { member ->

                        MemberCard(
                            member = member,
                            isResetting = state.resettingEmail == member.email,
                            canEdit = position == "Jefe de Estacion",

                            onResetCode = {
                                viewModel.resetCode(member.email)
                            },

                            onEdit = {
                                memberToEdit = member
                            }
                        )
                    }
                }
            }
        }
    }
    state.generatedCode?.let { code ->

        AlertDialog(
            onDismissRequest = {
                viewModel.clearGeneratedCode()
            },
            title = {
                Text("Nueva key generada")
            },
            text = {
                Column {
                    Text(
                        "La key anterior ha sido invalidada. " +
                                "Guarda o comparte esta nueva key ahora, " +
                                "ya que no podrá consultarse nuevamente."
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = code,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearGeneratedCode()
                    }
                ) {
                    Text("Entendido")
                }
            }
        )
    }

    memberToEdit?.let { member ->

        EditMemberDialog(
            member = member,

            isLoading =
                state.updatingEmail == member.email,

            error = state.updateError,

            onDismiss = {
                memberToEdit = null
            },

            onSave = { fullName, phone, newStation ->

                viewModel.updateMember(
                    email = member.email,
                    fullName = fullName,
                    phone = phone,
                    station = member.station,
                    currentStation = station,

                    onSuccess = {
                        memberToEdit = null
                    }
                )
            }
        )
    }
}

@Composable
fun MemberCard(
    member: Member,
    isResetting: Boolean,
    canEdit: Boolean,
    onResetCode: () -> Unit,
    onEdit: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color.White
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = 4.dp
        ),
        border = BorderStroke(1.dp, Color.LightGray)
    ) {

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {

            Text(
                text = member.fullName,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = member.email,
                fontSize = 14.sp,
                color = Color.Gray
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Teléfono: ${member.phone}",
                fontSize = 14.sp
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = member.position,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = member.station,
                fontSize = 14.sp
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (canEdit) {

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {

                    Button(
                        onClick = onResetCode,
                        enabled = !isResetting,
                        modifier = Modifier.weight(1f)
                    ) {

                        if (isResetting) {

                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )

                        } else {

                            Text(
                                text = "Generar nueva key",
                                fontSize = 12.sp
                            )
                        }
                    }

                    Button(
                        onClick = onEdit,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Editar miembro",
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EditMemberDialog(
    member: Member,
    isLoading: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSave: (
        fullName: String,
        phone: String,
        station: String
    ) -> Unit
) {

    var fullName by remember(member) {
        mutableStateOf(member.fullName)
    }

    var phone by remember(member) {
        mutableStateOf(member.phone)
    }

    var station by remember(member) {
        mutableStateOf(member.station)
    }

    AlertDialog(
        onDismissRequest = {
            if (!isLoading) {
                onDismiss()
            }
        },

        title = {
            Text(
                text = "Editar miembro",
                fontWeight = FontWeight.Bold
            )
        },

        text = {

            Column {

                Text(
                    text = "Correo electrónico",
                    fontWeight = FontWeight.Medium
                )

                Spacer(modifier = Modifier.height(4.dp))

                OutlinedTextField(
                    value = member.email,
                    onValueChange = {},
                    enabled = false,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = fullName,
                    onValueChange = {
                        fullName = it
                    },
                    label = {
                        Text("Nombre completo")
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = phone,
                    onValueChange = {
                        phone = it
                    },
                    label = {
                        Text("Teléfono")
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(12.dp))

                if (error != null) {

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = error,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 13.sp
                    )
                }
            }
        },

        dismissButton = {

            TextButton(
                onClick = onDismiss,
                enabled = !isLoading
            ) {
                Text("Cancelar")
            }
        },

        confirmButton = {

            Button(
                onClick = {
                    onSave(
                        fullName.trim(),
                        phone.trim(),
                        station.trim()
                    )
                },

                enabled =
                    !isLoading &&
                            fullName.isNotBlank() &&
                            phone.isNotBlank() &&
                            station.isNotBlank()
            ) {

                if (isLoading) {

                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )

                } else {

                    Text("Guardar")
                }
            }
        }
    )
}