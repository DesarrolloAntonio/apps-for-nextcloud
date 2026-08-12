package com.desarrollodroide.nextcloudapps.model.deck

/**
 * El color del avatar de una persona, a partir de su `uid`.
 *
 * Vive aquí, en `core/model`, porque lo tienen que usar **las dos plataformas y salir igual**: el
 * color del avatar sirve para reconocer a alguien de un vistazo, así que la misma persona tiene que
 * ser del mismo color en Android y en iOS. `core/model` se exporta al framework de iOS, así que
 * desde Swift se llama `UserColorsKt.userColorHex(uid:)`.
 *
 * QA 2026-08-12, lo que había antes:
 * - Android: una paleta de 13 colores Material con `username.hashCode()`, sólo en la tarjeta;
 *   el avatar del panel de filtros pintaba a todo el mundo del color primario del tema.
 * - iOS: otra paleta de 8 colores y **`string.hashValue`**, que en Swift va con una **semilla
 *   aleatoria por proceso**: el color de una persona cambiaba en cada arranque de la app. Eso no
 *   era una diferencia de paletas, era que el color no identificaba a nadie.
 */
private val USER_COLORS = listOf(
    "E91E63", // Pink
    "9C27B0", // Purple
    "673AB7", // Deep Purple
    "3F51B5", // Indigo
    "2196F3", // Blue
    "00BCD4", // Cyan
    "009688", // Teal
    "4CAF50", // Green
    "8BC34A", // Light Green
    "FF9800", // Orange
    "FF5722", // Deep Orange
    "795548", // Brown
    "607D8B"  // Blue Grey
)

/**
 * Hexadecimal sin `#`, siempre el mismo para el mismo [uid].
 *
 * El hash se calcula a mano (`31 * acc + char`) en vez de con `hashCode()`: es el mismo número que
 * daría Kotlin, pero escrito aquí no depende de que ninguna plataforma lo implemente igual. Se
 * acumula en `Long` y se recorta a 32 bits para que desbordar no cambie el resultado.
 */
fun userColorHex(uid: String): String {
    if (uid.isEmpty()) return USER_COLORS[0]

    var hash = 0L
    for (char in uid) {
        hash = (hash * 31 + char.code) and 0xFFFFFFFFL
    }
    return USER_COLORS[(hash % USER_COLORS.size).toInt()]
}

/** La inicial que va dentro del círculo: una sola letra, en mayúscula. */
fun userInitial(displayName: String?, uid: String): String {
    val source = displayName?.takeIf { it.isNotBlank() } ?: uid
    return source.firstOrNull()?.uppercase() ?: "?"
}
