plugins {
    alias(libs.plugins.nextcloudapps.kotlinMultiplatform)
    alias(libs.plugins.nextcloudapps.composeMultiplatform)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.core.common)
            implementation(projects.core.model)
            api(projects.core.domain)
            implementation(projects.feature.ui)
            
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.androidx.lifecycle.viewmodel)
            implementation(libs.androidx.lifecycle.runtimeCompose)
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.composeVM)
            implementation(libs.navigation.compose)
            implementation("com.desarrollodroide.reorderable:reorderable:1.0.0")
            implementation(libs.compose.dnd) // TODO: remove after migrating ReorderStacksSheet + StackColumn
            implementation(libs.kotlinx.datetime)
            implementation(libs.multiplatform.markdown.renderer.m3)
        }
        
        androidMain.dependencies {
            implementation(libs.androidx.ui.tooling)
            // Adaptive layouts for tablets
            implementation(libs.compose.material3.adaptive)
            implementation(libs.compose.material3.adaptive.layout)
            implementation(libs.compose.material3.adaptive.navigation)
        }
    }
}
