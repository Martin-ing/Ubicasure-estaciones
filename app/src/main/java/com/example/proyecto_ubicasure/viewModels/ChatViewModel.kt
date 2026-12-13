package com.example.proyecto_ubicasure.viewModels

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.proyecto_ubicasure.network.StationBackend
import com.example.proyecto_ubicasure.login.UserPreferences
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path
import retrofit2.http.Query

interface ChatApiService {
    @GET("chats/getByUsername/{username}")
    suspend fun getChatsByUsername(@Header("Authorization") authorization: String, @Path("username") username: String, @Query("stationId") stationId: Long): List<Chat>

    @GET("messages/getByChat/{chatId}")
    suspend fun getHistory(@Header("Authorization") authorization: String, @Path("chatId") chatId: String): List<Message>
}

class ChatViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = UserPreferences(application)
    private val api = Retrofit.Builder().client(StationBackend.client).baseUrl(StationBackend.BASE_URL)
        .addConverterFactory(GsonConverterFactory.create()).build().create(ChatApiService::class.java)
    private val db = FirebaseFirestore.getInstance()
    private var listener: ListenerRegistration? = null
    private var stationListener: ListenerRegistration? = null
    private var polling: Job? = null
    private var request: Job? = null
    private var generation = 0
    private var station: String? = null
    private var stationId = 0L
    private var previousStation: Pair<String, Long>? = null
    private var refreshPending = false
    private val legacyChats = mutableMapOf<String, Chat>()
    private val _chats = MutableStateFlow<List<Chat>>(emptyList())
    val chats: StateFlow<List<Chat>> = _chats
    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    fun loadChats(username: String, stationId: Long) {
        stopListening()
        if (username.isBlank() || stationId <= 0L) {
            _chats.value = emptyList()
            return
        }
        val identity = username to stationId
        if (previousStation != identity) {
            _chats.value = emptyList()
            legacyChats.clear()
        }
        previousStation = identity
        station = username
        this.stationId = stationId
        val current = generation
        refreshChats()
        // La escucha avisa de cambios. El REST conserva el filtro por stationId,
        // incluyendo la resolución de chats antiguos que solo guardaban el nombre.
        listener = db.collection("chats").whereArrayContains("users", username)
            .addSnapshotListener { snapshot, error ->
                if (current != generation) return@addSnapshotListener
                if (error != null) startPolling(current)
                else if (snapshot != null && !snapshot.metadata.isFromCache) refreshChats()
            }
        stationListener = db.collection("chats").whereEqualTo("stationId", stationId)
            .addSnapshotListener { snapshot, error ->
                if (current != generation) return@addSnapshotListener
                if (error != null) startPolling(current)
                else if (snapshot != null && !snapshot.metadata.isFromCache) refreshChats()
            }
    }

    fun refreshChats() {
        if (station == null) return
        if (request?.isActive == true) {
            refreshPending = true
            return
        }
        val current = generation
        val name = station ?: return
        val id = stationId
        _loading.value = _chats.value.isEmpty()
        _error.value = null
        request = viewModelScope.launch {
            do {
                refreshPending = false
                try {
                    val response = api.getChatsByUsername(prefs.getAuthorizationHeader(), name, id).filter { it.activeStation != false }
                    val chats = enrichLegacyChats(response, name, current)
                    if (current == generation) {
                        _chats.value = MessageTimeline.orderedChats(chats, name)
                        _error.value = null
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: HttpException) {
                    if (current == generation) {
                        if (error.code() == 404) {
                            _chats.value = emptyList()
                            _error.value = null
                        } else _error.value = "No se pudieron cargar los chats. Intenta de nuevo."
                    }
                } catch (_: Exception) {
                    if (current == generation) _error.value = "No se pudieron actualizar los chats. Revisa tu conexión."
                } finally {
                    if (current == generation) _loading.value = false
                }
            } while (refreshPending && current == generation)
        }
    }

    private suspend fun enrichLegacyChats(chats: List<Chat>, station: String, current: Int): List<Chat> = coroutineScope {
        val permits = Semaphore(4)
        chats.map { chat -> async {
            val cached = legacyChats[chat.id]
            val merged = chat.copy(userName = chat.userName?.takeIf { it.isNotBlank() } ?: cached?.userName,
                lastMessage = chat.lastMessage ?: cached?.lastMessage)
            val needsName = merged.displayName(station) == merged.userEmail(station)
            if (cached != null || (!needsName && merged.lastMessage != null)) merged
            else permits.withPermit {
                try {
                    val enriched = merged.withHistory(api.getHistory(prefs.getAuthorizationHeader(), chat.id), station)
                    if (current == generation) legacyChats[chat.id] = enriched
                    enriched
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    // Un historial antiguo no debe impedir mostrar el resto de chats.
                    merged
                }
            }
        } }.awaitAll()
    }

    private fun startPolling(current: Int) {
        if (polling?.isActive == true) return
        polling = viewModelScope.launch {
            while (current == generation) {
                refreshChats()
                delay(10_000L)
            }
        }
    }

    fun stopListening() {
        generation++
        listener?.remove()
        listener = null
        stationListener?.remove()
        stationListener = null
        request?.cancel()
        request = null
        polling?.cancel()
        polling = null
        station = null
        refreshPending = false
        _loading.value = false
    }

    override fun onCleared() {
        stopListening()
        super.onCleared()
    }
}
