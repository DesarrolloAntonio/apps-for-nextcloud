package com.desarrollodroide.nextcloudapps.data.security

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.applicationContext
import java.security.KeyStore

private const val FILE_NAME = "secure_credentials"

/**
 * Android implementation using EncryptedSharedPreferences.
 * Data is encrypted using AES-256 with keys stored in Android Keystore.
 *
 * The key never leaves the phone and some updates lose it, so a phone cloned with the tool of its maker may have the
 * file and not the key. What it had cannot be read any more: it is started again, with nobody signed in, instead of
 * closing the app every time it is opened.
 */
class AndroidSecureSettings(private val context: Context) : SecureSettings {

    private val logger = Logger.withTag("AndroidSecureSettings")

    /** `null` if not even a new one can be created: then nothing is remembered, and [putString] says so. */
    private val sharedPreferences: SharedPreferences? = openOrStartAgain()

    private fun openOrStartAgain(): SharedPreferences? {
        // Twice, because the Keystore fails at times for no reason, and starting again costs the session.
        repeat(2) {
            try {
                return open()
            } catch (e: Exception) {
                logger.e(e) { "Could not open the secure store" }
            }
        }
        return try {
            // Emptied, not deleted: a write still on its way to the disk would bring the deleted file back.
            context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE).edit(commit = true) { clear() }
            KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(MasterKey.DEFAULT_MASTER_KEY_ALIAS)
            open()
        } catch (e: Exception) {
            logger.e(e) { "Could not create a new secure store" }
            null
        }
    }

    private fun open(): SharedPreferences = EncryptedSharedPreferences.create(
        context,
        FILE_NAME,
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    override fun putString(key: String, value: String) {
        val preferences = checkNotNull(sharedPreferences) { "The secure store of the device is not available" }
        preferences.edit { putString(key, value) }
    }

    override fun getString(key: String): String? = try {
        sharedPreferences?.getString(key, null)
    } catch (e: Exception) {
        logger.e(e) { "Could not read $key" }
        null
    }

    override fun remove(key: String) {
        sharedPreferences?.edit { remove(key) }
    }
}

actual fun createSecureSettings(): SecureSettings = AndroidSecureSettings(applicationContext())
