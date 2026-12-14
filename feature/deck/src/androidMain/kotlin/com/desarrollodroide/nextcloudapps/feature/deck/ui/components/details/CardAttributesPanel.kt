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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.MorphingShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.asShape

/**
 * The card attribute panel: **a single** container with one row per attribute.
 *
 * Each attribute used to have its own `Card` with an icon + bold title header, a body and 16dp
 * of spacing to the next: four boxes (labels, assignees, dates, colour) for what is really one
 * block of properties. An unset date cost ~110dp of screen to say "+ Add due date", and the
 * colour took a grid of eleven circles always expanded. As rows, each attribute takes one line
 * and is edited in a dialog.
 *
 * And an attribute that **has no value does not get a row**: it goes to the pile of chips at
 * the end ([CardAttributeChip]). A whole row (44dp icon, small-caps title and a grey "No start
 * date") costs as much to say something is empty as to say something.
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
 * A panel row: the icon, the attribute name in small caps, its value below and the pencil on
 * the right.
 *
 * The pencil is only the signal that it can be tapped: **the whole row** is the target. With an
 * `IconButton` the touch area was 40dp at the screen edge; this way it is the full 300-odd dp
 * of the row, and the text does not need to be separated from the button.
 *
 * All icons use the **same tone** (`secondaryContainer`). Each attribute once had its own
 * (pink, sky, coral, sage, lilac), and with four or five rows in a row the panel looked like a
 * colour sampler: the colour promised a meaning it did not have. The icon identifies the
 * attribute; colour is reserved for what actually uses it (labels, card colour).
 *
 * The **shape does change** per attribute. It is not the same question as colour: colour means
 * something elsewhere on this screen, so tinting the icon promised a link that did not exist;
 * shape encodes nothing else here and gives a second cue to recognise the row at a glance. It
 * also morphs on press, like the Settings rows and the board cards.
 *
 * [onEdit] set to `null` leaves the row as plain information, with no pencil and no press
 * handling, which is what an archived card gets.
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
                contentDescription = "Edit $label",
                modifier = Modifier
                    .padding(start = 8.dp)
                    .size(19.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The title of the action pile: "ADD TO CARD".
 *
 * Without it the chips hung under the rows without saying what they are for; with it, it reads
 * as what the card **does not have yet**.
 */
@Composable
fun CardAttributeActionsLabel(modifier: Modifier = Modifier) {
    Text(
        text = "ADD TO CARD",
        modifier = modifier,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * An attribute **without a value**: an outlined button with a **+** and what it will add.
 *
 * It is half the height of a row and sits inline with the other empty ones, so a freshly
 * created card (no date, no start, no colour) costs one line of buttons instead of three rows
 * saying "No due date", "No start date", "None".
 *
 * It used to carry the attribute's own icon and grey text, which read like a label for
 * something already set. With the **+** first, primary text and a strong outline it reads as
 * what it is: **an action**.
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
