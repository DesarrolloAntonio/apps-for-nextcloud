package com.desarrollodroide.nextcloudapps.feature.ui.theme

import android.content.res.Configuration
import androidx.compose.ui.tooling.preview.Preview

/** In light and in dark. It goes with `AppTheme`, which looks at which of the two it is. */
@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
annotation class ThemePreviews
