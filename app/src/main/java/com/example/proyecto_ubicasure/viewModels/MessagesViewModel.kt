package com.example.proyecto_ubicasure.viewModels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.*

data class Message(
    val id: String = "",
    val sender: String = "",
    val data: String = "",
    val chatId: String = "",
    val timestamp: String = "",
    val type: String = "",
    val position: String = ""
)

interface MessagesApiService {

    @GET("messages/getByChat/{chatId}")
    suspend fun getMessagesByChat(@Path("chatId") chatId: String): List<Message>

    @POST("messages/")
    suspend fun sendMessage(@Body body: MessageRequest): MessageResponse

    @DELETE("chats/{chatId}")
    suspend fun deleteChat(@Path("chatId") chatId: String): DeleteResponse
}

// 📦 Requests / Responses
data class MessageRequest(
    val chatId: String,
    val sender: String,
    val type: String = "Texto",
    val position: String = "right",
    val data: String
)

data class MessageResponse(
    val success: Boolean,
    val message: String
)

data class DeleteResponse(
    val success: Boolean,
    val message: String
)

class MessagesViewModel : ViewModel() {

    private val retrofit = Retrofit.Builder()
        .baseUrl("https://ubicasure-back-402661808663.us-central1.run.app/")
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    private val api = retrofit.create(MessagesApiService::class.java)

    private val _messages = MutableStateFlow<List<Message>>(emptyList())
    val messages: StateFlow<List<Message>> = _messages

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _errorMsg = MutableStateFlow<String?>(null)
    val errorMsg: StateFlow<String?> = _errorMsg

    // 📥 Cargar mensajes
    fun loadMessages(chatId: String) {
        viewModelScope.launch {
            _isLoading.value = true
            _errorMsg.value = null
            try {
                val response = api.getMessagesByChat(chatId)
                _messages.value = response.sortedBy {
                    it.id.substringAfterLast("_").toIntOrNull() ?: Int.MAX_VALUE
                }
            } catch (e: Exception) {
                _errorMsg.value = "Error al cargar mensajes: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    // 📤 Enviar mensaje
    fun sendMessage(
        chatId: String,
        sender: String,
        text: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val request = MessageRequest(chatId = chatId, sender = sender, data = text)
                val response = api.sendMessage(request)
                if (response.success) onSuccess() else onError(response.message)
            } catch (e: Exception) {
                onError(e.message ?: "Error al enviar mensaje")
            }
        }
    }

    fun deleteChat(chatId: String, onSuccess: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            try {
                val response = api.deleteChat(chatId)
                if (response.success) onSuccess() else onError(response.message)
            } catch (e: Exception) {
                onError(e.message ?: "Error al eliminar chat")
            }
        }
    }
}
