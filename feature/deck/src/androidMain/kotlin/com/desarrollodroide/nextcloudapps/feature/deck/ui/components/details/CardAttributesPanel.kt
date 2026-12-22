package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.MorphingShape

/**
 * The card attribute panel: **a single** container with one row per attribute, which is edited in a dialog.
 *
 * An attribute that **has no value does not get a row**: it goes to the pile of chips at the end
 * ([CardAttributeChip]). A whole row costs as much to say something is empty as to say something.
 */
@Composable
fun CardAttributesPanel(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        content = content,
    )
}

/**
 * A panel row: the icon, the attribute name in small caps, its value below and the pencil on the right.
 *
 * The pencil is only the signal that it can be tapped: **the whole row** is the target, much bigger than an
 * `IconButton` at the screen edge.
 *
 * All icons use the **same tone** (`secondaryContainer`). Colour means something elsewhere on this screen (labels,
 * card colour), and a tinted icon would promise a link that does not exist. The **shape does change** per attribute:
 * it encodes nothing else here and gives a second cue to recognise the row at a glance. It also morphs on press, like
 * the Settings rows and the board cards.
 *
 * [onEdit] set to `null` leaves the row as plain information, with no pencil and no press handling, which is what an
 * archived card gets.
 */
@Composable
fun CardAttributeRow(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    /** Identifier for E2E tests; without it the row can only be found by its text. */
    testTag: String? = null,
    restShape: ExpressiveShape = ExpressiveShape.Cookie,
    pressShape: ExpressiveShape = ExpressiveShape.Clover,
    onEdit: (() -> Unit)? = null,
    value: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val morph by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow),
        label = "attrMorph",
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .then(
                if (onEdit != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                        onClick = onEdit,
                    )
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(MorphingShape(restShape, pressShape, morph))
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 14.dp)
        ) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Box(modifier = Modifier.padding(top = 4.dp)) { value() }
        }

        if (onEdit != null) {
            Icon(
                imageVector = Icons.Outlined.Edit,
                contentDescription = stringResource(R.string.deck_edit, label),
                modifier = Modifier
                    .padding(start = 8.dp)
                    .size(19.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The title of the action pile. Without it the chips hang under the rows without saying what they are for; with it,
 * they read as what the card **does not have yet**.
 */
@Composable
fun CardAttributeActionsLabel(modifier: Modifier = Modifier) {
    Text(
        text = stringResource(R.string.deck_add_to_card_upper),
        modifier = modifier,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * An attribute **without a value**: an outlined button with a **+** and what it will add.
 *
 * It is half the height of a row and sits inline with the other empty ones, so a freshly created card costs one line
 * of buttons instead of a row per empty attribute.
 *
 * The **+** first, the primary text and a strong outline make it read as **an action**. With the icon of the
 * attribute and grey text it would look like something already set.
 */
@Composable
fun CardAttributeChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null,
) {
    Row(
        modifier = modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .height(40.dp)
            .clip(RoundedCornerShape(50))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.Add,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = label,
            modifier = Modifier.padding(start = 8.dp),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}
