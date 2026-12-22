package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.deck.utils.ColorUtils
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.ui.R as UiR

@Composable
fun SelectableLabelChip(
    label: Label,
    showRemoveIcon: Boolean,
    /** `null` = the chip is only the displayed value, not a control: it neither taps nor steals the touch. */
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val labelColor = ColorUtils.parseColorString(label.color)
    val textColor = ColorUtils.getContrastColor(labelColor)

    val surfaceModifier = modifier.height(32.dp)
    val content: @Composable () -> Unit = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp)
        ) {
            Text(
                text = label.title,
                color = textColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            if (showRemoveIcon) {
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(UiR.string.common_remove),
                    modifier = Modifier.size(14.dp),
                    tint = textColor.copy(alpha = 0.7f)
                )
            }
        }
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(16.dp),
            color = labelColor,
            modifier = surfaceModifier,
            content = content,
        )
    } else {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = labelColor,
            modifier = surfaceModifier,
            content = content,
        )
    }
}
