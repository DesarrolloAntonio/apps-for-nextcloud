package com.desarrollodroide.nextcloudapps.feature.home.model

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.ui.graphics.vector.ImageVector

enum class NextcloudApp(
    val displayName: String,
    val description: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
    val route: String,
    val isAvailable: Boolean = false,
    val isComingSoon: Boolean = false,
    val category: AppCategory = AppCategory.PRODUCTIVITY
) {
    DECK(
        displayName = "Deck",
        description = "Kanban project management",
        icon = Icons.Outlined.Dashboard,
        selectedIcon = Icons.Filled.Dashboard,
        route = "deck",
        isAvailable = true,
        category = AppCategory.PRODUCTIVITY
    ),
    
    BOOKMARKS(
        displayName = "Bookmarks",
        description = "Save your favorite links",
        icon = Icons.Outlined.Bookmark,
        selectedIcon = Icons.Filled.Bookmark,
        route = "bookmarks",
        isAvailable = true,
        category = AppCategory.TOOLS
    ),
    
    NOTES(
        displayName = "Notes",
        description = "Markdown notes",
        icon = Icons.AutoMirrored.Outlined.StickyNote2,
        selectedIcon = Icons.AutoMirrored.Filled.StickyNote2,
        route = "notes",
        isAvailable = true,
        category = AppCategory.PRODUCTIVITY
    ),
    
    TASKS(
        displayName = "Tasks",
        description = "Manage your to-dos",
        icon = Icons.Outlined.CheckCircle,
        selectedIcon = Icons.Filled.CheckCircle,
        route = "tasks",
        isComingSoon = true,
        category = AppCategory.PRODUCTIVITY
    ),
    
    FILES(
        displayName = "Files",
        description = "Cloud storage",
        icon = Icons.Outlined.Folder,
        selectedIcon = Icons.Filled.Folder,
        route = "files",
        isComingSoon = true,
        category = AppCategory.STORAGE
    ),
    
    PHOTOS(
        displayName = "Photos",
        description = "Photo gallery",
        icon = Icons.Outlined.Image,
        selectedIcon = Icons.Filled.Image,
        route = "photos",
        isComingSoon = true,
        category = AppCategory.MEDIA
    ),
    
    CALENDAR(
        displayName = "Calendar",
        description = "Events & appointments",
        icon = Icons.Outlined.CalendarMonth,
        selectedIcon = Icons.Filled.CalendarMonth,
        route = "calendar",
        isComingSoon = true,
        category = AppCategory.PRODUCTIVITY
    ),
    
    TALK(
        displayName = "Talk",
        description = "Chat & video calls",
        icon = Icons.Outlined.Forum,
        selectedIcon = Icons.Filled.Forum,
        route = "talk",
        isComingSoon = true,
        category = AppCategory.COMMUNICATION
    ),
    
    MAIL(
        displayName = "Mail",
        description = "Email client",
        icon = Icons.Outlined.Mail,
        selectedIcon = Icons.Filled.Mail,
        route = "mail",
        isComingSoon = true,
        category = AppCategory.COMMUNICATION
    ),
    
    CONTACTS(
        displayName = "Contacts",
        description = "Address book",
        icon = Icons.Outlined.Contacts,
        selectedIcon = Icons.Filled.Contacts,
        route = "contacts",
        isComingSoon = true,
        category = AppCategory.TOOLS
    ),
    
    MUSIC(
        displayName = "Music",
        description = "Stream your music",
        icon = Icons.Outlined.MusicNote,
        selectedIcon = Icons.Filled.MusicNote,
        route = "music",
        isComingSoon = true,
        category = AppCategory.MEDIA
    ),
    
    NEWS(
        displayName = "News",
        description = "RSS feed reader",
        icon = Icons.Outlined.Newspaper,
        selectedIcon = Icons.Filled.Newspaper,
        route = "news",
        isAvailable = true,
        category = AppCategory.TOOLS
    );
    
    companion object {
        fun getAvailableApps(): List<NextcloudApp> = 
            entries.filter { it.isAvailable }
        
        fun getAllApps(): List<NextcloudApp> = 
            entries.toList()
        
        fun getAppsByCategory(category: AppCategory): List<NextcloudApp> =
            entries.filter { it.category == category }
    }

    /**
     * Identificador estable para los tests de UI (`home_tile_deck`, `home_tile_bookmarks`, …).
     *
     * Sale del nombre del enum, no de `displayName`: seleccionar la baldosa por su texto en inglés
     * pegaba en el `Text` interno, que **no es clicable** — UiAutomator avisaba con
     * *«Clicking on non-clickable object»* y el test moría luego con `StaleObjectException`.
     * Además el texto se romperá en cuanto se traduzca la app.
     */
    val testTag: String get() = "home_tile_${name.lowercase()}"
}

enum class AppCategory {
    PRODUCTIVITY,
    COMMUNICATION,
    STORAGE,
    MEDIA,
    TOOLS
}