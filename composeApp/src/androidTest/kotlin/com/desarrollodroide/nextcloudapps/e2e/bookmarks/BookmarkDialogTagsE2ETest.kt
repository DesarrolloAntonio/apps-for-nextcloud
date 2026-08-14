package com.desarrollodroide.nextcloudapps.e2e.bookmarks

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
 * Comprueba que los `testTag` de dentro de un **diálogo** son visibles para UiAutomator.
 *
 * ## Por qué existe este test y no sólo los de la feature
 *
 * El 2026-08-14, al automatizar el menú de tarjeta de Deck, salió esto: un `DropdownMenu` se dibuja
 * en su **propio `Popup`**, que tiene su propia raíz de composición, así que la propiedad
 * `testTagsAsResourceId` que `MainActivity` pone en el Box de la app **no llega dentro**. Los
 * `testTag` estaban puestos, el menú se veía perfecto en la captura del test, y aun así **todos**
 * los `By.res` fallaban a la vez — exactamente el mismo síntoma que si faltara la propiedad global,
 * que es lo que lo hace caro de diagnosticar.
 *
 * Un `AlertDialog` usa `Dialog`, que también abre raíz propia. O sea que los ~7 diálogos de
 * Bookmarks que se etiquetaron en la fase 0 **podían estar igual de inalcanzables** sin que nadie
 * lo supiera, porque ninguna suite los tocaba todavía.
 *
 * Este test es el canario: si vuelve a aparecer un contenedor con raíz propia sin exponer los tags,
 * salta aquí y no dentro del test de una feature, donde se confunde con un fallo del producto.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class BookmarkDialogTagsE2ETest : BaseE2ETest() {

    private companion object {
        const val TIMEOUT = 10_000L
        const val HOME_TILE_BOOKMARKS = "home_tile_bookmarks"
        const val FAB = "bm_fab_add"

        /** Campos del diálogo de crear marcador, todos dentro del `Dialog`. */
        val DIALOG_TAGS = listOf(
            "bm_dlg_create_bookmark_url",
            "bm_dlg_create_bookmark_title",
            "bm_dlg_create_bookmark_cancel"
        )
    }

    @Test
    fun losTagsDeUnDialogoSonAlcanzables() {
        launchAppAuthenticated()

        assertNotNull(
            "No se ve la baldosa de Bookmarks en Home",
            device.wait(Until.findObject(By.res(HOME_TILE_BOOKMARKS)), TIMEOUT)
        )
        device.findObject(By.res(HOME_TILE_BOOKMARKS))?.click()

        // En teléfono, al entrar en Bookmarks se ve la BARRA LATERAL, y el FAB vive en el panel de
        // contenido: hay que elegir un filtro para llegar a él. En tablet los dos paneles conviven
        // y este paso sobra, pero no molesta.
        assertNotNull(
            "No se ve el filtro 'All bookmarks' en el sidebar",
            device.wait(Until.findObject(By.res("bm_filter_all")), TIMEOUT)
        )
        device.findObject(By.res("bm_filter_all"))?.click()

        assertNotNull(
            "No se ve el FAB de añadir marcador ($FAB)",
            device.wait(Until.findObject(By.res(FAB)), TIMEOUT)
        )
        device.findObject(By.res(FAB))?.click()

        val faltan = DIALOG_TAGS.filter { device.wait(Until.findObject(By.res(it)), 3_000) == null }
        takeScreenshot("dialogo_crear_marcador")

        assertTrue(
            "El diálogo de crear marcador no expone estos identificadores: $faltan. " +
                "Si faltan TODOS y en la captura el diálogo se ve bien, es la trampa del Popup: " +
                "hay que aplicar `Modifier.exposeTestTags()` al contenido del diálogo.",
            faltan.isEmpty()
        )
    }
}
