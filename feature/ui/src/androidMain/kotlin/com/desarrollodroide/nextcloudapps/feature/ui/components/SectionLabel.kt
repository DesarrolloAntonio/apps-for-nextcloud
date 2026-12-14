package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The title of a sidebar section — "QUICK ACCESS", "FOLDERS", "CATEGORIES" — from the design.
 *
 * It exists because the three screens that needed it each wrote it their own way: Bookmarks with
 * `titleSmall` in primary, Notes the same but with another margin, and News with `titleMedium`
 * `SemiBold` in `onSurface` — three sizes, two colors and three spacings for the same thing. In
 * small caps it does not compete with the rows it heads, which is what News's did: it weighed as
 * much as the filters themselves.
 */
@Composable
fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 6.dp, top = 8.dp, bottom = 10.dp),
    )
}
