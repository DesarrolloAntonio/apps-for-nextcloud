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
            // Haze IS KMP (it publishes iosArm64/iosSimulatorArm64/iosX64, macOS, JVM, wasm) and
            // `BackdropBlur.kt` has not a single line of Android. It still stays HERE, and not out
            // of inertia: **iOS does not draw Compose**. Its UI is native SwiftUI from top to
            // bottom (`NextcloudAppsApp` mounts `RootView()`, never `ComposeUIViewController`), so
            // moving it to commonMain would only make the Kotlin/Native link resolve and compile a
            // blur library that no pixel on iOS will use.
            //
            // The rule is "does iOS use it?", NOT "does iOS support it?".
            api(libs.haze)
            api(libs.haze.materials)
            // ShortcutManagerCompat: the Direct Share shortcuts of the share sheets.
            implementation(libs.androidx.core.ktx)
            // TaskListMarkdown (task checkboxes that can be ticked): used by Deck and Notes.
            implementation(libs.multiplatform.markdown.renderer.m3)
        }
        // The splitting of text shared from another app (`SharedText`) lives in androidMain: its
        // test does not fit in commonTest.
        androidUnitTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}
