plugins {
    alias(libs.plugins.nextcloudapps.kotlinMultiplatform)
    alias(libs.plugins.nextcloudapps.composeMultiplatform)
}

kotlin {
    sourceSets {
        androidMain.dependencies {
            implementation(libs.kotlinx.datetime)
            api(projects.core.domain)
            implementation(projects.core.model)
            api(libs.haze)
            api(libs.haze.materials)
            implementation(libs.androidx.lifecycle.runtimeCompose)
            implementation(libs.coil.compose)
            implementation(libs.coil.network.ktor)
            implementation(libs.ktor.client.android)
            implementation(libs.multiplatform.markdown.renderer.m3)
            implementation(libs.androidx.activity.compose)
            // ShortcutManagerCompat: the Direct Share shortcuts of the share sheets.
            implementation(libs.androidx.core.ktx)
        }

        androidUnitTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.serialization.json)
        }
    }
}

// `UiMessageTextsTest` reads the texts of iOS: without this it would not run again when only they change.
tasks.withType<Test>().configureEach {
    inputs.files(fileTree(rootDir.resolve("iosApp")) { include("*/*.xcstrings") })
        .withPropertyName("iosTexts")
        .withPathSensitivity(PathSensitivity.RELATIVE)
}
