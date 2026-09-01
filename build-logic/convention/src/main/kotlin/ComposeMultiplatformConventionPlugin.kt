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
                // Excepción: `components.resources`. El generador de Compose Resources emite la
                // clase `Res` en commonMain para todos los targets aunque los ficheros vivan en
                // androidMain, así que su runtime tiene que estar aquí o no compila el generado.
                // Es lo único que mantiene Compose (y con él skiko) en el binario de iOS.
                commonMain {
                    dependencies {
                        implementation(composeDeps.components.resources)
                    }
                }
                // El resto de Compose, SOLO en androidMain. iOS es SwiftUI y no pinta un pixel de Compose,
                // así que declararlo en commonMain sólo conseguía que Kotlin/Native bajara y
                // enlazara Compose + Skia (skiko) en el framework para nada.
                //
                // material3 va aquí en su versión 1.11-alpha (Expressive): al no existir ya el
                // commonMain de Compose, desaparece la restricción de "no uses APIs de 1.11+",
                // que existía porque esa versión no publica klibs para los targets `uikit*`.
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
