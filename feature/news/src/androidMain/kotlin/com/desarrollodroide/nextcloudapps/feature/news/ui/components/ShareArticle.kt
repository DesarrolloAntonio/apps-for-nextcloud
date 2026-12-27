package com.desarrollodroide.nextcloudapps.feature.news.ui.components

import android.content.Context
import android.content.Intent
import com.desarrollodroide.nextcloudapps.model.news.NewsItem

/** Offers the address of [item] to other apps. Without one there is nothing to share. */
internal fun Context.shareArticle(item: NewsItem, chooserTitle: String? = null) {
    val url = item.url?.takeIf { it.isNotBlank() } ?: return
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, url)
        putExtra(Intent.EXTRA_SUBJECT, item.title.orEmpty())
    }
    startActivity(Intent.createChooser(intent, chooserTitle))
}
