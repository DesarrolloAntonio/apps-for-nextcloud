rootProject.name = "NextcloudApps"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    includeBuild("build-logic")
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        gradlePluginPortal()
        // `firework/dev` removed: it existed only for the Compose Hot Reload plugin, which is no
        // longer applied. It was a *dev* repo without content filtering, so any dependency
        // could resolve from it without anyone noticing.
    }
}

dependencyResolutionManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
    }
}

// Composite build: custom drag & drop library (replaces compose-dnd)
includeBuild("compose-reorderable")

include(":composeApp")

// Core modules
include(":core:common")
include(":core:data")
include(":core:domain")
include(":core:model")
include(":core:network")

// Feature modules
include(":feature:login")
include(":feature:home")
include(":feature:settings")
include(":feature:deck")
include(":feature:bookmarks")
include(":feature:news")
include(":feature:notes")
include(":feature:ui")
