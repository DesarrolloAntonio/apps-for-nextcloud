package com.desarrollodroide.nextcloudapps.model.deck

/**
 * The avatar color of a person, from their `uid`.
 *
 * It lives here, in `core/model`, because **both platforms must use it and get the same result**:
 * the avatar color is how you recognize someone at a glance, so the same person has to be the same
 * color on Android and iOS. `core/model` is exported to the iOS framework, so from Swift it is
 * called `UserColorsKt.userColorHex(uid:)`.
 *
 * Why a shared implementation:
 * - Android used a palette of 13 Material colors with `username.hashCode()`, only on the card;
 *   the avatar in the filter panel drew everybody in the theme's primary color.
 * - iOS used another palette of 8 colors and **`string.hashValue`**, which in Swift uses a
 *   **random per-process seed**: a person's color changed on every app launch. That was not a
 *   palette difference, it meant the color did not identify anyone.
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
 * Hexadecimal without `#`, always the same for the same [uid].
 *
 * The hash is computed by hand (`31 * acc + char`) instead of with `hashCode()`: it is the same
 * number Kotlin would give, but written here it does not depend on any platform implementing it the
 * same way. It is accumulated in a `Long` and trimmed to 32 bits so that overflow does not change
 * the result.
 */
fun userColorHex(uid: String): String {
    if (uid.isEmpty()) return USER_COLORS[0]

    var hash = 0L
    for (char in uid) {
        hash = (hash * 31 + char.code) and 0xFFFFFFFFL
    }
    return USER_COLORS[(hash % USER_COLORS.size).toInt()]
}

/** The initial that goes inside the circle: a single letter, uppercase. */
fun userInitial(displayName: String?, uid: String): String {
    val source = displayName?.takeIf { it.isNotBlank() } ?: uid
    return source.firstOrNull()?.uppercase() ?: "?"
}
