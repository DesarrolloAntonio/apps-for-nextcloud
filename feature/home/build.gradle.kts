plugins {
    alias(libs.plugins.nextcloudapps.kotlinMultiplatform)
    alias(libs.plugins.nextcloudapps.composeMultiplatform)
}

kotlin {
    sourceSets {
        androidMain.dependencies {
            implementation(projects.feature.ui)
            implementation(libs.navigation.compose)
        }
    }
}
