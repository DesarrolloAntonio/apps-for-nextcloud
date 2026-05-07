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
                commonMain {
                    dependencies {
                        implementation(composeDeps.runtime)
                        implementation(composeDeps.foundation)
                        // commonMain uses the bundled material3 (`1.9.0`).
                        // The Expressive override only goes on androidMain
                        // — material3 1.11-alpha is published WITHOUT klibs
                        // for the new `uikit*` iOS targets used by CMP 1.10,
                        // so adding it here would break the iOS build.
                        // commonMain code therefore must NOT use APIs that
                        // only exist in 1.11+ (e.g. `MaterialShapes`,
                        // `MaterialExpressiveTheme`).
                        implementation(composeDeps.material3)
                        implementation(composeDeps.materialIconsExtended)
                        implementation(composeDeps.material)
                        implementation(composeDeps.ui)
                        implementation(composeDeps.components.resources)
                        implementation(composeDeps.components.uiToolingPreview)
                    }
                }
                // Android-only override: bumps material3 to 1.11-alpha so
                // androidMain code can use the M3 Expressive widgets
                // (`HorizontalFloatingToolbar`, `ButtonGroup`, `ToggleButton`
                // shapes…). On Android, Gradle resolves the higher version.
                findByName("androidMain")?.dependencies {
                    implementation(libs.findLibrary("compose-material3-expressive").get())
                }
            }
        }
    }
}
