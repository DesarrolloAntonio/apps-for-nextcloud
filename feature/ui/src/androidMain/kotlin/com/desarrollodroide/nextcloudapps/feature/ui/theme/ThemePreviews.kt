package com.desarrollodroide.nextcloudapps.feature.ui.theme

import android.content.res.Configuration
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview

/** In light and in dark. It goes with `AppTheme`, which looks at which of the two it is. */
@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
annotation class ThemePreviews

/** A whole screen in the sizes where it can break: the smallest phone and the tablets, upright and on their side. */
@Preview(name = "Small phone", device = "spec:width=320dp,height=480dp,dpi=160")
@Preview(name = "Tablet 7\"", device = "spec:width=600dp,height=1024dp,dpi=160")
@Preview(name = "Tablet 10\"", device = "spec:width=800dp,height=1280dp,dpi=160")
@Preview(name = "Tablet 10\" landscape", device = "spec:width=1280dp,height=800dp,dpi=160")
@Preview(name = "Pixel Tablet", device = Devices.PIXEL_TABLET)
annotation class ScreenSizePreviews
