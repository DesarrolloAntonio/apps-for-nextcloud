package com.desarrollodroide.nextcloudapps.model.tripbook

/** The most letters the server takes. The forms say it before closing: afterwards what was written would be gone. */
object TripbookLimits {
    const val NAME = 255

    /** The one of a category or of a tag. */
    const val SHORT_NAME = 64
    const val CAPTION = 512
    const val TEXT = 100_000
}
