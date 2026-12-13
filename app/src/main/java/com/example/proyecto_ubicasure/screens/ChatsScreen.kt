package com.example.proyecto_ubicasure.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.proyecto_ubicasure.viewModels.MessageTimeline
import android.net.Uri
import androidx.compose.ui.platform.LocalContext
import com.example.proyecto_ubicasure.login.UserPreferences
import com.example.proyecto_ubicasure.viewModels.ChatViewModel
import com.example.proyecto_ubicasure.nav.messagesRoute

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(navController: NavController? = null, chatViewModel: ChatViewModel = viewModel(),
    userPrefs: UserPreferences = UserPreferences(LocalContext.current)) {
    val station by userPrefs.station.collectAsState(initial = "")
    val stationId by userPrefs.stationId.collectAsState(initial = 0L)
    val chats by chatViewModel.chats.collectAsState()
    val loading by chatViewModel.loading.collectAsState()
    val error by chatViewModel.error.collectAsState()
    val lifecycle = remember(navController) { navController?.getBackStackEntry("chat")?.lifecycle }
    ChatUpdatesEffect("$stationId:$station", lifecycle, {
        if (station.isNotBlank() && stationId > 0L) chatViewModel.loadChats(station, stationId)
    }, chatViewModel::stopListening)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Chats", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = { navController?.popBackStack() }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Regresar")
                    }
                },
                actions = {
                    IconButton(onClick = chatViewModel::refreshChats, enabled = !loading) {
                        Icon(Icons.Default.Refresh, contentDescription = "Actualizar chats")
                    }
                }
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            when {
                loading && chats.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                chats.isEmpty() -> Column(
                    Modifier.fillMaxSize().padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                        Icon(Icons.Default.ChatBubble, contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(22.dp).size(36.dp))
                    }
                    Spacer(Modifier.height(20.dp))
                    Text(if (error == null) "Todavía no tienes chats" else "No pudimos cargar tus chats",
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center)
                    Spacer(Modifier.height(10.dp))
                    Text(error ?: "Aquí aparecerán tus conversaciones con los usuarios atendidos.",
                        style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(20.dp))
                    if (error != null) Button(onClick = chatViewModel::refreshChats) { Text("Intentar de nuevo") }
                    else OutlinedButton(onClick = { navController?.popBackStack() }) { Text("Volver al mapa") }
                }
                else -> {
                    if (error != null) Surface(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                        color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(error.orEmpty(), color = MaterialTheme.colorScheme.onErrorContainer)
                            TextButton(onClick = chatViewModel::refreshChats) { Text("Reintentar") }
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Text("Conversaciones con usuarios", style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 4.dp))
                        }
                        items(chats, key = { it.id }) { chat ->
                            val chatStation = chat.users.getOrNull(1)?.takeIf { it.isNotBlank() } ?: station
                            val userName = chat.displayName(station)
                            ChatItem(userName = userName, lastMessage = chat.preview(chatStation),
                                activityTime = MessageTimeline.chatTimeLabel(chat.lastMessage?.timestamp),
                                onClick = { navController?.navigate(
                                    messagesRoute(chat.id, chatStation, chat.userEmail(station), userName)) {
                                    launchSingleTop = true
                                } })
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatItem(userName: String, onClick: () -> Unit,
    lastMessage: String = "Abre la conversación", activityTime: String = "") {
    OutlinedCard(onClick = onClick, modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                Icon(Icons.Default.Person, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(13.dp).size(25.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(userName, modifier = Modifier.weight(1f), maxLines = 2,
                        overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold)
                    if (activityTime.isNotEmpty()) Text(activityTime,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 3.dp))
                }
                Text(lastMessage, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
    }
}
