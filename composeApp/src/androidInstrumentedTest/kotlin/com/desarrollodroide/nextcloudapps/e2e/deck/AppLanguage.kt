package com.desarrollodroide.nextcloudapps.e2e.deck

import android.app.LocaleManager
import android.os.Build
import android.os.LocaleList
import androidx.test.platform.app.InstrumentationRegistry

/** The tests look for the texts in English, so on a device in another language the app is put in English meanwhile. */
object AppLanguage {

    /** What the app had before, if it was changed. */
    private var previous: LocaleList? = null

    fun english() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        if (context.resources.configuration.locales[0].language == "en") return
        check(Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            "Below Android 13 an app can't have its own language: put the device in English"
        }
        val locales = context.getSystemService(LocaleManager::class.java)
        previous = locales.applicationLocales
        locales.applicationLocales = LocaleList.forLanguageTags("en-US")
    }

    fun restore() {
        val before = previous ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.getSystemService(LocaleManager::class.java).applicationLocales = before
        previous = null
    }
}
