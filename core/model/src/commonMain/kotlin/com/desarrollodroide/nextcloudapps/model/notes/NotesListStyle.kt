package com.desarrollodroide.nextcloudapps.model.notes

/**
 * Notes list style (phone only) — chosen by the user, persisted in settings.
 * COMPACT: category chips + notes on a single screen (iOS-style, the default).
 * SIDEBAR: a separate categories screen (Quick Access) before the notes list.
 * On tablet the adaptive layout wins and this preference does not apply.
 *
 * Lives in core/model (not core/common) so it's exported to the iOS framework —
 * core/common is only an `implementation` dependency of the framework, so its types
 * aren't visible to Swift.
 */
enum class NotesListStyle {
    COMPACT,
    SIDEBAR
}
