package com.desarrollodroide.nextcloudapps.feature.deck.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.deck.utils.ColorUtils
import com.desarrollodroide.nextcloudapps.model.deck.Label
import org.jetbrains.compose.ui.tooling.preview.Preview
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData

@Composable
fun LabelChip(label: Label) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(ColorUtils.parseColorString(label.color).copy(alpha = 0.2f))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = label.title,
            style = MaterialTheme.typography.bodySmall,
            color = ColorUtils.parseColorString(label.color)
        )
    }
}

@Preview
@Composable
fun LabelChipPreview() {
    MaterialTheme {
        LabelChip(
            label = DeckPreviewData.sampleLabel1
        )
    }
}

@Preview
@Composable
fun LabelChipPreviewMultiple() {
    MaterialTheme {
        Row {
            LabelChip(label = DeckPreviewData.sampleLabel1)
            Spacer(modifier = Modifier.width(4.dp))
            LabelChip(label = DeckPreviewData.sampleLabel2)
            Spacer(modifier = Modifier.width(4.dp))
            LabelChip(label = DeckPreviewData.sampleLabel3)
        }
    }
}

@Preview
@Composable
fun LabelChipPreviewFeature() {
    MaterialTheme {
        LabelChip(
            label = DeckPreviewData.sampleLabel4
        )
    }
}
