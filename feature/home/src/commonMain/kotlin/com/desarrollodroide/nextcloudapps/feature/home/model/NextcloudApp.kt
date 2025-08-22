package com.desarrollodroide.nextcloudapps.feature.home.model

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.graphics.vector.ImageVector

enum class NextcloudApp(
    val displayName: String,
    val description: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
    val route: String,
    val isAvailable: Boolean = false,
    val isComingSoon: Boolean = false
) {
    DECK(
        displayName = "Deck",
        description = "Kanban board for project management",
        icon = Icons.Outlined.Dashboard,
        selectedIcon = Icons.Filled.Dashboard,
        route = "deck",
        isAvailable = true
    ),
    
    BOOKMARKS(
        displayName = "Bookmarks",
        description = "Save and organize your bookmarks",
        icon = Icons.Outlined.Bookmark,
        selectedIcon = Icons.Filled.Bookmark,
        route = "bookmarks",
        isAvailable = true
    ),
    
    NOTES(
        displayName = "Notes",
        description = "Take notes with markdown support",
        icon = Icons.Outlined.Notes,
        selectedIcon = Icons.Filled.Notes,
        route = "notes",
        isComingSoon = true
    ),
    
    TASKS(
        displayName = "Tasks",
        description = "Manage your tasks and to-dos",
        icon = Icons.Outlined.Task,
        selectedIcon = Icons.Filled.Task,
        route = "tasks",
        isComingSoon = true
    ),
    
    FILES(
        displayName = "Files",
        description = "Browse and manage your files",
        icon = Icons.Outlined.Folder,
        selectedIcon = Icons.Filled.Folder,
        route = "files",
        isComingSoon = true
    ),
    
    PHOTOS(
        displayName = "Photos",
        description = "View and organize your photos",
        icon = Icons.Outlined.PhotoLibrary,
        selectedIcon = Icons.Filled.PhotoLibrary,
        route = "photos",
        isComingSoon = true
    ),
    
    CALENDAR(
        displayName = "Calendar",
        description = "Manage events and appointments",
        icon = Icons.Outlined.CalendarToday,
        selectedIcon = Icons.Filled.CalendarToday,
        route = "calendar",
        isComingSoon = true
    ),
    
    TALK(
        displayName = "Talk",
        description = "Chat and video calls",
        icon = Icons.Outlined.Chat,
        selectedIcon = Icons.Filled.Chat,
        route = "talk",
        isComingSoon = true
    );
    
    companion object {
        fun getAvailableApps(): List<NextcloudApp> = 
            entries.filter { it.isAvailable }
        
        fun getAllApps(): List<NextcloudApp> = 
            entries.toList()
    }
}
