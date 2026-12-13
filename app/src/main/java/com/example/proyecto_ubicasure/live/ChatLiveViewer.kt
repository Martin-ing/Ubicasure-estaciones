package com.example.proyecto_ubicasure.live

import android.content.Context
import com.example.proyecto_ubicasure.login.UserPreferences
import com.example.proyecto_ubicasure.network.StationBackend
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import org.webrtc.IceCandidate
import org.webrtc.PeerConnection
import java.util.concurrent.TimeUnit

internal data class ChatLiveViewerState(
    val messageId: String? = null,
    val preview: RemoteLivePreview? = null,
    val connected: Boolean = false,
    val endedMessages: Set<String> = emptySet(),
    val error: String? = null,
)

internal class ChatLiveViewer(context: Context, private val chatId: String, private val prefs: UserPreferences) {
    private class Session(val messageId: String) {
        var timeout: Job? = null
        var authWatcher: Job? = null
        var resources: WebRtcViewerResources? = null
        var socket: WebSocket? = null
        var viewerId: String? = null
        var peer: WebRtcReceivePeer? = null
    }

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(ChatLiveViewerState())
    val state = _state.asStateFlow()
    private var current: Session? = null

    fun watch(messageId: String) {
        if (messageId.isBlank() || current?.messageId == messageId || messageId in _state.value.endedMessages) return
        stop()
        val session = Session(messageId)
        current = session
        _state.value = _state.value.copy(messageId = messageId, error = null)
        startTimeout(session)
        scope.launch {
            try {
                val authorization = withTimeout(10_000) { prefs.getAuthorizationHeader() }
                if (current !== session) return@launch
                session.authWatcher = scope.launch {
                    try {
                        prefs.session.first { !it.isSignedIn || "Bearer ${it.token}" != authorization }
                        finish(session, error = "La sesión del miembro cambió.")
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        finish(session, error = "No se pudo verificar la sesión de la estación.")
                    }
                }
                // Release any resource that finishes opening after the viewer has left the chat.
                withContext(NonCancellable) {
                    val resources = withContext(Dispatchers.IO) { WebRtcViewerResources.open(appContext) }
                    if (current === session) {
                        session.resources = resources
                        connect(session, authorization)
                    } else {
                        withContext(Dispatchers.IO) { resources.close() }
                    }
                }
            } catch (_: TimeoutCancellationException) {
                finish(session, error = "No se pudo verificar la sesión de la estación.")
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                finish(session, error = "No se pudo abrir el directo. Comprueba tu conexión y vuelve a intentarlo.")
            } catch (_: LinkageError) {
                finish(session, error = "El video en vivo no está disponible en este dispositivo.")
            }
        }
    }

    fun stop() {
        current?.let { finish(it) }
    }

    fun endFromHistory(messageId: String) {
        current?.takeIf { it.messageId == messageId }?.let { finish(it, ended = true) }
    }

    fun close() {
        stop()
        scope.cancel()
    }

    fun clearError() {
        _state.value = _state.value.copy(error = null)
    }

    private fun connect(session: Session, authorization: String) {
        val url = StationBackend.BASE_URL.toHttpUrl().newBuilder()
            .addPathSegment("chats").addPathSegment(chatId).addPathSegment("live")
            .addQueryParameter("role", "viewer").addQueryParameter("sessionId", session.messageId)
            .build()
        val request = Request.Builder().url(url).header("Authorization", authorization).build()
        session.socket = websocketClient.newWebSocket(request, object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) = dispatch(session) {
                try {
                    handleSignal(session, JSONObject(text))
                } catch (_: Exception) {
                    finish(session, error = "No se pudo establecer la conexión de video.")
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                dispatch(session) { finish(session, error = "Se cerró el directo. Puedes volver a intentarlo.") }
            }

            override fun onFailure(webSocket: WebSocket, error: Throwable, response: Response?) {
                val status = response?.code
                response?.body?.close()
                dispatch(session) {
                    val message = when (status) {
                        401, 403 -> "Tu sesión no tiene acceso a este directo."
                        404 -> "El servicio de video no está disponible para este chat."
                        else -> "Se perdió la conexión de video. Puedes volver a intentarlo."
                    }
                    finish(session, error = message)
                }
            }
        })
    }

    private fun handleSignal(session: Session, signal: JSONObject) {
        val type = signal.getString("type")
        if (type == "live.ended") {
            if (signal.optString("messageId") == session.messageId) finish(session, ended = true)
            return
        }
        if (type == "live.error") {
            finish(session, error = signal.optString("message", "No se pudo abrir el directo."))
            return
        }

        val viewerId = signal.optString("viewerId")
        if (type == "live.ready") {
            check(signal.getString("role") == "viewer" && signal.getString("messageId") == session.messageId)
            check(viewerId.isNotBlank() && session.viewerId == null)
            openPeer(session, viewerId, parseIceServers(signal.getJSONArray("iceServers")))
        } else if (viewerId.isNotBlank() && viewerId == session.viewerId) {
            when (type) {
                "live.offer" -> session.peer?.acceptOffer(signal.getString("sdp"))
                "live.ice" -> {
                    val mid = if (signal.isNull("sdpMid")) null else signal.getString("sdpMid")
                    session.peer?.addRemoteIce(IceCandidate(mid, signal.getInt("sdpMLineIndex"), signal.getString("candidate")))
                }
            }
        }
    }

    private fun openPeer(session: Session, viewerId: String, servers: List<PeerConnection.IceServer>) {
        session.viewerId = viewerId
        session.peer = WebRtcReceivePeer(
            resources = requireNotNull(session.resources),
            iceServers = servers,
            sendAnswer = { sdp -> send(session, event("live.answer", viewerId).put("sdp", sdp)) },
            sendIce = { candidate ->
                send(session, event("live.ice", viewerId)
                    .put("candidate", candidate.sdp)
                    .put("sdpMid", candidate.sdpMid ?: JSONObject.NULL)
                    .put("sdpMLineIndex", candidate.sdpMLineIndex))
            },
            onVideo = { preview -> _state.value = _state.value.copy(preview = preview) },
            onState = { peerState ->
                when (peerState) {
                    PeerConnection.PeerConnectionState.CONNECTED -> {
                        session.timeout?.cancel()
                        _state.value = _state.value.copy(connected = true)
                    }
                    PeerConnection.PeerConnectionState.DISCONNECTED -> {
                        _state.value = _state.value.copy(connected = false)
                        startTimeout(session)
                    }
                    PeerConnection.PeerConnectionState.FAILED -> finish(session, error = "No se pudo recibir el video.")
                    else -> Unit
                }
            },
            onError = { finish(session, error = "No se pudo recibir el video.") },
        )
    }

    private fun startTimeout(session: Session) {
        session.timeout?.cancel()
        session.timeout = scope.launch {
            delay(30_000)
            finish(session, error = "El directo tardó demasiado en conectar. Inténtalo de nuevo.")
        }
    }

    private fun send(session: Session, signal: JSONObject) {
        if (current === session && session.socket?.send(signal.toString()) != true) {
            finish(session, error = "Se perdió la conexión de video.")
        }
    }

    private fun dispatch(session: Session, action: () -> Unit) {
        scope.launch { if (current === session) action() }
    }

    private fun finish(session: Session, ended: Boolean = false, error: String? = null) {
        if (current !== session) return
        current = null
        session.timeout?.cancel()
        session.authWatcher?.cancel()
        session.socket?.close(1000, "viewer_left")
        session.peer?.close()
        session.resources?.let { resources ->
            scope.launch(NonCancellable + Dispatchers.IO) { resources.close() }
        }
        val previous = _state.value
        val endedMessages = if (ended) previous.endedMessages + session.messageId else previous.endedMessages
        _state.value = ChatLiveViewerState(endedMessages = endedMessages, error = error)
    }

    private fun event(type: String, viewerId: String) =
        JSONObject().put("type", type).put("viewerId", viewerId)

    private fun parseIceServers(array: JSONArray): List<PeerConnection.IceServer> =
        (0 until array.length()).map { index ->
            val entry = array.getJSONObject(index)
            val urls = entry.getJSONArray("urls")
            PeerConnection.IceServer.builder((0 until urls.length()).map(urls::getString))
                .setUsername(entry.optString("username"))
                .setPassword(entry.optString("credential"))
                .createIceServer()
        }

    companion object {
        private val websocketClient by lazy {
            StationBackend.client.newBuilder()
                .callTimeout(0, TimeUnit.MILLISECONDS)
                .pingInterval(10, TimeUnit.SECONDS)
                .build()
        }
    }
}
