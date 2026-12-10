import org.jetbrains.kotlin.compose.compiler.gradle.ComposeFeatureFlag
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.File
import java.io.StringWriter
import java.util.Properties

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.jetbrainsCompose)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kotlin.parcelize)
    // Compose Hot Reload retirado (auditoría 2026-07-27, O5): el plugin se aplicaba
    // incondicionalmente, así que su runtime —y la PreviewActivity exportada y los
    // permisos que ésta implica en el manifest fusionado— entraban también en la build
    // de RELEASE.
    //
    // Para recuperarlo SOLO en desarrollo hacen falta las tres piezas:
    //   1. restaurar el repo `packages.jetbrains.team/maven/p/firework/dev` en
    //      settings.gradle.kts → pluginManagement (se retiró con el plugin);
    //   2. aplicar el alias de forma CONDICIONAL, nunca a secas, p. ej.:
    //        if (providers.gradleProperty("hotReload").isPresent) apply(plugin = "org.jetbrains.compose-hot-reload")
    //   3. NO volver a envolver `App()` con `DevelopmentEntryPoint` en commonMain:
    //      commonMain entra en todos los build types. Si hace falta, en un source set
    //      de debug.
    // El alias sigue declarado en gradle/libs.versions.toml (`composeHotReload`, :165).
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
            // P1-10: aligned with the library convention plugins (17); the app
            // was the only module still on 11.
            jvmTarget.set(JvmTarget.JVM_17)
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
            implementation(libs.androidx.work.runtime)
            implementation(libs.androidx.lifecycle.process)
        }
        // La política de cuándo pedir la valoración es Android puro: su test no cabe en commonTest.
        androidUnitTest.dependencies {
            implementation(libs.kotlin.test)
        }

        commonMain.dependencies {
            // Para fijar el nivel mínimo de log al arrancar (ver `NextcloudApplication` / `doInitKoin`).
            implementation(libs.kermit)
            // Feature modules (api for iOS export)
            api(projects.feature.login)
            implementation(projects.feature.home)
            api(projects.feature.deck)
            implementation(projects.feature.settings)
            implementation(projects.feature.ui)
            api(projects.feature.bookmarks)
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
            implementation(libs.compose.ui.tooling.preview)
            implementation(compose.preview)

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

// Set true in signingConfigs.release when all four RELEASE_* credentials are
// present — read by the debug-keystore fallback guard below the android block.
var releaseSigningReady = false

android {
    namespace = "com.desarrollodroide.nextcloudapps"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.desarrollodroide.nextcloudapps"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        // C1 fix: parametrizable for release/CI; falls back to 1 / "1.0.0" for dev.
        versionCode = (localProperties.getProperty("APP_VERSION_CODE") ?: System.getenv("APP_VERSION_CODE"))?.toIntOrNull() ?: 1
        versionName = (localProperties.getProperty("APP_VERSION_NAME") ?: System.getenv("APP_VERSION_NAME")) ?: "1.0.0"

        // E2E Test Runner
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // E2E credentials for instrumented tests.
        //
        // Tres cuentas, porque la app es de UNA sola sesión (`nextcloud_session_secure`) y los
        // tests de carpetas compartidas necesitan dueño y destinatario a la vez, cada uno en su
        // device.
        //   A = dueña (comparte)   B = destinataria (recibe)   C = ajena (NO recibe nada)
        // La C es el control negativo: sin ella, «B ve la carpeta» pasaría igual con un bug que
        // se la enseñara a todo el mundo.
        //
        // Ya NO van como `testInstrumentationRunnerArguments`: esos llegan al device como
        // `am instrument -e`, legibles en la línea de órdenes. Van dentro del APK de test, en un
        // asset que genera `generateE2eCredentials` (abajo) desde `e2e.properties`. Un argumento
        // del runner sigue ganando (`-Pandroid.testInstrumentationRunnerArguments.e2e_server_url=`
        // para la URL de LAN). B y C son opcionales: si faltan, los tests que las necesitan se
        // saltan (`E2ETestConfig.hasSharingAccounts`), en lugar de fallar.
    }

    testOptions {
        execution = "ANDROIDX_TEST_ORCHESTRATOR"
    }
    
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    
    signingConfigs {
        create("release") {
            // C1 fix: real release signing. Credentials come from local.properties
            // (local builds) or env vars (CI, same names as Shiori). The keystore
            // lives OUTSIDE the repo and local.properties is gitignored — never
            // commit the keystore or these secrets.
            val storePath = localProperties.getProperty("RELEASE_STORE_FILE") ?: System.getenv("RELEASE_STORE_FILE")
            val storePass = localProperties.getProperty("RELEASE_STORE_PASSWORD") ?: System.getenv("RELEASE_STORE_PASSWORD")
            val alias = localProperties.getProperty("RELEASE_KEY_ALIAS") ?: System.getenv("RELEASE_KEY_ALIAS")
            val keyPass = localProperties.getProperty("RELEASE_KEY_PASSWORD") ?: System.getenv("RELEASE_KEY_PASSWORD")
            if (storePath != null && storePass != null && alias != null && keyPass != null) {
                storeFile = file(storePath)
                storePassword = storePass
                keyAlias = alias
                keyPassword = keyPass
                releaseSigningReady = true
            }
        }
    }

    buildTypes {
        getByName("debug") {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-DEBUG"
            resValue("string", "app_name", "Apps for Nextcloud (Dev)")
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
            // C1 fix: use the real release signing config when its credentials
            // are present (local.properties or CI env). Falls back to the debug
            // keystore otherwise, so a dev release build still installs without a
            // release keystore configured.
            signingConfig = signingConfigs.getByName("release").takeIf { it.storeFile != null }
                ?: signingConfigs.getByName("debug")
            resValue("string", "app_name", "Apps for Nextcloud")
        }
    }

    // Dos variantes que sólo se diferencian en lo que depende de Google Play. `play` lleva el
    // diálogo de valoración (Play Core, en `src/androidPlay`); `fdroid` no lleva nada propietario,
    // que es lo que exigen F-Droid e IzzyOnDroid (en `src/androidFdroid`, la misma API sin hacer
    // nada). El resto del código es común.
    flavorDimensions += "store"
    productFlavors {
        create("play") {
            dimension = "store"
            isDefault = true
        }
        create("fdroid") {
            dimension = "store"
        }
    }
    
    buildFeatures {
        compose = true
        buildConfig = true
    }
    
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    
    dependencies {
        debugImplementation(compose.uiTooling)

        // El diálogo de valoración de Play (`review/StoreReview.kt` de la variante play).
        "playImplementation"(libs.play.review)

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

// C1 footgun guard (T0.4): a release build without the
// RELEASE_* credentials falls back to the debug keystore silently (deliberate,
// so dev release builds still install — see buildTypes above). Shout when that
// combination is actually scheduled so a debug-signed "release" never ships
// unnoticed.
gradle.taskGraph.whenReady {
    val releasePackaging = allTasks.any {
        // Con las variantes play/fdroid las tareas son packagePlayRelease, packageFdroidRelease…
        it.project == project && Regex("package\\w*Release(Bundle)?").matches(it.name)
    }
    if (releasePackaging && !releaseSigningReady) {
        logger.error(
            """
            |⚠️ ============================================================
            |⚠️  RELEASE SIGNED WITH THE *DEBUG* KEYSTORE
            |⚠️  Missing RELEASE_STORE_FILE / RELEASE_STORE_PASSWORD /
            |⚠️  RELEASE_KEY_ALIAS / RELEASE_KEY_PASSWORD (local.properties or env).
            |⚠️  DO NOT distribute this APK/AAB.
            |⚠️ ============================================================
            """.trimMargin()
        )
    }
}

// E2E credentials → an asset of the TEST APK only (see defaultConfig). Only the `E2E_*` keys of the
// gitignored e2e.properties, never the comments. The app APK never gets it.
abstract class GenerateE2eCredentials : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val source: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun write() {
        val all = Properties()
        source.files.filter { it.exists() }.forEach { f -> f.inputStream().use { all.load(it) } }
        val e2e = Properties()
        all.stringPropertyNames().filter { it.startsWith("E2E_") }.forEach { e2e.setProperty(it, all.getProperty(it)) }
        val dir = outputDir.get().asFile.apply { deleteRecursively(); mkdirs() }
        val text = StringWriter().also { e2e.store(it, null) }.toString()
            .lines().filterNot { it.startsWith("#") }.joinToString("\n")
        File(dir, "e2e_credentials.properties").writeText(text)
    }
}

val generateE2eCredentials = tasks.register<GenerateE2eCredentials>("generateE2eCredentials") {
    source.from(e2ePropertiesFile)
    outputDir.set(layout.buildDirectory.dir("generated/e2eCredentials"))
}

androidComponents {
    onVariants { variant ->
        variant.androidTest?.sources?.assets
            ?.addGeneratedSourceDirectory(generateE2eCredentials, GenerateE2eCredentials::outputDir)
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
