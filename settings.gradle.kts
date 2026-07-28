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
        // ⚠️ Estos dos siguen sin content-filtering: cualquier dependencia del proyecto
        // podría resolver desde un EAP/experimental en vez de desde mavenCentral, en
        // silencio. Acotarlos con `mavenContent { includeGroupAndSubgroups(...) }` — o
        // borrarlos si ya no hacen falta (ktor/eap deja de ser necesario al subir a Ktor
        // 3.5.0; wasm/experimental no tiene target declarado en el proyecto).
        maven("https://maven.pkg.jetbrains.space/kotlin/p/wasm/experimental")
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
include(":core:permissions")

// Feature modules
include(":feature:login")
include(":feature:home")
include(":feature:settings")
include(":feature:deck")
include(":feature:bookmarks")
include(":feature:news")
include(":feature:notes")
include(":feature:maps")
include(":feature:ui")
