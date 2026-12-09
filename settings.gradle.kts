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
        // `firework/dev` retirado (auditoría 2026-07-27): existía sólo para el plugin
        // Compose Hot Reload, que ya no se aplica. Era un repo *dev* sin content-filtering,
        // así que cualquier dependencia podía resolver desde él sin que nadie se enterara.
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
        // ⚠️ Sigue sin content-filtering: cualquier dependencia del proyecto podría resolver
        // desde el EAP en vez de desde mavenCentral, en silencio. Acotarlo con
        // `mavenContent { includeGroupAndSubgroups(...) }` — o borrarlo si ya no hace falta
        // (deja de ser necesario al subir a Ktor 3.5.0). El de wasm/experimental se quitó el
        // 2026-12-09 con los restos de wasm.
        maven("https://maven.pkg.jetbrains.space/public/p/ktor/eap")
        // `firework/dev` retirado (auditoría 2026-07-27): ver nota en pluginManagement.
    }
}

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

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
