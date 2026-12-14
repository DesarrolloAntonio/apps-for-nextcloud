plugins {
    alias(libs.plugins.nextcloudapps.kotlinMultiplatform)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.core.common)
            implementation(projects.core.model)

            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.koin.core)
            // The JSON contract with the iOS share extension (usecase/share).
            implementation(libs.kotlinx.serialization.json)
        }
        
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}
