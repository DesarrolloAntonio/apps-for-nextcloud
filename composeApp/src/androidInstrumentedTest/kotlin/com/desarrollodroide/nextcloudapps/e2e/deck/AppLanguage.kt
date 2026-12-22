package com.desarrollodroide.nextcloudapps.e2e.deck

import android.app.LocaleManager
import android.content.Context
import android.os.Build
import android.os.LocaleList
import androidx.annotation.RequiresApi
import androidx.test.platform.app.InstrumentationRegistry

/** The tests look for the texts in English, so on a device in another language the app is put in English meanwhile. */
object AppLanguage {

    /** What the app had before, if it was changed. */
    private var previous: LocaleList? = null

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun shown() = context.resources.configuration.locales[0].language

    fun english() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            check(shown() == "en") { "Below Android 13 an app can't have its own language: put the device in English" }
            return
        }
        // Asked to the system: the resources of the app still have the language of before for a moment after a change.
        val current = context.locales().applicationLocales
        val language = if (current.isEmpty) context.locales().systemLocales[0].language else current[0].language
        if (language != "en") {
            previous = current
            context.locales().applicationLocales = LocaleList.forLanguageTags("en-US")
        }
        val limit = System.currentTimeMillis() + 5_000
        while (shown() != "en") {
            check(System.currentTimeMillis() < limit) { "The app has not changed to English" }
            Thread.sleep(100)
        }
    }

    fun restore() {
        val before = previous ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) context.locales().applicationLocales = before
        previous = null
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun Context.locales() = getSystemService(LocaleManager::class.java)
}
