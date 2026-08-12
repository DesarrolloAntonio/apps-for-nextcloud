package com.desarrollodroide.nextcloudapps.feature.deck.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import com.desarrollodroide.nextcloudapps.model.deck.userColorHex
import com.desarrollodroide.nextcloudapps.model.deck.userInitial
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import org.jetbrains.compose.ui.tooling.preview.Preview

/**
 * QA 2026-08-12: esto pintaba a **todo el mundo** del color primario del tema y con **dos**
 * iniciales, mientras que el avatar de la tarjeta (`CardIndicators`) usaba un color por persona y
 * **una** inicial. La misma persona salía distinta según la pantalla. Ahora las dos tiran de
 * `userColorHex`/`userInitial` (`core/model`), que es también lo que usa iOS.
 */
@Composable
fun UserAvatar(
    owner: Owner,
    size: Dp
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(parseUserColor(owner.uid)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = userInitial(owner.displayname, owner.uid),
            style = MaterialTheme.typography.bodySmall,
            color = Color.White,
            fontWeight = FontWeight.Bold
        )
    }
}

private fun parseUserColor(uid: String): Color {
    val value = userColorHex(uid).toLong(16)
    return Color(
        red = ((value shr 16) and 0xFF) / 255f,
        green = ((value shr 8) and 0xFF) / 255f,
        blue = (value and 0xFF) / 255f
    )
}

@Preview
@Composable
fun UserAvatarPreview() {
    MaterialTheme {
        Surface(
            modifier = Modifier.padding(16.dp)
        ) {
            UserAvatar(
                owner = DeckPreviewData.sampleOwner,
                size = 40.dp
            )
        }
    }
}

