package com.desarrollodroide.nextcloudapps.model

import kotlinx.serialization.Serializable

@Serializable
data class SavedCredentials(
    val serverUrl: String,
    val username: String,
    /**
     * COMMON-17: **siempre vacío desde 2026-07-29.** El repositorio lo borra al guardar y al leer.
     * Se conserva el campo para poder deserializar lo que ya haya en disco de versiones anteriores
     * (y limpiarlo). No lo repuebles: la contraseña primaria no debe vivir en el dispositivo.
     */
    val password: String = "",
    val rememberCredentials: Boolean = true
)
