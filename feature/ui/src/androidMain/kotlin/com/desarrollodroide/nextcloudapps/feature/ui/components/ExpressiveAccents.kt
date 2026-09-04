package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * Familias de acento del lienzo de Claude Design (`m3.jsx`, `ACCENTS_L`/`ACCENTS_D`).
 *
 * No salen del `ColorScheme`: son de marca y fijas. El esquema solo tiene tres familias
 * tonales (primary/secondary/tertiary) y la rejilla de Home necesita cinco baldosas que se
 * distingan entre sí — derivarlas del esquema es lo que hacía que Notes y "More apps"
 * acabaran las dos en gris. En claro el par es (fondo claro, tinta oscura) y en oscuro se
 * invierte, que es lo que mantiene el contraste sin recalcular nada.
 *
 * Ojo: al ser fijas **no** siguen al color dinámico ni a la semilla que el usuario elija en
 * Ajustes. Es deliberado —el diseño las fija— pero es la razón de que las baldosas no
 * cambien de color cuando sí lo hace el resto de la app.
 */
enum class ExpressiveAccent {
    Coral,
    Gold,
    Sage,
    Sky,
    Lilac,
    Rose,
}

/** Par contenedor / contenido de una familia de acento. */
@Immutable
data class AccentColors(
    val container: Color,
    val onContainer: Color,
)

/**
 * Resuelve el acento contra el tema actual.
 *
 * Mira la luminancia de `surface` en vez de `isSystemInDarkTheme()` a propósito: la app
 * tiene su propio `ThemeMode` (AUTO/LIGHT/DARK) en Ajustes, así que preguntarle al sistema
 * daría el par equivocado en cuanto el usuario fuerza uno de los dos.
 */
@Composable
@ReadOnlyComposable
fun ExpressiveAccent.colors(): AccentColors {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val light = when (this) {
        ExpressiveAccent.Coral -> Color(0xFFFFDBCC) to Color(0xFF7A2F0C)
        ExpressiveAccent.Gold -> Color(0xFFF3E1A7) to Color(0xFF514619)
        ExpressiveAccent.Sage -> Color(0xFFCFE9C6) to Color(0xFF37502F)
        ExpressiveAccent.Sky -> Color(0xFFCFE4F7) to Color(0xFF2C4A63)
        ExpressiveAccent.Lilac -> Color(0xFFE8DCF8) to Color(0xFF453763)
        ExpressiveAccent.Rose -> Color(0xFFFBD8E4) to Color(0xFF6B3550)
    }
    return if (dark) {
        AccentColors(container = light.second, onContainer = light.first)
    } else {
        AccentColors(container = light.first, onContainer = light.second)
    }
}
