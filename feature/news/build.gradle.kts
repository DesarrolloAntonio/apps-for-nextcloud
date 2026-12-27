plugins {
    alias(libs.plugins.nextcloudapps.feature)
}

kotlin {
    sourceSets {
        androidMain.dependencies {
            implementation(libs.kotlinx.datetime)
            implementation(libs.coil.compose)
            // List and detail side by side on tablets
            implementation(libs.bundles.compose.material3.adaptive)
        }
    }
}
