package com.desarrollodroide.nextcloudapps

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.tooling.preview.Preview
import com.desarrollodroide.nextcloudapps.review.InAppReviewPrompter

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalComposeUiApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            // `testTagsAsResourceId` expone los `Modifier.testTag(...)` de todo el árbol como
            // `resource-id` de Android. Sin esto, UiAutomator NO ve las etiquetas y cualquier
            // `By.res("bm_fab_add")` no encuentra nada — falla en silencio, sin decir por qué.
            //
            // Va en la raíz a posta: la propiedad la lee el dueño de la semántica, así que puesta
            // aquí cubre toda la app y ningún módulo tiene que acordarse de repetirla.
            //
            // Sólo afecta a los tests instrumentados; en runtime no cambia nada.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .semantics { testTagsAsResourceId = true }
            ) {
                App()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Cuenta los días de uso para decidir cuándo pedir la valoración (`InAppReviewHost`).
        InAppReviewPrompter(this).recordUse()
    }
}

@Preview
@Composable
fun AppAndroidPreview() {
    App()
}
