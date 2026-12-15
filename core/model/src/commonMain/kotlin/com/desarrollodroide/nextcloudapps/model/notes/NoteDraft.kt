package com.desarrollodroide.nextcloudapps.model.notes

/** The part of a note that the editor changes. */
data class NoteDraft(
    val title: String,
    val content: String,
    val category: String
)
