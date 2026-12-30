plugins {
    alias(libs.plugins.nextcloudapps.feature)
}

kotlin {
    sourceSets {
        androidMain.dependencies {
            // What is being written is kept as text when the system closes the app
            implementation(libs.kotlinx.serialization.json)
        }
    }
}
