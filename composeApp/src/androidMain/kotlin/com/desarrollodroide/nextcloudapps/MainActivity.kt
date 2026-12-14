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
            // `testTagsAsResourceId` exposes the `Modifier.testTag(...)` of the whole tree as
            // Android `resource-id`. Without this, UiAutomator does NOT see the tags and any
            // `By.res("bm_fab_add")` finds nothing — it fails silently, without saying why.
            //
            // It sits at the root on purpose: the semantics owner reads the property, so putting it
            // here covers the whole app and no module has to remember to repeat it.
            //
            // It only affects instrumented tests; at runtime nothing changes.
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
        // Counts days of use to decide when to ask for a review (`InAppReviewHost`).
        InAppReviewPrompter(this).recordUse()
    }
}

@Preview
@Composable
fun AppAndroidPreview() {
    App()
}
