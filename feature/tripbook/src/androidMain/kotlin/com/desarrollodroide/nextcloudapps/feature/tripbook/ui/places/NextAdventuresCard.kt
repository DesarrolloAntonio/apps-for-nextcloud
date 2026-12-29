package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places

import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.LARGE_PX
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.PlaceImage
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.PreviewData
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.growingWithText
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.style
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.ImageAccess
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceItem
import com.desarrollodroide.nextcloudapps.tripbook.R
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay

/**
 * What is still to be visited, with the photos of some of the [places]: they take turns, and can be moved with the
 * finger. A tap opens the one in view.
 */
@Composable
fun NextAdventuresCard(
    places: List<PlaceItem>,
    plannedCount: Int,
    images: ImageAccess?,
    onPlaceClick: (id: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pager = rememberPagerState { places.size }
    TakeTurns(pager)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(168.dp.growingWithText())
            .clip(RoundedCornerShape(28.dp))
    ) {
        HorizontalPager(
            state = pager,
            // The next photo is asked for before its turn, or it would come in empty.
            beyondViewportPageCount = 1,
            key = { places.getOrNull(it)?.id ?: it },
            modifier = Modifier.testTag("tb_next_adventures")
        ) { page ->
            places.getOrNull(page)?.let { item ->
                PlaceImage(
                    item.cover, images, item.category.style,
                    Modifier.fillMaxSize().clickable(role = Role.Button) { onPlaceClick(item.id) },
                    sizePx = LARGE_PX,
                    contentDescription = item.place.name,
                    glyphSize = 64.dp
                )
            }
        }
        // It stays while the photos go by: what is written would cross over itself.
        Box(Modifier.fillMaxSize().background(TITLE_SCRIM))
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Bottom,
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.tripbook_your_next_adventures),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    pluralStringResource(R.plurals.tripbook_places_to_visit, plannedCount, plannedCount),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White
                )
            }
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(0.5f)
            ) {
                Text(
                    places.getOrNull(pager.currentPage)?.place?.name.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White,
                    textAlign = TextAlign.End,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    // The photo is already read with it.
                    modifier = Modifier.clearAndSetSemantics {}
                )
                if (places.size > 1) Dots(places.size, pager.currentPage)
            }
        }
    }
}

@Composable
private fun Dots(count: Int, current: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(count) { index ->
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = if (index == current) 1f else 0.5f))
            )
        }
    }
}

/**
 * Goes on to the next page after a while, and after the last one to the first. Not with a finger on it, nor for who has
 * turned off the animations or has the screen read aloud: they move it themselves.
 */
@Composable
private fun TakeTurns(pager: PagerState) {
    val isDragged by pager.interactionSource.collectIsDraggedAsState()
    val accessibility = LocalContext.current.getSystemService(AccessibilityManager::class.java)
    // Who leaves the screen halfway from one page to the next finds it halfway when coming back.
    LaunchedEffect(pager) { if (pager.currentPageOffsetFraction != 0f) pager.scrollToPage(pager.currentPage) }
    LaunchedEffect(pager.settledPage, pager.pageCount, isDragged) {
        if (isDragged || pager.pageCount < 2 || currentCoroutineContext()[MotionDurationScale]?.scaleFactor == 0f) {
            return@LaunchedEffect
        }
        do delay(TURN_MS) while (accessibility?.isTouchExplorationEnabled == true)
        pager.animateScrollToPage((pager.settledPage + 1) % pager.pageCount)
    }
}

private const val TURN_MS = 6_000L

/** Darker than [PHOTO_SCRIM]: the title takes half of the card, and the photo can be of a white wall. */
private val TITLE_SCRIM = Brush.verticalGradient(
    0f to Color.Black.copy(alpha = 0.32f),
    0.45f to Color.Black.copy(alpha = 0.58f),
    1f to Color.Black.copy(alpha = 0.82f)
)

@ThemePreviews
@Composable
private fun NextAdventuresPreview() = AppTheme {
    NextAdventuresCard(
        places = listOf(PreviewData.planned, PreviewData.visited),
        plannedCount = 12,
        images = null,
        onPlaceClick = {},
        modifier = Modifier.padding(16.dp)
    )
}
