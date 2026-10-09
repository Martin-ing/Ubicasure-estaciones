package com.example.proyecto_ubicasure.network

import com.google.gson.Gson
import com.google.gson.JsonElement
import java.net.URI

/** El endpoint existente responde 500 incluso cuando la cuenta ya está vinculada. */
fun isTelegramAlreadyLinked(httpCode: Int, errorBody: String?): Boolean {
    if (httpCode != 500 || errorBody == null) return false
    return runCatching {
        val body = Gson().fromJson(errorBody, JsonElement::class.java)
        val value = if (body != null && body.isJsonObject) body.asJsonObject.get("error") else null
        value != null && value.isJsonPrimitive && value.asJsonPrimitive.isString &&
            value.asString.trim() == "La cuenta de Telegram ya está vinculada."
    }.getOrDefault(false)
}

/** Solo admite el enlace HTTPS privado que genera el backend para el bot. */
fun parseTelegramLink(body: JsonElement?): String {
    require(body != null && body.isJsonObject) { "El servidor no devolvió el enlace de Telegram." }
    val obj = body.asJsonObject
    val success = obj.get("success")
    val value = obj.get("telegramLink")
    require(success != null && success.isJsonPrimitive && success.asJsonPrimitive.isBoolean && success.asBoolean &&
        value != null && value.isJsonPrimitive && value.asJsonPrimitive.isString) {
        "El servidor no devolvió el enlace de Telegram."
    }
    val link = value.asString
    val uri = runCatching { URI(link) }.getOrNull()
    require(uri != null && uri.scheme == "https" && uri.host == "t.me" &&
        uri.userInfo == null && uri.port == -1 && uri.fragment == null &&
        uri.rawPath.matches(Regex("/[A-Za-z0-9_]{5,32}")) &&
        uri.rawQuery?.matches(Regex("start=[A-Za-z0-9_-]{1,64}")) == true) {
        "El servidor devolvió un enlace de Telegram inválido."
    }
    return link
}
