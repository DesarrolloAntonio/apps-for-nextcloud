plugins {
    alias(libs.plugins.nextcloudapps.kotlinMultiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.buildConfig)
}

kotlin {
    sourceSets {
        androidMain.dependencies {
            implementation(libs.ktor.client.android)
        }
        commonMain.dependencies {
            implementation(projects.core.model)
            
            implementation(libs.kotlinx.serialization.json)
            api(libs.bundles.ktor.common)
            implementation(libs.koin.core)
            implementation(libs.kermit)
            api(libs.coil.network.ktor)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
        }
    }
}

buildConfig {
    // Keep this scoped to the module (not the root app package). Sharing
    // `com.desarrollodroide.nextcloudapps` with composeApp's own
    // auto-generated android BuildConfig produces a duplicate-class error
    // at R8 time.
    packageName = "com.desarrollodroide.nextcloudapps.network"
    useKotlinOutput { internalVisibility = true }
    buildConfigField(
        "String",
        "APP_NAME",
        "\"${rootProject.name}\""
    )
}
