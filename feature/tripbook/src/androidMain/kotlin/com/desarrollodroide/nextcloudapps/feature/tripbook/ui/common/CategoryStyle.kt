package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.BeachAccess
import androidx.compose.material.icons.filled.Castle
import androidx.compose.material.icons.filled.Church
import androidx.compose.material.icons.filled.DirectionsBoat
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.DownhillSkiing
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Fastfood
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Festival
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Hiking
import androidx.compose.material.icons.filled.Hotel
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.Park
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Pool
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Tour
import androidx.compose.material.icons.filled.Water
import androidx.compose.material.icons.filled.WineBar
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.ui.components.AccentColors
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.asShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.colors
import com.desarrollodroide.nextcloudapps.model.tripbook.BuiltInCategory
import com.desarrollodroide.nextcloudapps.model.tripbook.CategoryLook
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceCategory
import com.desarrollodroide.nextcloudapps.tripbook.R

/** What a category is drawn with. One of [icon] and [emoji] is always there. */
@Immutable
data class CategoryStyle(
    val icon: ImageVector?,
    val emoji: String?,
    val accent: ExpressiveAccent,
    val shape: ExpressiveShape,
)

/** The names of the server, which are the ones of Material Design Icons. */
val CATEGORY_ICONS: Map<String, ImageVector> = linkedMapOf(
    "map-marker" to Icons.Filled.Place,
    "silverware-fork-knife" to Icons.Filled.Restaurant,
    "food" to Icons.Filled.Fastfood,
    "coffee" to Icons.Filled.LocalCafe,
    "glass-wine" to Icons.Filled.WineBar,
    "home-city" to Icons.Filled.LocationCity,
    "tent" to Icons.Filled.Festival,
    "beach" to Icons.Filled.BeachAccess,
    "pool" to Icons.Filled.Pool,
    "spa" to Icons.Filled.Spa,
    "pine-tree" to Icons.Filled.Park,
    "waterfall" to Icons.Filled.Water,
    "image-filter-hdr" to Icons.Filled.Terrain,
    "binoculars" to Icons.Filled.Explore,
    "church" to Icons.Filled.Church,
    "bank" to Icons.Filled.AccountBalance,
    "camera" to Icons.Filled.PhotoCamera,
    "ferry" to Icons.Filled.DirectionsBoat,
    "car" to Icons.Filled.DirectionsCar,
    "bike" to Icons.AutoMirrored.Filled.DirectionsBike,
    "ski" to Icons.Filled.DownhillSkiing,
    "star" to Icons.Filled.Star,
    "heart" to Icons.Filled.Favorite,
    "flag" to Icons.Filled.Flag,
)

/** The accents that can be chosen here, with the word each one is saved as. */
val CATEGORY_COLORS: Map<String, ExpressiveAccent> = linkedMapOf(
    "orange" to ExpressiveAccent.Coral,
    "amber" to ExpressiveAccent.Gold,
    "green" to ExpressiveAccent.Sage,
    "blue" to ExpressiveAccent.Sky,
    "purple" to ExpressiveAccent.Lilac,
    "pink" to ExpressiveAccent.Rose,
)

/** The server has more colours than the app: each one is drawn with the nearest accent. */
private fun accentOf(color: String): ExpressiveAccent = CATEGORY_COLORS[color] ?: when (color) {
    "teal" -> ExpressiveAccent.Sage
    "olive" -> ExpressiveAccent.Gold
    "red", "brown" -> ExpressiveAccent.Coral
    else -> ExpressiveAccent.Lilac
}

fun styleOf(category: PlaceCategory): CategoryStyle {
    val icon = CATEGORY_ICONS[category.icon]
    // A name the app does not know is a word; an emoji is not.
    val emoji = category.icon.takeIf { icon == null && it.isNotBlank() && it.none { char -> char.code < ASCII } }
    return CategoryStyle(
        icon = if (emoji != null) null else icon ?: Icons.Filled.Place,
        emoji = emoji,
        accent = accentOf(category.color),
        shape = ExpressiveShape.Squircle
    )
}

fun styleOf(category: BuiltInCategory): CategoryStyle = when (category) {
    BuiltInCategory.GENERAL ->
        CategoryStyle(Icons.Filled.Place, null, ExpressiveAccent.Coral, ExpressiveShape.Sunny)
    BuiltInCategory.PLACE ->
        CategoryStyle(Icons.Filled.Castle, null, ExpressiveAccent.Gold, ExpressiveShape.Cookie)
    BuiltInCategory.HOTEL ->
        CategoryStyle(Icons.Filled.Hotel, null, ExpressiveAccent.Lilac, ExpressiveShape.Burst)
    BuiltInCategory.TOUR ->
        CategoryStyle(Icons.Filled.Tour, null, ExpressiveAccent.Sky, ExpressiveShape.Clover)
    BuiltInCategory.ROUTE ->
        CategoryStyle(Icons.Filled.Hiking, null, ExpressiveAccent.Sage, ExpressiveShape.Flower)
}

val CategoryLook.style: CategoryStyle
    get() = custom?.let(::styleOf) ?: styleOf(builtIn ?: BuiltInCategory.GENERAL)

@get:StringRes
val BuiltInCategory.label: Int
    get() = when (this) {
        BuiltInCategory.GENERAL -> R.string.tripbook_category_general
        BuiltInCategory.PLACE -> R.string.tripbook_category_place
        BuiltInCategory.HOTEL -> R.string.tripbook_category_hotel
        BuiltInCategory.TOUR -> R.string.tripbook_category_tour
        BuiltInCategory.ROUTE -> R.string.tripbook_category_route
    }

@Composable
fun CategoryLook.name(): String = custom?.name ?: stringResource((builtIn ?: BuiltInCategory.GENERAL).label)

/** The icon of a category in its shape. It says nothing to TalkBack: its name is always beside it. */
@Composable
fun CategoryMark(
    style: CategoryStyle,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    colors: AccentColors = style.accent.colors(),
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(style.shape.asShape())
            .background(colors.container)
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center
    ) {
        CategoryGlyph(style, size * GLYPH_SHARE, colors)
    }
}

/** The mark over the photo of a place. Without one it is on its own colour, and turned around it can still be seen. */
@Composable
fun CategoryMarkOver(style: CategoryStyle, hasPhoto: Boolean, size: Dp, modifier: Modifier = Modifier) {
    val colors = style.accent.colors()
    CategoryMark(style, modifier, size, if (hasPhoto) colors else AccentColors(colors.onContainer, colors.container))
}

@Composable
fun CategoryGlyph(style: CategoryStyle, size: Dp, colors: AccentColors = style.accent.colors()) {
    if (style.emoji != null) {
        Text(text = style.emoji, fontSize = with(LocalDensity.current) { (size * EMOJI_SHARE).toSp() })
    } else {
        Icon(
            imageVector = style.icon ?: Icons.Filled.Place,
            contentDescription = null,
            tint = colors.onContainer,
            modifier = Modifier.size(size)
        )
    }
}

private const val ASCII = 128
private const val GLYPH_SHARE = 0.48f

/** The line of an emoji is taller than its drawing. */
private const val EMOJI_SHARE = 0.85f
