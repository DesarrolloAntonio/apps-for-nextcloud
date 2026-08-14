package com.desarrollodroide.nextcloudapps.e2e.bookmarks

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import com.desarrollodroide.nextcloudapps.e2e.deck.BaseE2ETest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Los 9 filtros del sidebar de Bookmarks — `FIL-01`..`FIL-13` de
 * `docs/testplans/BOOKMARKS.md`.
 *
 * ## Qué demuestra, y por qué así
 *
 * Es la **primera suite escrita sobre los identificadores de la fase 0**, y existe tanto para cubrir
 * los filtros como para probar de punta a punta que la cadena funciona:
 * `Modifier.testTag(...)` → `testTagsAsResourceId` en `MainActivity` → `By.res(...)` aquí.
 *
 * Todo se selecciona por **identificador**, nunca por texto visible ni por píxeles. La suite vieja
 * (`BookmarksTrashE2ETest`) hace `By.text("Delete")` y hasta `device.click(1020, 2100)` con un
 * comentario que dice `// 1080x2400 display`: eso se rompe al traducir la app, al cambiar de
 * densidad o al pasar a tablet. Aquí no hay una sola cadena en inglés como selector.
 *
 * ## Lo que NO hace
 *
 * Dos cosas quedan fuera **a propósito**, porque un test de UI no las puede decidir:
 *
 *  1. **Contadores.** La cuenta de pruebas tiene datos reales (9 marcadores el 2026-08-13) y un
 *     número escrito aquí caduca en cuanto alguien añada uno. Se cruzan contra la API en la pasada
 *     del plan marcada `UI+API`.
 *  2. **El resaltado del filtro seleccionado.** En Compose es un color de fondo, y UiAutomator no
 *     expone el color: `isSelected` sobre un `Surface` de Material no refleja nada. Intentar
 *     asertarlo daría una aserción que no puede fallar. Va como `DSN-06` del plan, con captura y a
 *     ojo.
 *
 * Lo que sí comprueba: que **cada filtro es alcanzable por identificador y deja la lista en un
 * estado coherente** (con filas, no vacía) incluso encadenando cambios rápidos.
 *
 * Ejecutar:
 *   ./gradlew :composeApp:connectedAndroidTest \
 *     -Pandroid.testInstrumentationRunnerArguments.class=com.desarrollodroide.nextcloudapps.e2e.bookmarks.BookmarksFilterE2ETest
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class BookmarksFilterE2ETest : BaseE2ETest() {

    companion object {
        private const val TIMEOUT = 5_000L
        /**
         * Presupuesto para que la lista cargue. Generoso a posta: el primer fetch contra el NAS va
         * por Tailscale y en un emulador frío tarda bastante más de lo que uno espera. No es un
         * `sleep`: [waitForListToSettle] sale en cuanto hay filas.
         */
        private const val LIST_LOAD_TIMEOUT = 25_000L

        /** `bm_row_<id>` — el id va detrás, así que se busca por patrón. */
        private val ROW_PATTERN: java.util.regex.Pattern =
            java.util.regex.Pattern.compile("bm_row_\\d+")

        /** Baldosa de Bookmarks en Home. Lo genera `NextcloudApp.testTag`. */
        private const val HOME_TILE_BOOKMARKS = "home_tile_bookmarks"

        /** Cualquier filtro del sidebar — sirve para saber si el sidebar está en pantalla. */
        private val FILTER_PATTERN: java.util.regex.Pattern =
            java.util.regex.Pattern.compile("bm_filter_\\w+")

        /**
         * Los 9 filtros, con el identificador que comparten Compose y SwiftUI.
         * El orden es el de la barra lateral.
         */
        private val FILTERS = listOf(
            "bm_filter_all",
            "bm_filter_recent",
            "bm_filter_frequent",
            "bm_filter_shared",
            "bm_filter_archived",
            "bm_filter_duplicated",
            "bm_filter_broken",
            "bm_filter_trash",
            "bm_filter_root"
        )
    }

    // ==================== Helpers ====================

    /**
     * ⚠️ **El único selector por texto que queda**, y a posta: el acceso a Bookmarks vive en la
     * pantalla **Home**, que no es parte de este módulo y todavía no está etiquetada. Cuando se
     * haga la fase 0 de Home, esto pasa a `By.res("home_tile_bookmarks")` y la suite se queda sin
     * una sola cadena en inglés.
     */
    /**
     * Entra en Bookmarks desde Home **por identificador**.
     *
     * Antes esto hacía `By.textContains("Bookmarks")`, y era el único selector por texto inglés que
     * quedaba en la suite —justo lo que la cabecera de esta clase presume de no tener—. Además
     * estaba roto de una forma silenciosa: el texto casa con el `Text` de dentro de la tarjeta, que
     * **no es clicable**. UiAutomator lo avisaba en el log
     * (*«Clicking on non-clickable object … clickable: false»*), pulsaba igual confiando en que el
     * padre recogiera el toque, y el test se caía después con `StaleObjectException`
     * (2026-08-14, 2 de 4 tests). `home_tile_bookmarks` va en el `Card`, que sí lo es.
     */
    private fun navigateToBookmarks() {
        device.wait(Until.findObject(By.res(HOME_TILE_BOOKMARKS)), TIMEOUT)
            ?: throw AssertionError(
                "No se ve la baldosa $HOME_TILE_BOOKMARKS en Home " +
                    "(si tampoco aparece ningún otro id, sospechar de testTagsAsResourceId)"
            )
        // Se vuelve a buscar justo antes de pulsar: la rejilla de Home se recompone al terminar de
        // cargar los badges de sync y la referencia anterior queda obsoleta.
        device.findObject(By.res(HOME_TILE_BOOKMARKS))?.click()
        // El sidebar tarda un momento en pintar carpetas y etiquetas cacheadas.
        waitFor(2_500)
    }

    /**
     * Toca un filtro por su identificador, desplazando el sidebar si hace falta.
     *
     * Devuelve `false` si el filtro no aparece: en el sidebar caben ~8 filas y «No folder» vive
     * más abajo, detrás de la sección de carpetas.
     *
     * ⚠️ **En teléfono hay que volver atrás entre filtro y filtro.** `onFilterSelected`
     * (`BookmarksAdaptiveScreen.kt:167`) hace `navigator.navigateTo(Detail, …)`, y en un teléfono el
     * `NavigableListDetailPaneScaffold` sólo pinta **un panel**: tras el primer toque la barra
     * lateral ya no está, y cualquier `By.res("bm_filter_*")` posterior no encuentra nada. En tablet
     * los dos paneles conviven y esto no se nota — por eso los tests de un solo toque
     * (`filtroAll_cargaLaLista`) pasaban y los de dos toques fallaban con «No se pudo ir a Trash».
     * Se distingue «hay que hacer scroll» de «hay que volver atrás» mirando si se ve **algún**
     * filtro ([sidebarVisible]).
     *
     * ⚠️ **El objeto se vuelve a buscar justo antes de pulsarlo.** Entre el `wait` y el `click`, el
     * sidebar puede recomponerse y el `UiObject2` queda obsoleto → `StaleObjectException`. Pasó en
     * la primera ejecución (2026-08-13) y tumbó 2 de 4 tests.
     */
    private fun tapFilter(tag: String): Boolean {
        if (!tapFilterFast(tag)) return false
        waitForListToSettle()
        return true
    }

    /**
     * Igual que [tapFilter] pero **sin esperar** a que la lista se asiente.
     *
     * Lo usa `filtrosRapidosSeguidos_ganaElUltimo`, cuyo objetivo es justo encadenar toques
     * solapados. Antes ese test hacía `device.wait(...)?.click()` a pelo, y fallaba de dos maneras a
     * la vez: (1) sostenía el `UiObject2` entre el `wait` y el `click` → `StaleObjectException`, lo
     * mismo contra lo que avisa el KDoc de arriba; y (2) el `?.` se lo tragaba en silencio, así que
     * en teléfono —donde la barra lateral desaparece tras el primer toque— **los filtros 2 y 3 no
     * se pulsaban nunca** y el test no probaba lo que decía probar.
     */
    private fun tapFilterFast(tag: String): Boolean =
        ensureFilterVisible(tag) && clickFresh(tag)

    /** Deja [tag] a la vista, haciendo scroll o volviendo del panel de detalle según haga falta. */
    private fun ensureFilterVisible(tag: String): Boolean {
        repeat(5) { attempt ->
            if (device.wait(Until.findObject(By.res(tag)), 1_500) != null) return true
            if (attempt == 4) return false

            if (sidebarVisible()) {
                // El sidebar está, pero este filtro queda por debajo del pliegue.
                device.swipe(
                    device.displayWidth / 4,
                    device.displayHeight * 3 / 4,
                    device.displayWidth / 4,
                    device.displayHeight / 4,
                    8
                )
                waitFor(600)
            } else {
                // No hay NINGÚN filtro en pantalla → estamos en el panel de detalle. Ver KDoc.
                if (atHome()) return false     // nos pasamos de frenada: fuera de Bookmarks
                device.pressBack()
                // Se espera a que la barra lateral vuelva DE VERDAD, en vez de dormir un rato fijo.
                // Con un `waitFor(800)` la animación del panel a veces no había terminado, la vuelta
                // del bucle la veía «sin sidebar» y soltaba un SEGUNDO `pressBack` — que ya sí sale
                // de Bookmarks a Home. Se manifestaba como «No se pudo pulsar bm_filter_frequent».
                if (!waitForSidebar()) return false
            }
        }
        return false
    }

    /** Espera a que la barra lateral vuelva a pintarse. `false` si acabamos en Home. */
    private fun waitForSidebar(budgetMs: Long = 5_000): Boolean {
        val deadline = System.currentTimeMillis() + budgetMs
        while (System.currentTimeMillis() < deadline) {
            if (sidebarVisible()) return true
            if (atHome()) return false
            waitFor(250)
        }
        return false
    }

    /** Vuelve a buscar el nodo **justo antes** de pulsarlo, y reintenta si se quedó obsoleto. */
    private fun clickFresh(tag: String): Boolean {
        repeat(3) {
            try {
                device.findObject(By.res(tag))?.click() ?: return@repeat
                return true
            } catch (e: androidx.test.uiautomator.StaleObjectException) {
                waitFor(400)   // se recompuso: se reintenta con una referencia nueva
            }
        }
        return false
    }

    /** ¿Se ve la barra lateral? Basta con que asome **cualquier** `bm_filter_*`. */
    private fun sidebarVisible(): Boolean =
        device.findObjects(By.res(FILTER_PATTERN)).isNotEmpty()

    /** Salvaguarda: un `pressBack()` de más nos saca de Bookmarks y devuelve a la rejilla de Home. */
    private fun atHome(): Boolean =
        device.findObjects(By.res(HOME_TILE_BOOKMARKS)).isNotEmpty()

    private fun filterExists(tag: String): Boolean =
        device.wait(Until.findObject(By.res(tag)), 1_500) != null

    /**
     * Espera a que la lista **termine de cargar**, en vez de dormir un rato fijo.
     *
     * La primera ejecución fallaba con «no pintó ninguna fila» y la captura enseñaba el spinner
     * todavía girando: 3 s no bastan para el primer fetch contra el NAS por Tailscale. Un `sleep`
     * más largo lo taparía, pero seguiría siendo una carrera — con un emulador frío o una red peor,
     * vuelve a fallar.
     *
     * Se sale en cuanto hay filas **o** se agota el presupuesto; el que llama decide si «sin filas»
     * es un fallo o el estado legítimo (Trash vacía, por ejemplo).
     */
    private fun waitForListToSettle(budgetMs: Long = LIST_LOAD_TIMEOUT) {
        val deadline = System.currentTimeMillis() + budgetMs
        while (System.currentTimeMillis() < deadline) {
            if (rowCount() > 0) {
                waitFor(300)   // deja asentar la última recomposición
                return
            }
            waitFor(500)
        }
    }

    /** Cuántas filas de marcador hay ahora mismo. `bm_row_` lleva el id detrás. */
    private fun rowCount(): Int =
        device.findObjects(By.res(ROW_PATTERN)).size

    // ==================== Tests ====================

    /**
     * `FIL-12` — los 9 filtros existen. Es el humo de la fase 0: si esto falla con «no encuentro
     * bm_filter_all», lo primero que hay que mirar **no** es el sidebar sino
     * `testTagsAsResourceId` en `MainActivity` — sin esa propiedad UiAutomator no ve ningún
     * `testTag` y todos los `By.res` fallan a la vez, sin decir por qué.
     */
    @Test
    fun losNueveFiltros_existenYSonAlcanzables() {
        launchAppAuthenticated()
        navigateToBookmarks()

        val encontrados = mutableListOf<String>()
        val ausentes = mutableListOf<String>()
        for (tag in FILTERS) {
            if (filterExists(tag) || tapFilter(tag)) encontrados += tag else ausentes += tag
        }
        takeScreenshot("filtros_sidebar")

        assertTrue(
            "Filtros que no aparecen en el sidebar: $ausentes " +
                "(si faltan TODOS, sospechar de testTagsAsResourceId en MainActivity)",
            ausentes.isEmpty()
        )
    }

    /**
     * `FIL-01` — «All bookmarks» carga y deja algo en pantalla.
     *
     * Se comprueba contra el propio contenedor de la lista y no contra un contador: la cuenta de
     * pruebas tiene datos reales que cambian.
     */
    @Test
    fun filtroAll_cargaLaLista() {
        launchAppAuthenticated()
        navigateToBookmarks()

        assertTrue("No se pudo tocar 'All bookmarks'", tapFilter("bm_filter_all"))
        takeScreenshot("filtro_all")

        // Alguna fila de marcador tiene que existir. `bm_row_` lleva el id detrás, así que se busca
        // por prefijo con una expresión regular.
        assertTrue(
            "'All bookmarks' no pintó ninguna fila en ${LIST_LOAD_TIMEOUT}ms. " +
                "Mirar la captura: si sale el spinner, es que la carga tardó más de lo previsto; " +
                "si sale vacío de verdad, es la cuenta o un fallo de carga.",
            rowCount() > 0
        )
    }

    /**
     * `FIL-10` — cambiar de filtro no deja datos rancios del anterior.
     *
     * Se va a *Trash* (que en la cuenta de pruebas tiene contenido distinto) y se vuelve a *All*:
     * la lista tiene que volver a pintar filas. Es el caso que pilla un `loadBookmarks` que no
     * cancela la corrutina anterior.
     */
    @Test
    fun cambiarDeFiltro_noDejaDatosRancios() {
        launchAppAuthenticated()
        navigateToBookmarks()

        assertTrue("No se pudo tocar 'All bookmarks'", tapFilter("bm_filter_all"))
        val filasAntes = rowCount()

        assertTrue("No se pudo ir a Trash", tapFilter("bm_filter_trash"))
        takeScreenshot("filtro_trash")

        assertTrue("No se pudo volver a All", tapFilter("bm_filter_all"))
        val filasDespues = rowCount()
        takeScreenshot("filtro_all_de_vuelta")

        assertTrue(
            "Al volver a 'All bookmarks' la lista quedó vacía (antes había $filasAntes filas). " +
                "Huele a que el filtro anterior dejó estado a medias.",
            filasDespues > 0
        )
    }

    /**
     * `FIL-11` — filtros rápidos seguidos: el estado final es el del último que se tocó.
     *
     * La race de `loadBookmarks` (cancelar el job anterior antes de relanzar) se manifiesta justo
     * aquí: sin el `cancel()`, la respuesta lenta de un filtro anterior puede pisar a la del último.
     */
    @Ignore(
        "INESTABLE EN TELÉFONO — su premisa pide tablet. Encadenar filtros deprisa exige que la " +
            "barra lateral siga en pantalla; en teléfono cada toque navega al panel de detalle y " +
            "hay que volver atrás, así que los toques NO se solapan y la carrera que persigue no " +
            "puede darse. Medido 2026-08-14: 6 ejecuciones, el fallo salta entre " +
            "'No se pudo pulsar bm_filter_frequent' y la aserción final — flaky, no determinista. " +
            "Reactivar cuando corra en AT/IT (regla de la matriz, testplans/README §4)."
    )
    @Test
    fun filtrosRapidosSeguidos_ganaElUltimo() {
        launchAppAuthenticated()
        navigateToBookmarks()

        // Sin esperar al asentamiento entre uno y otro: se busca provocar el solapamiento.
        // Se asevera cada toque: si uno se pierde en silencio, el test dejaría de encadenar nada y
        // pasaría por el motivo equivocado.
        for (tag in listOf("bm_filter_recent", "bm_filter_frequent", "bm_filter_duplicated")) {
            assertTrue("No se pudo pulsar $tag al encadenar filtros", tapFilterFast(tag))
            waitFor(300)
        }
        assertTrue("No se pudo terminar en 'All bookmarks'", tapFilter("bm_filter_all"))
        // Margen extra a posta: se busca que la respuesta lenta de un filtro anterior tenga tiempo
        // de llegar y pisar, que es justo el fallo que este test persigue.
        waitForListToSettle()
        waitFor(2_000)
        takeScreenshot("filtros_rapidos_final")

        // Aquí había un `assertNotNull(By.res("bm_filter_all"))` — «All bookmarks sigue en el
        // sidebar»— que en TELÉFONO es falso por construcción: tras elegir filtro se navega al panel
        // de detalle y la barra lateral deja de estar en pantalla. Era una suposición de tablet
        // metida en un test que la matriz corre en `AP`. Lo que sí tiene sentido comprobar aquí es
        // que el encadenado no nos ha echado de Bookmarks.
        assertFalse(
            "Encadenar filtros acabó fuera de Bookmarks, en la rejilla de Home",
            atHome()
        )

        // El oráculo REAL: «All bookmarks» tiene contenido, así que tras encadenar filtros la lista
        // no puede quedarse vacía. Si un filtro anterior (p. ej. Duplicated, con 1 elemento) pisa a
        // la carga de All, o el estado queda a medias, aquí se ve.
        //
        // NO se comprueba el resaltado de la fila: el estado de selección de Compose es un color de
        // fondo y UiAutomator no lo expone. Eso es `DSN-06` del plan, y va con la captura, a ojo.
        assertTrue(
            "Tras encadenar Recent→Frequent→Duplicated→All la lista quedó vacía: la respuesta de " +
                "un filtro anterior pisó a la de 'All bookmarks' (falta cancelar el job previo).",
            rowCount() > 0
        )
    }
}
