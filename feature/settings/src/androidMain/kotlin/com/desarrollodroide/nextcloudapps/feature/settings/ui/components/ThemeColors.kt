package com.desarrollodroide.nextcloudapps.feature.settings.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/**
 * Represents a theme color palette with primary, secondary, and tertiary colors
 */
data class ThemeColor(
    val name: String,
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    /**
     * La paleta propia de la app, la del diseño. A diferencia de los demás presets **no es una
     * semilla**: se selecciona poniendo `seedColor` a `null` y entonces `AppTheme` usa
     * `lightScheme`/`darkScheme` tal cual, con los hex exactos del lienzo. Sembrar `#9B4521` en
     * su lugar daría un terracota parecido pero recalculado por HCT, no el del diseño.
     */
    val isAppDefault: Boolean = false
) {
    /** Lo que hay que guardar en ajustes para que esta paleta esté activa. */
    val seed: Int? get() = if (isAppDefault) null else primary.toArgb()
}

/**
 * Paletas predefinidas: 9 semillas repartidas **cada 40° de tono**, empezando por el 48° de
 * Terracotta.
 *
 * El reparto no es estético, es funcional. Con `SchemeTonalSpot` —la variante que usa
 * `getColorSchemeFromSeed`— el croma y la luminosidad de la semilla se descartan casi por
 * completo: todos los roles se recolocan en tonos fijos y con croma bajado. Lo único que
 * sobrevive intacto de la semilla es **el tono**, así que dos semillas con tonos parecidos dan
 * dos temas que el usuario no distingue por mucho que los hex se vean distintos en el círculo.
 *
 * La lista anterior eran los nueve "500" de la paleta de Material Design de 2014, y medida en
 * tono estaba muy mal repartida: cuatro apelotonadas entre 12° y 68° (Rose/Crimson/Mocha/Orange,
 * con sólo 10° entre Crimson y Mocha), **97° sin nada entre el verde y el azul** —ni un turquesa
 * ni un cian— y Mocha y Slate con croma 19 y 13, tan grises que TonalSpot las dejaba casi
 * idénticas.
 *
 * Terracotta va primera y es la propia de la app; las otras ocho se generaron en CIELAB a
 * luminosidad fija (55 el círculo principal, 78 los dos acompañantes) bajando el croma hasta
 * entrar en sRGB, que es por qué los cianes salen menos vivos: ese tono no da para más.
 */
val ThemeColors = listOf(
    ThemeColor("Terracotta", Color(0xFF9B4521), Color(0xFF77574A), Color(0xFF6A5D2F), isAppDefault = true),
    ThemeColor("Olive", Color(0xFFA08002), Color(0xFFDBBE7A), Color(0xFF8DD09A)),
    ThemeColor("Emerald", Color(0xFF499500), Color(0xFFA9CC88), Color(0xFF53D4C9)),
    ThemeColor("Jade", Color(0xFF059673), Color(0xFF70D3B1), Color(0xFF47D0F4)),
    ThemeColor("Cyan", Color(0xFF13919C), Color(0xFF40D3E1), Color(0xFF96C4FE)),
    ThemeColor("Ocean", Color(0xFF038DBE), Color(0xFF6ECBFE), Color(0xFFD2B4F9)),
    ThemeColor("Indigo", Color(0xFF377EFF), Color(0xFFB3BDFE), Color(0xFFFDA7D1)),
    ThemeColor("Violet", Color(0xFFCC51CA), Color(0xFFEBADE7), Color(0xFFFFABA5)),
    ThemeColor("Rose", Color(0xFFF43375), Color(0xFFFFA9B9), Color(0xFFEFB680)),
)
