plugins {
    alias(libs.plugins.nextcloudapps.feature)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.datetime)
        }
        androidMain.dependencies {
            // Lists, tasks and the open one side by side on tablets
            implementation(libs.bundles.compose.material3.adaptive)
        }
    }
}
