plugins {
    alias(libs.plugins.nextcloudapps.kotlinMultiplatform)
    alias(libs.plugins.nextcloudapps.composeMultiplatform)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.core.domain)
            implementation(projects.core.model)
            implementation(libs.androidx.lifecycle.viewmodel)
            implementation(libs.koin.core.viewmodel)
            implementation(libs.kotlinx.datetime)
        }

        androidMain.dependencies {
            implementation(projects.feature.ui)
            implementation(libs.androidx.lifecycle.runtimeCompose)
            implementation(libs.koin.composeVM)
            implementation(libs.navigation.compose)
            implementation(libs.androidx.activity.compose)
            implementation(libs.multiplatform.markdown.renderer.m3)
            // List and detail side by side on tablets
            implementation(libs.compose.material3.adaptive)
            implementation(libs.compose.material3.adaptive.layout)
            implementation(libs.compose.material3.adaptive.navigation)
        }

        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}
