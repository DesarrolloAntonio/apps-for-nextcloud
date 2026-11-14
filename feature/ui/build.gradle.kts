plugins {
    alias(libs.plugins.nextcloudapps.kotlinMultiplatform)
    alias(libs.plugins.nextcloudapps.composeMultiplatform)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.core.common)
            implementation(projects.core.model)
            api(projects.core.domain)

            implementation(libs.androidx.lifecycle.runtimeCompose)
            implementation(libs.coil.compose)
            implementation(libs.coil.network.ktor)
        }
        androidMain.dependencies {
            // Haze SÍ es KMP (publica iosArm64/iosSimulatorArm64/iosX64, macOS, JVM, wasm) y
            // `BackdropBlur.kt` no tiene una línea de Android. Aun así se queda AQUÍ, y no por
            // inercia: **iOS no pinta Compose**. Su UI es SwiftUI nativa de arriba abajo
            // (`NextcloudAppsApp` monta `RootView()`, nunca `ComposeUIViewController`), así que
            // subirlo a commonMain sólo conseguiría que el link de Kotlin/Native resuelva y compile
            // una librería de desenfoque que ningún pixel de iOS va a usar.
            //
            // La regla es «¿la usa iOS?», NO «¿la soporta iOS?». Se comprobó al revés una vez
            // (2026-08-31) y la respuesta correcta seguía siendo androidMain.
            api(libs.haze)
            api(libs.haze.materials)
            // ShortcutManagerCompat: los atajos de Direct Share de las hojas de compartir.
            implementation(libs.androidx.core.ktx)
            // TaskListMarkdown (casillas de tarea que se marcan): lo usan Deck y Notes.
            implementation(libs.multiplatform.markdown.renderer.m3)
        }
        // El reparto de lo compartido desde otra app (`SharedText`) vive en androidMain: su test
        // no cabe en commonTest.
        androidUnitTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}
