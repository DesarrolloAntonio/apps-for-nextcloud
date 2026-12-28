package com.desarrollodroide.nextcloudapps.feature.login.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.common.utils.openUrl
import com.desarrollodroide.nextcloudapps.login.R
import com.desarrollodroide.nextcloudapps.model.AppLinks
import com.desarrollodroide.nextcloudapps.ui.R as UiR

// The gradient is computed from the theme by darkening the primary color, so it works in light and
// dark and with all nine palettes (a fixed Nextcloud blue would clash with the rest of the app).
@Composable
internal fun loginBackgroundBrush(): Brush = Brush.linearGradient(
    loginBackgroundColors(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.inversePrimary)
)

/**
 * All that goes on it is white, the icons of the status bar too. The primary color of a dark theme is a light one, so
 * there it starts from `inversePrimary`, which is the primary of the light theme.
 */
internal fun loginBackgroundColors(primary: Color, inversePrimary: Color): List<Color> {
    val base = if (primary.luminance() <= inversePrimary.luminance()) primary else inversePrimary
    return listOf(
        base,
        lerp(base, Color.Black, 0.35f),
        lerp(base, Color.Black, 0.72f),
    )
}

@Composable
internal fun FloatingCloudsDecoration() {
    Box(modifier = Modifier.fillMaxSize()) {
        // Cloud 1 - top left
        Icon(
            imageVector = Icons.Default.Cloud,
            contentDescription = null,
            modifier = Modifier
                .size(80.dp)
                .offset(x = (-20).dp, y = 60.dp),
            tint = Color.White.copy(alpha = 0.1f)
        )

        // Cloud 2 - top right
        Icon(
            imageVector = Icons.Default.Cloud,
            contentDescription = null,
            modifier = Modifier
                .size(60.dp)
                .align(Alignment.TopEnd)
                .offset(x = 10.dp, y = 100.dp),
            tint = Color.White.copy(alpha = 0.08f)
        )

        // Cloud 3 - middle
        Icon(
            imageVector = Icons.Default.Cloud,
            contentDescription = null,
            modifier = Modifier
                .size(50.dp)
                .align(Alignment.CenterEnd)
                .offset(x = 20.dp, y = (-50).dp),
            tint = Color.White.copy(alpha = 0.06f)
        )

        // Cloud 4 - bottom left
        Icon(
            imageVector = Icons.Default.Cloud,
            contentDescription = null,
            modifier = Modifier
                .size(45.dp)
                .align(Alignment.BottomStart)
                .offset(x = 30.dp, y = (-100).dp),
            tint = Color.White.copy(alpha = 0.05f)
        )
    }
}

@Composable
internal fun LogoSection() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Glow effect behind cloud icon
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(140.dp)
        ) {
            // Glow circle
            Box(
                modifier = Modifier
                    .size(120.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.2f))
                    .blur(20.dp)
            )

            // Circular shadow with radial gradient
            Box(
                modifier = Modifier
                    .size(110.dp)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.3f),
                                Color.Black.copy(alpha = 0.15f),
                                Color.Transparent
                            )
                        )
                    )
            )

            // Cloud icon
            Icon(
                imageVector = Icons.Default.Cloud,
                contentDescription = stringResource(R.string.login_nextcloud),
                modifier = Modifier.size(80.dp),
                tint = Color.White
            )
        }

        Text(
            text = stringResource(UiR.string.common_apps_for_nextcloud),
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )

        Text(
            text = stringResource(R.string.login_app_names),
            fontSize = 14.sp,
            color = Color.White.copy(alpha = 0.8f),
            textAlign = TextAlign.Center
        )
    }
}

@Composable
internal fun FooterSection() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Shield,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = Color.White.copy(alpha = 0.7f)
            )
            Text(
                text = stringResource(R.string.login_your_data_stays_on_your_server),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.7f)
            )
        }

        // Each button only exists if there is a URL to open (see `AppLinks`); without one it is not
        // drawn. The "·" separator only makes sense if both are there.
        if (AppLinks.hasPrivacyPolicy || AppLinks.hasHelp) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                // Without vertical centering, the "·" (a bare Text) sits higher than the two
                // TextButtons, which are taller.
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (AppLinks.hasPrivacyPolicy) {
                    TextButton(
                        onClick = { openUrl(AppLinks.PRIVACY_POLICY) },
                        modifier = Modifier.testTag("login_privacy")
                    ) {
                        Text(
                            text = stringResource(UiR.string.common_privacy_policy),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.6f)
                        )
                    }
                }
                if (AppLinks.hasPrivacyPolicy && AppLinks.hasHelp) {
                    Text(
                        text = "·",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.6f)
                    )
                }
                if (AppLinks.hasHelp) {
                    TextButton(
                        onClick = { openUrl(AppLinks.HELP) },
                        modifier = Modifier.testTag("login_help")
                    ) {
                        Text(
                            text = stringResource(UiR.string.common_help),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.6f)
                        )
                    }
                }
            }
        }
    }
}

// ============== PREVIEWS ==============
