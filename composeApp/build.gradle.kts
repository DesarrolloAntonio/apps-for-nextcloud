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

// Load E2E test credentials from e2e.properties
val e2eProperties = Properties()
val e2ePropertiesFile = rootProject.file("e2e.properties")
if (e2ePropertiesFile.exists()) {
    e2ePropertiesFile.inputStream().use { e2eProperties.load(it) }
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
            export(projects.feature.maps)
            export(projects.feature.notes)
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
            api(projects.feature.maps)
            api(projects.feature.news)
            api(projects.feature.notes)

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
            implementation(libs.coil.network.ktor)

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

        // E2E Test Runner
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Pass E2E credentials to instrumented tests
        testInstrumentationRunnerArguments["e2e_server_url"] = e2eProperties.getProperty("E2E_SERVER_URL", "")
        testInstrumentationRunnerArguments["e2e_username"] = e2eProperties.getProperty("E2E_USERNAME", "")
        testInstrumentationRunnerArguments["e2e_app_password"] = e2eProperties.getProperty("E2E_APP_PASSWORD", "")
    }

    testOptions {
        execution = "ANDROIDX_TEST_ORCHESTRATOR"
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
            // R8 (P0-3): shrink, obfuscate and optimize. Requires the
            // project-level proguard-rules.pro (sibling of this file) to keep
            // the reflection-driven paths of Kotlin serialization, Ktor,
            // Koin, Room, Tink, and Compose.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // No production signing config yet — reuse the debug keystore so
            // the release APK is installable on the dev emulator for runtime
            // verification. Replace with a proper release signingConfig
            // before publishing to the Play Store.
            signingConfig = signingConfigs.getByName("debug")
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

        // E2E / Instrumented Test dependencies
        androidTestImplementation(libs.androidx.test.junit)
        androidTestImplementation(libs.androidx.test.runner)
        androidTestImplementation(libs.androidx.test.core)
        androidTestImplementation(libs.androidx.espresso.core)
        androidTestImplementation(libs.androidx.uiautomator)
        androidTestImplementation(libs.kotlinx.coroutines.test)
        androidTestImplementation(libs.androidx.security.crypto)

        // Test Orchestrator - runs each test in isolated process
        androidTestUtil(libs.androidx.test.orchestrator)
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
