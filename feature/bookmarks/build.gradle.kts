plugins {
    alias(libs.plugins.nextcloudapps.feature)
}

kotlin {
    sourceSets {
        androidMain.dependencies {
            implementation(libs.kotlinx.datetime)
            // List and detail side by side on tablets
            implementation(libs.bundles.compose.material3.adaptive)
        }
    }
}
