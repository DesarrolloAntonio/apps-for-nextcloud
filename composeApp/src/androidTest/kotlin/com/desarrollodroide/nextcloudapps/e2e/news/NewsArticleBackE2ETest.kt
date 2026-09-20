package com.desarrollodroide.nextcloudapps.e2e.news

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.Until
import com.desarrollodroide.nextcloudapps.e2e.deck.BaseE2ETest
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * QA17-06-01 — el Atrás del sistema desde un artículo vuelve a la lista, como la flecha de la pantalla.
 *
 * Medido el 2026-09-18: en el teléfono llevaba a la barra lateral de feeds —saltándose la lista, que
 * había que volver a abrir— y en la tablet en horizontal sacaba de News. La flecha usa `PopLatest`; el
 * Atrás del sistema caía en el `PopUntilScaffoldValueChange` del scaffold, y la lista y el artículo
 * son los dos «detalle», así que se los llevaba por delante a los dos.
 *
 * Usa «Starred»: en la cuenta de pruebas todos los destacados están leídos, así que abrir uno no
 * escribe nada en el servidor. News no tiene `testTag`: se selecciona por texto y descripción.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class NewsArticleBackE2ETest : BaseE2ETest() {

    private companion object {
        const val TIMEOUT = 10_000L
        const val SYNC_TIMEOUT = 120_000L

        /** El separador autor · fecha de cada fila: sólo existe en la lista de artículos. */
        val LISTA = By.textContains(" · ")
        val ARTICULO = By.desc("Next article")
    }

    @After
    fun volverAVertical() {
        device.setOrientationNatural()
        device.unfreezeRotation()
    }

    /** La lista se recompone mientras llega la sincronización: un nodo encontrado puede quedar viejo. */
    private fun pulsar(selector: BySelector) {
        try {
            device.findObject(selector)?.click()
        } catch (_: StaleObjectException) {
            waitFor(500)
        }
    }

    /** Abre el primer destacado: en la cuenta de pruebas todos están leídos, así que no escribe nada. */
    private fun abrirArticuloDestacado() {
        // En vertical el teléfono tiene un panel: es lo que suponen las comprobaciones de abajo. Se fuerza
        // antes de arrancar, por si el device viene girado de otra prueba.
        device.setOrientationNatural()
        launchAppAuthenticated()
        assertNotNull("No se ve la baldosa de News", device.wait(Until.findObject(By.text("News")), TIMEOUT))
        device.findObject(By.text("News"))?.click()

        // La primera sincronización de una instalación nueva recompone la barra lateral mientras llega, y un
        // toque en «Starred» puede caer en otra fila (medido: abrió un feed real y un artículo sin leer, que
        // se habría marcado leído). Se espera a que acabe y se comprueba dónde se está antes de abrir nada.
        assertNotNull("No se ve «Starred»", device.wait(Until.findObject(By.text("Starred")), SYNC_TIMEOUT))
        device.wait(Until.gone(By.textStartsWith("Syncing feeds")), SYNC_TIMEOUT)
        pulsar(By.text("Starred"))
        assertTrue("La lista de destacados no trajo artículos", device.wait(Until.hasObject(LISTA), TIMEOUT))
        assertTrue(
            "No se está en «Starred» (teléfono: la barra lateral debería haberse ido); no se abre nada",
            device.hasObject(By.text("Starred")) && !device.hasObject(By.text("QUICK ACCESS"))
        )

        for (intento in 1..3) {
            pulsar(LISTA)
            if (device.wait(Until.hasObject(ARTICULO), 4_000)) break
        }
        assertTrue("No se abrió el artículo", device.hasObject(ARTICULO))
    }

    @Test
    fun atrasDelSistemaDesdeUnArticulo_vuelveALaLista() {
        abrirArticuloDestacado()

        device.pressBack()
        // La lista sola no basta: el panel que se va sigue en el árbol mientras dura la animación
        // (medido con el artículo). En el teléfono, volver a la lista es verla SIN la barra lateral.
        // Y hay que sondear: con una espera fija de 1,5 s la comprobación caía dentro de la transición
        // y decía que no, mientras la captura de la línea siguiente ya enseñaba la lista.
        var volvio = false
        val limite = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < limite && !volvio) {
            volvio = device.hasObject(LISTA) && !device.hasObject(By.text("QUICK ACCESS"))
            if (!volvio) waitFor(250)
        }
        takeScreenshot("news_atras_desde_articulo")

        // No se comprueba que el artículo ya no esté: su panel sigue en el árbol de accesibilidad
        // mientras dura la animación de salida (medido: con la barra lateral ya en pantalla).
        assertTrue(
            "El Atrás del sistema no volvió a la lista de artículos (fue a la barra lateral o fuera de News)",
            volvio
        )
    }

    /**
     * QA17-06-02 — girar con un artículo abierto no lo sustituye.
     *
     * En vertical el teléfono tiene un panel y en horizontal dos (914 dp), así que girar cruza a modo
     * expandido y disparaba la auto-selección del primer feed sin leer: se llevaba por delante el
     * artículo abierto y el filtro «Starred» (medido el 2026-09-20 en tablet y en teléfono).
     */
    @Test
    fun girarConUnArticuloAbierto_noLoSustituyeLaAutoSeleccion() {
        abrirArticuloDestacado()

        device.setOrientationLeft()
        waitFor(3_000)
        takeScreenshot("news_giro_con_articulo")

        assertTrue(
            "Al girar, la auto-selección se llevó por delante el artículo abierto",
            device.wait(Until.hasObject(ARTICULO), 5_000)
        )
    }

    /**
     * La pareja de la de arriba: sin ella, un arreglo que no auto-seleccionara NUNCA pasaría igual y en
     * horizontal se entraría a News con el panel derecho vacío.
     */
    @Test
    fun enHorizontal_alEntrarSinNadaElegido_seAutoSeleccionaUnFeed() {
        // Se gira con la app delante: con el lanzador en primer plano este emulador revierte el giro
        // (medido — el test se quedaba en vertical y no probaba nada).
        launchAppAuthenticated()
        assertNotNull("No se ve la baldosa de News", device.wait(Until.findObject(By.text("News")), TIMEOUT))
        device.setOrientationLeft()
        waitFor(2_000)
        device.findObject(By.text("News"))?.click()

        // Sin tocar nada más: el panel derecho tiene que traer una lista de artículos.
        val hayLista = device.wait(Until.hasObject(By.desc("Mark all as read")), SYNC_TIMEOUT)
        takeScreenshot("news_autoseleccion_horizontal")
        assertTrue("En horizontal no se auto-seleccionó ningún feed: el panel derecho se queda vacío", hayLista)
    }
}
