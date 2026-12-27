package com.desarrollodroide.nextcloudapps.feature.deck.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.deck.utils.ColorUtils
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.deck.userColorHex
import com.desarrollodroide.nextcloudapps.model.deck.userInitial

/**
 * A person. The color and the initial come from `core/model`, like the ones of iOS, so the same person looks the same
 * on the board, in a card, in the comments and when sharing.
 *
 * @param name the one they have in Nextcloud. Without it the initial is the one of the [uid].
 */
@Composable
fun UserAvatar(
    uid: String,
    name: String?,
    size: Dp,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight = FontWeight.Bold,
    shape: Shape = CircleShape
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(ColorUtils.parseColorString(userColorHex(uid))),
        contentAlignment = Alignment.Center
    ) {
        Text(text = userInitial(name, uid), color = Color.White, fontSize = fontSize, fontWeight = fontWeight)
    }
}

/** A ring around an avatar, to tell it from the one that it overlaps. */
fun Modifier.avatarRing(color: Color, width: Dp): Modifier = clip(CircleShape).background(color).padding(width)

@ThemePreviews
@Composable
private fun UserAvatarPreview() {
    AppTheme {
        Row(modifier = Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DeckPreviewData.owners.forEach { UserAvatar(it.uid, it.displayname, size = 40.dp, fontSize = 16.sp) }
        }
    }
}
