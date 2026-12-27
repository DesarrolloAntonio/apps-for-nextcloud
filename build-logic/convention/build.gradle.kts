plugins {
    `kotlin-dsl`
    kotlin("jvm") version libs.versions.kotlin.get()
}

group = "com.desarrollodroide.nextcloudapps.buildlogic"

dependencies {
    compileOnly(libs.plugins.kotlin.serialization.toDep())
    compileOnly(libs.plugins.androidApplication.toDep())
    compileOnly(libs.plugins.androidLibrary.toDep())
    compileOnly(libs.plugins.jetbrainsCompose.toDep())
    compileOnly(libs.plugins.kotlinMultiplatform.toDep())
    compileOnly(libs.plugins.compose.compiler.toDep())
}

fun Provider<PluginDependency>.toDep() = map {
    "${it.pluginId}:${it.pluginId}.gradle.plugin:${it.version}"
}

tasks {
    validatePlugins {
        enableStricterValidation = true
        failOnWarning = true
    }
}

gradlePlugin {
    plugins {
        register("kotlinMultiplatform"){
            id = "com.desarrollodroide.nextcloudapps.kotlinMultiplatform"
            implementationClass = "KotlinMultiplatformConventionPlugin"
        }
        register("composeMultiplatform"){
            id = "com.desarrollodroide.nextcloudapps.composeMultiplatform"
            implementationClass = "ComposeMultiplatformConventionPlugin"
        }
        register("feature"){
            id = "com.desarrollodroide.nextcloudapps.feature"
            implementationClass = "FeatureConventionPlugin"
        }
    }
}
