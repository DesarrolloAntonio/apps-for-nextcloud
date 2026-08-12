package com.desarrollodroide.nextcloudapps.common.utils

/**
 * «1 member», no «1 members».
 *
 * Encontrado en la pasada de QA del 2026-08-11: había **16 sitios** que concatenaban el contador
 * con el plural fijo, así que con un solo elemento salía «1 members», «1 cards»,
 * «1 items waiting to sync», «Move 1 bookmarks»… El único que lo hacía bien era `NewsFeedItem`,
 * con la condición escrita a mano; esto es esa misma condición en un solo sitio.
 *
 * Sólo cubre el plural regular del inglés. Cuando se internacionalice habrá que pasar a
 * `plurals.xml` / `stringsdict`, que es lo único que sabe de idiomas con más de dos formas; hasta
 * entonces esto evita el fallo sin fingir que resuelve la i18n.
 *
 * @param plural para los irregulares — `count(1, "entry", "entries")`.
 */
fun pluralize(count: Int, singular: String, plural: String = singular + "s"): String =
    if (count == 1) singular else plural

/** El caso de siempre: el número y su sustantivo. `countOf(1, "member")` → «1 member». */
fun countOf(count: Int, singular: String, plural: String = singular + "s"): String =
    "$count ${pluralize(count, singular, plural)}"

/**
 * El número para un globo o un chip, recortado: `1000` → «999+».
 *
 * QA 2026-08-11: News tenía **tres** formatos para el mismo contador y dos se veían **a la vez** en
 * la pantalla de artículos — la cabecera decía «4102 unread» y el chip de debajo «Unread 4k»—,
 * más el «999+» de la barra lateral. El «4k» salía de un `formatCount` privado que además cortaba
 * a «99+» por encima de 99, así que 150 era «99+» en el chip y «150» en la lista.
 *
 * Regla única: por debajo del tope, el número; por encima, «999+». El texto en prosa
 * («4102 unread») sigue con el número exacto a propósito: ahí no hay sitio que ahorrar y el dato
 * concreto es útil.
 */
fun compactCount(count: Int, max: Int = 999): String =
    if (count > max) "$max+" else count.toString()
