package com.desarrollodroide.nextcloudapps.feature.cospend.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.model.cospend.CospendLabel
import com.desarrollodroide.nextcloudapps.model.cospend.CospendMember

/** The colour that someone chose, as a background that can be read on in both themes. */
@Composable
@ReadOnlyComposable
private fun tintOf(color: Int, light: Float = 0.2f, dark: Float = 0.34f): Color {
    val background = MaterialTheme.colorScheme.background
    return lerp(background, Color(color).copy(alpha = 1f), if (background.luminance() < 0.5f) dark else light)
}

/** The emoji of a category on a tint of its colour. Without a category, a receipt. */
@Composable
fun CategoryIcon(category: CospendLabel?, modifier: Modifier = Modifier, size: Dp = 44.dp) {
    Box(
        contentAlignment = Alignment.Center,
        // Its name is written wherever it matters: read as an emoji it says something else.
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.32f))
            .background(category?.let { tintOf(it.color) } ?: MaterialTheme.colorScheme.surfaceContainerHigh)
            .clearAndSetSemantics { }
    ) {
        if (category?.icon.isNullOrBlank()) {
            Icon(
                Icons.AutoMirrored.Outlined.ReceiptLong,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(size * 0.5f)
            )
        } else {
            FixedText(category.icon, size * 0.48f)
        }
    }
}

/** The initial of someone on a tint of their colour. */
@Composable
fun MemberAvatar(member: CospendMember, modifier: Modifier = Modifier, size: Dp = 36.dp) {
    val color = Color(member.color).copy(alpha = 1f)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(tintOf(member.color, light = 0.35f, dark = 0.5f))
            .clearAndSetSemantics { }
    ) {
        val textColor = lerp(MaterialTheme.colorScheme.onSurface, color, 0.25f)
        FixedText(member.name.trim().take(1).uppercase(), size * 0.42f, textColor)
    }
}

/** The first ones of a project, one over the other, and how many more there are. */
@Composable
fun MemberStack(members: List<CospendMember>, background: Color, modifier: Modifier = Modifier) {
    val shown = members.take(if (members.size > MAX_IN_STACK) MAX_IN_STACK - 1 else MAX_IN_STACK)
    val rest = members.size - shown.size
    Row(modifier.clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(-OVERLAP)) {
        shown.forEach { MemberAvatar(it, Modifier.border(2.dp, background, CircleShape), size = 34.dp) }
        if (rest > 0) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(2.dp, background, CircleShape)
            ) {
                FixedText("+$rest", 13.dp, MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

/** A text that is a drawing: as big as its box, or it would not fit in it with large letters. */
@Composable
private fun FixedText(text: String, size: Dp, color: Color = Color.Unspecified) {
    val fontSize = with(LocalDensity.current) { size.toSp() }
    Text(text, fontSize = fontSize, lineHeight = fontSize, fontWeight = FontWeight.Bold, color = color, maxLines = 1)
}

private const val MAX_IN_STACK = 4
private val OVERLAP = 10.dp
