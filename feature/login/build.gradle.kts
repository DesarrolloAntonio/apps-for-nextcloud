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
        }

        androidMain.dependencies {
            implementation(projects.feature.ui)
            implementation(libs.androidx.lifecycle.runtimeCompose)
            implementation(libs.koin.composeVM)
            implementation(libs.navigation.compose)
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.core.ktx)
            // QR login. CameraX provides the preview and ZXing decodes: it is plain Java and does not pull in
            // Play Services, which is what ML Kit would cost for the same job.
            implementation(libs.androidx.camera.camera2)
            implementation(libs.androidx.camera.lifecycle)
            implementation(libs.androidx.camera.view)
            implementation(libs.zxing.core)
        }

        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}
