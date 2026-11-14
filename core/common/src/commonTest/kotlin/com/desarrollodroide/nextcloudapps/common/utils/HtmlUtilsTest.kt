package com.desarrollodroide.nextcloudapps.common.utils

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Sacado de la pasada de QA del 2026-08-11. Ver el KDoc de `decodeEntities`. */
class HtmlUtilsTest {

    @Test
    fun `la comilla con cero de relleno tambien se decodifica`() {
        // El caso real: en la lista de News se leía «Marvel&#039;s» tal cual. La lista literal
        // sólo traía `&#39;`, sin el cero.
        assertEquals(
            "Marvel's Wolverine",
            HtmlUtils.decodeHtmlEntities("Marvel&#039;s Wolverine")
        )
        assertEquals("Marvel's", HtmlUtils.decodeHtmlEntities("Marvel&#39;s"))
    }

    @Test
    fun `las numericas habituales de los feeds`() {
        // Comilla tipográfica, guión largo y puntos suspensivos: pan de cada día en RSS.
        // Ojo: `&#8217;` es U+2019 (’), NO el apóstrofo recto — no hay que «corregirlo» a ' .
        assertEquals("it’s", HtmlUtils.decodeHtmlEntities("it&#8217;s"))
        assertEquals("a—b", HtmlUtils.decodeHtmlEntities("a&#8212;b"))
        assertEquals("y…", HtmlUtils.decodeHtmlEntities("y&#8230;"))
        // Hexadecimal, en minúscula y en mayúscula — el mismo U+2019.
        assertEquals("it’s", HtmlUtils.decodeHtmlEntities("it&#x2019;s"))
        assertEquals("it’s", HtmlUtils.decodeHtmlEntities("it&#X2019;s"))
    }

    @Test
    fun `fuera del BMP sale el emoji entero`() {
        assertEquals("🎉", HtmlUtils.decodeHtmlEntities("&#127881;"))
    }

    @Test
    fun `las de nombre siguen funcionando`() {
        assertEquals(
            "a & b < c > d \"e\" 'f' g",
            HtmlUtils.decodeHtmlEntities("a &amp; b &lt; c &gt; d &quot;e&quot; &apos;f&apos;&nbsp;g")
        )
    }

    @Test
    fun `un amp escapado no se decodifica dos veces`() {
        // `&amp;#39;` es el TEXTO «&#39;», no una comilla. Decodificando `&amp;` primero se
        // convertiría en `&#39;` y la pasada siguiente lo volvería «'», perdiendo el original.
        assertEquals("&#39;", HtmlUtils.decodeHtmlEntities("&amp;#39;"))
    }

    @Test
    fun `lo que no es una entidad se queda como esta`() {
        // La pareja negativa: la expresión regular no puede comerse texto normal.
        assertEquals("100% & #39 sin punto y coma", HtmlUtils.decodeHtmlEntities("100% &amp; #39 sin punto y coma"))
        assertEquals("&#;", HtmlUtils.decodeHtmlEntities("&#;"))
    }

    // --- QA 2026-08-12: imágenes por http que iOS no llegaba ni a pedir (ATS) ---

    @Test
    fun `una imagen por http sube a https`() {
        assertEquals(
            "https://www.ejemplo.com/foto.jpg",
            HtmlUtils.upgradeToHttps("http://www.ejemplo.com/foto.jpg")
        )
    }

    @Test
    fun `lo que ya va por https o no es http se queda igual`() {
        // Sin esta pareja no se distingue «sube el esquema» de «devuelve https siempre».
        assertEquals("https://a.com/f.jpg", HtmlUtils.upgradeToHttps("https://a.com/f.jpg"))
        assertEquals("data:image/png;base64,AAA", HtmlUtils.upgradeToHttps("data:image/png;base64,AAA"))
        assertEquals("/relativa/f.jpg", HtmlUtils.upgradeToHttps("/relativa/f.jpg"))
        assertEquals(null, HtmlUtils.upgradeToHttps(null))
    }

    @Test
    fun `un host de la red local se deja en http`() {
        // Ahí no puede haber certificado público: subirlo rompería en Android lo que hoy se ve.
        assertEquals("http://192.168.1.50/f.jpg", HtmlUtils.upgradeToHttps("http://192.168.1.50/f.jpg"))
        assertEquals("http://10.0.0.8:8080/f.jpg", HtmlUtils.upgradeToHttps("http://10.0.0.8:8080/f.jpg"))
        assertEquals("http://172.20.1.1/f.jpg", HtmlUtils.upgradeToHttps("http://172.20.1.1/f.jpg"))
        assertEquals("http://localhost/f.jpg", HtmlUtils.upgradeToHttps("http://localhost/f.jpg"))
        assertEquals("http://nas.local/f.jpg", HtmlUtils.upgradeToHttps("http://nas.local/f.jpg"))
        // …pero una IP pública sí sube: el rango 172 privado es sólo 16-31.
        assertEquals("https://172.32.1.1/f.jpg", HtmlUtils.upgradeToHttps("http://172.32.1.1/f.jpg"))
    }

    @Test
    fun `en un cuerpo HTML sube el src y no toca el resto`() {
        // El caso real: el mismo `img` traía `src` por http y `srcset` por https.
        val html = """<img decoding="async" src="http://ejemplo.com/a.jpg" alt="X" """ +
            """srcset="https://ejemplo.com/a.jpg 663w"><a href="http://ejemplo.com/post">ver</a>"""
        val out = HtmlUtils.upgradeHtmlImagesToHttps(html)!!

        assertTrue(out.contains("""src="https://ejemplo.com/a.jpg""""), "el src tenía que subir")
        assertTrue(out.contains("""alt="X""""), "no se puede perder el resto de la etiqueta")
        assertTrue(
            out.contains("""href="http://ejemplo.com/post""""),
            "un enlace normal no es una imagen: se queda como está"
        )
    }

    @Test
    fun `una etiqueta cortada al final del cuerpo no sale en la vista previa`() {
        // El caso real (Xataka, 2026-11-11): la lista trae el cuerpo cortado a 500 caracteres.
        val cortado = "<p>Seagate combina un <a href=\"x\">disco</a> con <a target=\"_blank\" rel=\"noref"
        assertEquals("Seagate combina un disco con", HtmlUtils.stripHtmlTagsForPreview(cortado))
    }

    @Test
    fun `un menor que suelto en el texto no se come el resto`() {
        // Pareja negativa: un `<` del propio texto llega escapado (`&lt;`) y se decodifica después
        // de quitar etiquetas, así que el corte no se lleva el resto de la frase.
        assertEquals("si a < b entonces sí", HtmlUtils.stripHtmlTagsForPreview("si a &lt; b entonces sí"))
    }

    @Test
    fun `una entidad cortada al final del cuerpo no sale en la vista previa`() {
        // F42 (QA 2026-11-13, Xataka): «llegada de 'GTA VI&» con el ampersand colgando.
        val cortado = "<p>Quedan unos días para la llegada de &#039;<a href=\"x\">GTA VI&#03"
        assertEquals("Quedan unos días para la llegada de 'GTA VI", HtmlUtils.stripHtmlTagsForPreview(cortado))
    }

    @Test
    fun `una entidad completa al final se decodifica`() {
        // Pareja: la que llega entera no se toca, se traduce.
        assertEquals("pan & vino", HtmlUtils.stripHtmlTagsForPreview("pan &amp; vino"))
        assertEquals("GTA VI'", HtmlUtils.stripHtmlTagsForPreview("GTA VI&#039;"))
    }
}
