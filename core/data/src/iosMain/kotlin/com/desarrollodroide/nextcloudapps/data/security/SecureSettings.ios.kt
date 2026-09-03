package com.desarrollodroide.nextcloudapps.data.security

import co.touchlab.kermit.Logger
import com.russhwolf.settings.ExperimentalSettingsImplementation
import com.russhwolf.settings.KeychainSettings
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSUserDomainMask

/**
 * iOS implementation using Apple Keychain via multiplatform-settings.
 * Data is stored securely in the iOS Keychain with hardware-backed encryption.
 */
@OptIn(ExperimentalSettingsImplementation::class, ExperimentalForeignApi::class)
class IOSSecureSettings : SecureSettings {

    private val logger = Logger.withTag("IOSSecureSettings")
    private val keychainSettings = KeychainSettings(service = "com.desarrollodroide.nextcloudapps.credentials")

    init {
        limpiaSiEsInstalacionNueva()
    }

    /**
     * En iOS el llavero **sobrevive a borrar la app**: el contenedor de datos se va (las bases de
     * Room incluidas) pero las credenciales siguen ahí, así que al reinstalar la app arrancaba ya
     * logueada, con la sesión de quien la tuviera antes y sin bases de datos. En Android no pasa
     * —`EncryptedSharedPreferences` vive dentro de los datos de la app— así que además las dos
     * plataformas no se comportaban igual. Medido en el simulador el 2026-09-03.
     *
     * `NSUserDefaults` sí se borra con la app, así que su ausencia es la señal de «instalación
     * nueva»: se vacía el llavero **una sola vez** y se deja la marca.
     *
     * La marca sola no basta: quien ya tiene la app instalada tampoco la tiene, y actualizar no
     * puede desloguearle. Por eso se mira además si queda alguna base de Room en `Documents` — si
     * la hay, esto es una actualización y sólo se pone la marca. Borrar la app se lleva las bases
     * y el `NSUserDefaults` a la vez, así que las dos señales sólo faltan juntas en una
     * instalación de cero.
     *
     * La decisión en sí vive en [LimpiezaDeLlavero], en `commonMain`, porque aquí —`iosMain`— no
     * hay tests. Esto de abajo es sólo leer las dos señales y actuar.
     */
    private fun limpiaSiEsInstalacionNueva() {
        val defaults = NSUserDefaults.standardUserDefaults
        val hayMarca = defaults.boolForKey(CLAVE_YA_INSTALADA)
        // Sin `return` temprano a propósito: quien decide es `hayQueVaciar` y nadie más, para que lo
        // que se prueba sea lo que corre. Leer el directorio una vez por arranque no se nota.
        if (LimpiezaDeLlavero.hayQueVaciar(hayMarca, quedanDatosDeUnaInstalacionAnterior())) {
            try {
                keychainSettings.clear()
                logger.i { "Instalación nueva: llavero vaciado" }
            } catch (e: Exception) {
                logger.e(e) { "No se pudo vaciar el llavero en una instalación nueva" }
            }
        }
        defaults.setBool(true, CLAVE_YA_INSTALADA)
    }

    /** ¿Hay alguna base de Room en `Documents`? Entonces la app ya estaba instalada. */
    private fun quedanDatosDeUnaInstalacionAnterior(): Boolean {
        val documentos = NSSearchPathForDirectoriesInDomains(
            directory = NSDocumentDirectory,
            domainMask = NSUserDomainMask,
            expandTilde = true
        ).firstOrNull() as? String ?: return false
        val contenido = NSFileManager.defaultManager
            .contentsOfDirectoryAtPath(documentos, null)
            .orEmpty()
        return contenido.any { (it as? String)?.endsWith("_database.db") == true }
    }

    override fun putString(key: String, value: String) {
        logger.d { "putString called - key: $key, value length: ${value.length}" }
        try {
            keychainSettings.putString(key, value)
            logger.d { "putString SUCCESS for key: $key" }
        } catch (e: Exception) {
            logger.e(e) { "putString FAILED for key: $key" }
        }
    }

    override fun getString(key: String): String? {
        logger.d { "getString called - key: $key" }
        return try {
            val result = keychainSettings.getStringOrNull(key)
            logger.d { "getString result for $key: ${if (result != null) "found (length: ${result.length})" else "null"}" }
            result
        } catch (e: Exception) {
            logger.e(e) { "getString FAILED for key: $key" }
            null
        }
    }

    override fun remove(key: String) {
        logger.d { "remove called - key: $key" }
        keychainSettings.remove(key)
    }

    override fun clear() {
        logger.d { "clear called" }
        keychainSettings.clear()
    }

    private companion object {
        const val CLAVE_YA_INSTALADA = "com.desarrollodroide.nextcloudapps.keychain.instalada"
    }
}

actual fun createSecureSettings(): SecureSettings {
    return IOSSecureSettings()
}
