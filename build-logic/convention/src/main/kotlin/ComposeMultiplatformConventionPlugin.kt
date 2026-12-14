import com.desarrollodroide.nextcloudapps.libs
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.getByType
import org.jetbrains.compose.ComposeExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

class ComposeMultiplatformConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        with(pluginManager) {
            apply(libs.findPlugin("jetbrainsCompose").get().get().pluginId)
            apply(libs.findPlugin("compose.compiler").get().get().pluginId)
        }

        val composeDeps = extensions.getByType<ComposeExtension>().dependencies

        extensions.configure<KotlinMultiplatformExtension> {
            sourceSets.apply {
                // Exception: `components.resources`. The Compose Resources generator emits the
                // `Res` class in commonMain for every target even if the files live in
                // androidMain, so its runtime has to be here or the generated code does not compile.
                // It is the only thing that keeps Compose (and with it skiko) in the iOS binary.
                commonMain {
                    dependencies {
                        implementation(composeDeps.components.resources)
                    }
                }
                // The rest of Compose, ONLY in androidMain. iOS is SwiftUI and draws not a pixel of Compose,
                // so declaring it in commonMain would only make Kotlin/Native download and
                // link Compose + Skia (skiko) into the framework for nothing.
                //
                // material3 goes here in its 1.11-alpha version (Expressive): with no Compose commonMain,
                // the "don't use 1.11+ APIs" restriction is gone; it existed because that version
                // does not publish klibs for the `uikit*` targets.
                findByName("androidMain")?.dependencies {
                    implementation(composeDeps.runtime)
                    implementation(composeDeps.foundation)
                    implementation(composeDeps.materialIconsExtended)
                    implementation(composeDeps.material)
                    implementation(composeDeps.ui)
                    implementation(libs.findLibrary("compose-ui-tooling-preview").get())
                    implementation(libs.findLibrary("compose-material3-expressive").get())
                }
            }
        }
    }
}
