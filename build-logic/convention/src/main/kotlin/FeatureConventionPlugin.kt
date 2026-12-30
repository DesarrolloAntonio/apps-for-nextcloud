import com.android.build.api.dsl.LibraryExtension
import com.desarrollodroide.nextcloudapps.libs
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

/** A module with screens: what all of them need. Each one only adds what is its own. */
class FeatureConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        with(pluginManager) {
            apply(KotlinMultiplatformConventionPlugin::class.java)
            apply(ComposeMultiplatformConventionPlugin::class.java)
        }

        extensions.configure<LibraryExtension> {
            // When two modules give a text the same name, the app keeps one of them without a word. Lint checks it.
            resourcePrefix = "${target.name}_"
        }

        extensions.configure<KotlinMultiplatformExtension> {
            sourceSets.apply {
                getByName("commonMain").dependencies {
                    api(project(":core:domain"))
                    implementation(project(":core:model"))
                    implementation(libs.findLibrary("androidx-lifecycle-viewmodel").get())
                    implementation(libs.findLibrary("koin-core-viewmodel").get())
                }
                getByName("androidMain").dependencies {
                    implementation(project(":feature:ui"))
                    implementation(libs.findLibrary("androidx-lifecycle-runtimeCompose").get())
                    implementation(libs.findLibrary("koin-composeVM").get())
                    implementation(libs.findLibrary("navigation-compose").get())
                    implementation(libs.findLibrary("androidx-activity-compose").get())
                }
                getByName("commonTest").dependencies {
                    implementation(libs.findLibrary("kotlin-test").get())
                    implementation(libs.findLibrary("kotlinx-coroutines-test").get())
                }
            }
        }
    }
}
