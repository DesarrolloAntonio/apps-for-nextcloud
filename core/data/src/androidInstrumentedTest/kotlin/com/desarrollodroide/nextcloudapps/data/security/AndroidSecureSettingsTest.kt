package com.desarrollodroide.nextcloudapps.data.security

import android.content.Context
import androidx.core.content.edit
import androidx.security.crypto.MasterKey
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.security.KeyStore

/** With the real Keystore: what matters is what the phone does when its key is not the one of the file. */
class AndroidSecureSettingsTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    @After
    fun startWithNothing() {
        context.deleteSharedPreferences("secure_credentials")
        deleteKey()
    }

    private fun deleteKey() =
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(MasterKey.DEFAULT_MASTER_KEY_ALIAS)

    @Test
    fun whatIsSavedIsStillThereTheNextTime() {
        AndroidSecureSettings(context).putString("session", "secret")

        assertEquals("secret", AndroidSecureSettings(context).getString("session"))
    }

    /** A cloned phone brings the file and not the key: the app closed every time it was opened. */
    @Test
    fun withoutItsKeyTheStoreStartsAgain() {
        AndroidSecureSettings(context).putString("session", "secret")
        deleteKey()

        val settings = AndroidSecureSettings(context)

        assertNull(settings.getString("session"))
        settings.putString("session", "another")
        assertEquals("another", AndroidSecureSettings(context).getString("session"))
    }

    @Test
    fun aDamagedStoreStartsAgain() {
        context.getSharedPreferences("secure_credentials", Context.MODE_PRIVATE).edit(commit = true) {
            putString("__androidx_security_crypto_encrypted_prefs_key_keyset__", "0011")
            putString("__androidx_security_crypto_encrypted_prefs_value_keyset__", "0011")
        }

        val settings = AndroidSecureSettings(context)

        assertNull(settings.getString("session"))
        settings.putString("session", "secret")
        assertEquals("secret", AndroidSecureSettings(context).getString("session"))
    }
}
