package com.desarrollodroide.nextcloudapps.feature.news.ui.adaptive

import android.os.Parcel
import android.os.Parcelable
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.WindowAdaptiveInfo
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.navigation.BackNavigationBehavior
import androidx.compose.material3.adaptive.navigation.ThreePaneScaffoldNavigator
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsFilter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** What the detail pane shows. It is [Parcelable] because the scaffold saves where one is. */
internal sealed class NewsDestination : Parcelable {

    /** The articles of a feed, of a folder or, without either, of the whole account. */
    data class Articles(
        val feedId: Long? = null,
        val folderId: Long? = null,
        val filter: NewsFilter = NewsFilter.UNREAD
    ) : NewsDestination() {
        override fun writeToParcel(parcel: Parcel, flags: Int) {
            parcel.writeInt(0) // Type indicator
            parcel.writeLong(feedId ?: -1)
            parcel.writeLong(folderId ?: -1)
            parcel.writeString(filter.name)
        }
    }

    data class Article(val itemId: Long) : NewsDestination() {
        override fun writeToParcel(parcel: Parcel, flags: Int) {
            parcel.writeInt(1) // Type indicator
            parcel.writeLong(itemId)
        }
    }

    data object Settings : NewsDestination() {
        override fun writeToParcel(parcel: Parcel, flags: Int) {
            parcel.writeInt(2) // Type indicator
        }
    }

    override fun describeContents(): Int = 0

    companion object {
        @JvmField
        val CREATOR: Parcelable.Creator<NewsDestination> = object : Parcelable.Creator<NewsDestination> {
            override fun createFromParcel(parcel: Parcel): NewsDestination = when (val type = parcel.readInt()) {
                0 -> Articles(
                    feedId = parcel.readLong().takeIf { it != -1L },
                    folderId = parcel.readLong().takeIf { it != -1L },
                    filter = NewsFilter.valueOf(parcel.readString() ?: NewsFilter.UNREAD.name)
                )
                1 -> Article(parcel.readLong())
                2 -> Settings
                else -> throw IllegalArgumentException("Unknown NewsDestination: $type")
            }

            override fun newArray(size: Int): Array<NewsDestination?> = arrayOfNulls(size)
        }
    }
}

/** Where one is in News and how one moves: the feeds are the list pane, and everything else goes in the detail one. */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Stable
internal class NewsPanes(
    val navigator: ThreePaneScaffoldNavigator<NewsDestination>,
    private val scope: CoroutineScope
) {
    /** Null before anything has been opened. */
    val destination: NewsDestination? get() = navigator.currentDestination?.contentKey

    val canGoBack: Boolean get() = navigator.canNavigateBack(BackNavigationBehavior.PopLatest)

    suspend fun goTo(destination: NewsDestination) {
        navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, destination)
    }

    fun open(destination: NewsDestination) {
        scope.launch { goTo(destination) }
    }

    /** From an article or the settings, to what was in the pane before. */
    fun back() {
        scope.launch { navigator.navigateBack(BackNavigationBehavior.PopLatest) }
    }

    /** From the articles to the feeds, on a phone. */
    fun backToFeeds() {
        scope.launch { navigator.navigateBack(BackNavigationBehavior.PopUntilScaffoldValueChange) }
    }
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
internal fun rememberNewsPanes(windowInfo: WindowAdaptiveInfo): NewsPanes {
    // With an explicit directive, so that the scaffold gets right whether there is one pane or two.
    val navigator = rememberListDetailPaneScaffoldNavigator<NewsDestination>(
        scaffoldDirective = calculatePaneScaffoldDirective(windowInfo)
    )
    val scope = rememberCoroutineScope()
    return remember(navigator, scope) { NewsPanes(navigator, scope) }
}
