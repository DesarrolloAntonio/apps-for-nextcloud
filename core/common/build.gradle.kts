plugins {
    alias(libs.plugins.nextcloudapps.kotlinMultiplatform)
    alias(libs.plugins.nextcloudapps.composeMultiplatform)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(libs.koin.core)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.datetime)
        }
    }
}

compose.resources {
    publicResClass = true
    packageOfResClass = "com.desarrollodroide.nextcloudapps.resources"
    generateResClass = always
}
