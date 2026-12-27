plugins {
    alias(libs.plugins.nextcloudapps.feature)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.datetime)
        }

        androidMain.dependencies {
            implementation(libs.multiplatform.markdown.renderer.m3)
            // List and detail side by side on tablets
            implementation(libs.bundles.compose.material3.adaptive)
        }
    }
}
