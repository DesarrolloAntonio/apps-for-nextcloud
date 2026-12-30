package com.desarrollodroide.nextcloudapps.feature.news.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.common.utils.compactCount

/**
 * How many articles there are in a row of the sidebar. With none, nothing is drawn.
 *
 * @param isResult they are the ones that a search has found, and not the unread ones: it goes in another color.
 */
@Composable
internal fun CountPill(
    count: Int,
    isResult: Boolean,
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
) {
    if (count <= 0) return
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = if (isResult) colors.tertiary else colors.primary
    ) {
        Text(
            text = compactCount(count),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = if (isResult) colors.onTertiary else colors.onPrimary,
            modifier = Modifier.padding(padding)
        )
    }
}
