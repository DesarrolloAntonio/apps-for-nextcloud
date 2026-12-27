plugins {
    alias(libs.plugins.nextcloudapps.feature)
}

kotlin {
    sourceSets {
        androidMain.dependencies {
            implementation(libs.maplibre.android)
            implementation(libs.coil.compose)
            implementation(libs.kotlinx.datetime)
            // What is being written is kept as text when the system closes the app
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.multiplatform.markdown.renderer.m3)
            // The size of the window, to know how many panes fit
            implementation(libs.bundles.compose.material3.adaptive)
        }
    }
}
