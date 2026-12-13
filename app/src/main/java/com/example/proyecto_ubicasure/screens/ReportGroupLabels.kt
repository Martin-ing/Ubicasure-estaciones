package com.example.proyecto_ubicasure.screens

internal fun reportGroupLabel(alertCount: Int, userCount: Int): String =
    "$alertCount ${if (alertCount == 1) "alerta" else "alertas"} de $userCount ${if (userCount == 1) "usuario" else "usuarios"}"
