import com.desarrollodroide.nextcloudapps.libs
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.jetbrains.kotlin.compose.compiler.gradle.ComposeCompilerGradlePluginExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType

class ComposeMultiplatformConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        with(pluginManager) {
            apply(libs.findPlugin("jetbrainsCompose").get().get().pluginId)
            apply(libs.findPlugin("compose.compiler").get().get().pluginId)
        }

        extensions.configure<ComposeCompilerGradlePluginExtension> {
            targetKotlinPlatforms.set(setOf(KotlinPlatformType.androidJvm))
        }

        extensions.configure<KotlinMultiplatformExtension> {
            sourceSets.apply {
                // Only in androidMain: iOS is SwiftUI and draws not a pixel of Compose, so in commonMain it would
                // only make Kotlin/Native link Compose + Skia (skiko) into the framework for nothing.
                //
                // material3 uses its 1.11 alpha (Expressive) here. That version publishes no klibs for
                // the `uikit*` targets, which is fine because only Android uses it.
                findByName("androidMain")?.dependencies {
                    implementation(libs.findLibrary("compose-runtime").get())
                    implementation(libs.findLibrary("compose-foundation").get())
                    implementation(libs.findLibrary("compose-ui").get())
                    implementation(libs.findLibrary("compose-ui-tooling-preview").get())
                    implementation(libs.findLibrary("compose-material3-expressive").get())
                    implementation(libs.findLibrary("compose-material-icons-extended").get())
                }
            }
        }
    }
}
