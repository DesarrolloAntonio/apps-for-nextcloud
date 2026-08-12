package com.desarrollodroide.nextcloudapps.common.utils

import kotlin.test.Test
import kotlin.test.assertEquals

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
}
