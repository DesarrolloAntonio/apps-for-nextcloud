import org.jetbrains.kotlin.compose.compiler.gradle.ComposeFeatureFlag
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.jetbrainsCompose)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kotlin.parcelize)
    alias(libs.plugins.composeHotReload)
    // SKIE disabled - doesn't support Kotlin 2.2.10 yet
    // alias(libs.plugins.skie)
}

// Load API keys from local.properties
val localProperties = Properties()
val localPropertiesFile = rootProject.file("local.properties")
if (localPropertiesFile.exists()) {
    localPropertiesFile.inputStream().use { localProperties.load(it) }
}

kotlin {
    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }
    }
    
    listOf(
        iosArm64(),
        iosSimulatorArm64()
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
            optimized = true

            // Export modules for iOS
            export(projects.core.model)
            export(projects.core.domain)
            export(projects.feature.deck)
            export(projects.feature.bookmarks)
            export(projects.feature.login)
        }
    }
    
    sourceSets {
        androidMain.dependencies {
            implementation(compose.preview)
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.activity.ktx)
            implementation(libs.koin.android)
            implementation(libs.ktor.client.android)
            implementation(libs.kotlinx.coroutines.android)
            implementation(libs.androidx.material) // For Material color utilities (Scheme class)
        }

        commonMain.dependencies {
            // Feature modules (api for iOS export)
            api(projects.feature.login)
            implementation(projects.feature.home)
            api(projects.feature.deck)
            implementation(projects.feature.settings)
            api(projects.feature.bookmarks)
            implementation(projects.feature.news)

            // Core modules (api for iOS export)
            api(projects.core.model)
            implementation(projects.core.common)
            implementation(projects.core.network)
            implementation(projects.core.data)
            api(projects.core.domain)

            // Compose
            implementation(compose.material3)
            implementation(compose.components.resources)
            implementation(compose.components.uiToolingPreview)

            // Navigation
            implementation(libs.navigation.compose)

            // DI
            api(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.composeVM)

            // Network
            implementation(libs.ktor.client.core)
            implementation(libs.coil.compose)

            // File handling
            implementation(libs.filekit.core)
        }

        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }
    }
}

android {
    namespace = "com.desarrollodroide.nextcloudapps"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.desarrollodroide.nextcloudapps"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0.0"
    }
    
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    
    buildTypes {
        getByName("debug") {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-DEBUG"
            resValue("string", "app_name", "NextcloudApps (Dev)")
        }
        getByName("release") {
            isMinifyEnabled = false
            resValue("string", "app_name", "NextcloudApps")
        }
    }
    
    buildFeatures {
        compose = true
        buildConfig = true
    }
    
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    
    dependencies {
        debugImplementation(compose.uiTooling)
    }
}

composeCompiler {
    // Strong skipping is now enabled by default
}

// SKIE disabled - doesn't support Kotlin 2.2.10 yet
// When SKIE adds support, uncomment this:
// skie {
//     features {
//         coroutinesInterop.set(true)
//     }
// }
