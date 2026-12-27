plugins {
    alias(libs.plugins.nextcloudapps.kotlinMultiplatform)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.core.common)
            implementation(projects.core.model)

            // The JSON contract with the iOS share extension (usecase/share).
            implementation(libs.kotlinx.serialization.json)

            // The days of a trip.
            implementation(libs.kotlinx.datetime)
        }
        
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}
