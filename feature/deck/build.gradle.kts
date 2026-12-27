plugins {
    alias(libs.plugins.nextcloudapps.feature)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.datetime)
        }

        androidMain.dependencies {
            // List and detail side by side on tablets
            implementation(libs.bundles.compose.material3.adaptive)
        }
    }
}
