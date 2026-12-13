package com.example.proyecto_ubicasure.viewModels

import com.google.gson.annotations.SerializedName

data class Chat(
    val id: String = "",
    val users: List<String> = emptyList(),
    val stationId: Long? = null,
    val userName: String? = null,
    val lastMessage: LastMessage? = null,
    @SerializedName("ActiveUser") val activeUser: Boolean? = null,
    @SerializedName("ActiveStation") val activeStation: Boolean? = null
) {
    // El nombre es solo de presentación. El correo sigue identificando al usuario.
    fun userEmail(station: String): String = users.firstOrNull { it.isNotBlank() && it != station }.orEmpty()

    fun displayName(station: String): String {
        val email = userEmail(station)
        return userName?.trim()?.takeIf { it.isNotEmpty() && it != email }
            ?: lastMessage?.takeIf { it.sender == email }?.senderName?.trim()
                ?.takeIf { it.isNotEmpty() && it != email }
            ?: email.ifBlank { "Usuario" }
    }

    fun preview(station: String): String {
        val text = when {
            lastMessage == null -> return "Abre la conversación"
            lastMessage.type.equals("Imagen", ignoreCase = true) -> "Imagen"
            else -> lastMessage.data?.trim()?.replace(Regex("\\s+"), " ")
                ?.takeIf { it.isNotEmpty() } ?: return "Abre la conversación"
        }
        return if (lastMessage?.sender == station) "Tú: $text" else text
    }

    fun withHistory(messages: List<Message>, station: String): Chat {
        val history = MessageTimeline.ordered(messages.filter { it.chatId == id })
        val email = userEmail(station)
        val name = userName?.takeIf { it.isNotBlank() && it != email }
            ?: history.lastOrNull { it.sender == email && it.senderName.isNotBlank() && it.senderName != email }?.senderName
        val last = lastMessage ?: history.lastOrNull()?.let {
            LastMessage(it.id, MessageTimeline.sequence(it), it.sender, it.senderName, it.type, it.timestamp, it.data)
        }
        return copy(userName = name, lastMessage = last)
    }
}

data class LastMessage(
    val id: String? = null,
    val sequence: Long? = null,
    val sender: String? = null,
    val senderName: String? = null,
    val type: String? = null,
    val timestamp: String? = null,
    val data: String? = null
)
