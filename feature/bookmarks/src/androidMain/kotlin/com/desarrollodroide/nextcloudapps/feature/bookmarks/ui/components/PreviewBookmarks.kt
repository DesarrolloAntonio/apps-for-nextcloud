package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components

import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder

/** What the previews of this module show. */
internal object PreviewBookmarks {

    val full = Bookmark(
        id = 1,
        url = "https://docs.nextcloud.com/server/latest/admin_manual/configuration_server/occ_command.html",
        title = "Using the occ command",
        description = "The occ command manual, which is where half of Nextcloud gets fixed.",
        added = 1_756_000_000L,
        clickcount = 12,
        tags = listOf("nextcloud", "admin", "cli", "docs"),
        folders = listOf(1, 2)
    )

    /** Only with its address. */
    val bare = Bookmark(id = 2, url = "https://www.example.com/a/page", title = "", added = 1_755_000_000L)

    val broken = Bookmark(
        id = 3,
        url = "https://recipes.example.org/sourdough",
        title = "Sourdough bread for people with no patience at all",
        added = 1_754_000_000L,
        available = false,
        tags = listOf("recipes")
    )

    val all = listOf(full, bare, broken)

    val folders = listOf(
        Folder(
            id = 1,
            title = "Work",
            parentFolder = -1,
            children = listOf(Folder(id = 3, title = "Servers", parentFolder = 1))
        ),
        Folder(id = 2, title = "Recipes", parentFolder = -1)
    )
}
