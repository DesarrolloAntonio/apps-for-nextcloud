package com.desarrollodroide.nextcloudapps.e2e.notes

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import com.desarrollodroide.nextcloudapps.e2e.deck.BaseE2ETest
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * El recorrido completo del editor de Notes: crear, guardar, reabrir, editar y borrar. Notes no
 * tenía ni un test de UI.
 *
 * ⚠️ **Lo que este test NO prueba: `QA-A2-02`.** Ese fallo —escribir rápido perdía y desordenaba
 * letras, «RAPIDO0123456789» acababa en «RAPDO034679…1I», y eso llegaba al servidor— se midió a
 * mano en el emulador el 2026-09-12 y se arregló haciendo que mande el campo mientras tiene el
 * foco. Pero **no he conseguido reproducirlo desde instrumentación**: con el arreglo revertido, ni
 * `UiObject2.text = …` (pone el texto de una vez), ni `input text` en ráfaga, ni una ráfaga justo
 * cuando salta el autoguardado lo hacen fallar. Así que este test se queda como cobertura del
 * recorrido, no como red de ese fallo: un test que documenta un bug y pasa igual es un test que
 * miente (`docs/testplans/README.md`).
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class NotesEditorE2ETest : BaseE2ETest() {

    private companion object {
        const val TIMEOUT = 10_000L
        const val RAFAGA = "RAPIDO0123456789"
    }

    @Test
    fun crearEditarYBorrarUnaNota() {
        launchAppAuthenticated()

        device.wait(Until.findObject(By.res("home_tile_notes")), TIMEOUT)?.click()
            ?: throw AssertionError("No se ve la baldosa de Notes en Home")
        device.wait(Until.hasObject(By.textContains("Search notes")), TIMEOUT)

        // Nota propia, para no tocar las del usuario ni las fixtures QA_.
        val titulo = "TYPE_${System.currentTimeMillis() % 1_000_000}"
        device.wait(Until.findObject(By.descContains("New note")), TIMEOUT)?.click()
            ?: throw AssertionError("No se ve el botón de nota nueva")
        device.waitForIdle(1_000)
        device.wait(Until.findObjects(By.clazz("android.widget.EditText")), TIMEOUT)
        device.findObjects(By.clazz("android.widget.EditText")).first().text = titulo
        device.findObjects(By.clazz("android.widget.EditText")).last().text = "base"
        device.waitForIdle(500)
        device.findObject(By.desc("Save note"))?.click()
        device.waitForIdle(2_000)

        // Y se vuelve a abrir: el fallo necesita una nota EXISTENTE, con su fila en Room emitiendo
        // mientras se escribe. En una nota nueva el editor todavía no está atado a ninguna.
        device.wait(Until.findObject(By.textContains(titulo)), TIMEOUT)?.click()
            ?: throw AssertionError("La nota «$titulo» no aparece en la lista")
        device.waitForIdle(1_500)
        device.wait(Until.findObject(By.desc("Edit")), TIMEOUT)?.click()
        device.waitForIdle(1_000)

        val cuerpo = device.wait(Until.findObjects(By.clazz("android.widget.EditText")), TIMEOUT)?.last()
        assertNotNull("El editor no tiene campo de cuerpo", cuerpo)
        cuerpo!!.click()
        device.waitForIdle(500)
        // `UiObject2.text = …` pone el texto de una vez (ACTION_SET_TEXT) y NO reproduce el fallo:
        // hace falta la ráfaga de teclas, que es lo que manda `input text`.
        device.executeShellCommand("input keyevent KEYCODE_MOVE_END")
        // Primera ráfaga, esperar a que salte el autoguardado (2 s) y, JUSTO entonces, la segunda:
        // el fallo necesita que llegue un estado del ViewModel mientras se escribe.
        device.executeShellCommand("input text PRIMERA")
        Thread.sleep(2_300)
        device.executeShellCommand("input text $RAFAGA")
        device.waitForIdle(2_000)

        val escrito = device.findObjects(By.clazz("android.widget.EditText")).last().text.orEmpty()
        try {
            assertTrue(
                "Lo escrito no está en el editor: «$escrito» debería contener «$RAFAGA»",
                escrito.contains(RAFAGA)
            )
        } finally {
            // Limpieza: borrar la nota recién creada, con su confirmación.
            device.findObject(By.desc("Delete note"))?.click()
            device.waitForIdle(1_000)
            confirmDialog("Delete")
            device.waitForIdle(2_000)
        }
    }
}
