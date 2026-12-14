package com.desarrollodroide.nextcloudapps.data.database.mappers

import com.desarrollodroide.nextcloudapps.common.utils.HtmlUtils
import com.desarrollodroide.nextcloudapps.data.database.entities.NewsFeedEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.NewsFolderEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.NewsItemEntity
import com.desarrollodroide.nextcloudapps.model.news.NewsFeed
import com.desarrollodroide.nextcloudapps.model.news.NewsFolder
import com.desarrollodroide.nextcloudapps.model.news.NewsItem
import com.desarrollodroide.nextcloudapps.model.news.NewsReadSyncStatus
import com.desarrollodroide.nextcloudapps.model.news.NewsStarSyncStatus
import com.desarrollodroide.nextcloudapps.network.model.response.news.NewsFeedDTO
import com.desarrollodroide.nextcloudapps.network.model.response.news.NewsFolderDTO
import com.desarrollodroide.nextcloudapps.network.model.response.news.NewsItemDTO
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

// === Entity -> Domain ===

fun NewsFolderEntity.toDomain(): NewsFolder = NewsFolder(
    id = id,
    name = name
)

fun NewsFeedEntity.toDomain(): NewsFeed = NewsFeed(
    id = id,
    url = url,
    title = title,
    faviconLink = faviconLink,
    added = added,
    folderId = folderId,
    unreadCount = unreadCount,
    ordering = ordering,
    link = link,
    pinned = pinned,
    updateErrorCount = updateErrorCount,
    lastUpdateError = lastUpdateError
)

/**
 * Images are upgraded to `https` here, when reading, and not when saving: that way rows already in
 * the database are covered too, with no migration. The why is in `HtmlUtils.upgradeToHttps`.
 */
fun NewsItemEntity.toDomain(): NewsItem = NewsItem(
    id = id,
    guid = guid,
    guidHash = guidHash,
    url = url,
    title = title,
    author = author,
    pubDate = pubDate,
    body = HtmlUtils.upgradeHtmlImagesToHttps(body),
    enclosureMime = enclosureMime,
    enclosureLink = HtmlUtils.upgradeToHttps(enclosureLink),
    mediaThumbnail = HtmlUtils.upgradeToHttps(mediaThumbnail),
    mediaDescription = mediaDescription,
    feedId = feedId,
    unread = unread,
    starred = starred,
    lastModified = lastModified,
    fingerprint = fingerprint,
    rtl = rtl
)

// === DTO -> Entity (from server to database) ===

@OptIn(ExperimentalTime::class)
fun NewsFolderDTO.toEntity(accountId: String): NewsFolderEntity = NewsFolderEntity(
    id = id,
    name = name,
    accountId = accountId,
    cachedAt = Clock.System.now().toEpochMilliseconds()
)

@OptIn(ExperimentalTime::class)
fun NewsFeedDTO.toEntity(accountId: String): NewsFeedEntity = NewsFeedEntity(
    id = id,
    url = url,
    title = title,
    faviconLink = faviconLink,
    added = added,
    folderId = folderId,
    unreadCount = unreadCount,
    ordering = ordering,
    link = link,
    pinned = pinned,
    updateErrorCount = updateErrorCount,
    lastUpdateError = lastUpdateError,
    accountId = accountId,
    cachedAt = Clock.System.now().toEpochMilliseconds()
)

@OptIn(ExperimentalTime::class)
fun NewsItemDTO.toEntity(accountId: String): NewsItemEntity = NewsItemEntity(
    id = id,
    guid = guid,
    guidHash = guidHash,
    url = url,
    title = title,
    author = author,
    pubDate = pubDate,
    body = body,
    enclosureMime = enclosureMime,
    enclosureLink = enclosureLink,
    mediaThumbnail = mediaThumbnail,
    mediaDescription = mediaDescription,
    feedId = feedId,
    unread = unread,
    starred = starred,
    lastModified = lastModified,
    fingerprint = fingerprint,
    rtl = rtl,
    accountId = accountId,
    cachedAt = Clock.System.now().toEpochMilliseconds(),
    readSyncStatus = NewsReadSyncStatus.SYNCED,
    starSyncStatus = NewsStarSyncStatus.SYNCED
)

// === Domain -> Entity (for local operations) ===

@OptIn(ExperimentalTime::class)
fun NewsFolder.toEntity(accountId: String): NewsFolderEntity = NewsFolderEntity(
    id = id,
    name = name,
    accountId = accountId,
    cachedAt = Clock.System.now().toEpochMilliseconds()
)

@OptIn(ExperimentalTime::class)
fun NewsFeed.toEntity(accountId: String): NewsFeedEntity = NewsFeedEntity(
    id = id,
    url = url,
    title = title,
    faviconLink = faviconLink,
    added = added,
    folderId = folderId,
    unreadCount = unreadCount,
    ordering = ordering,
    link = link,
    pinned = pinned,
    updateErrorCount = updateErrorCount,
    lastUpdateError = lastUpdateError,
    accountId = accountId,
    cachedAt = Clock.System.now().toEpochMilliseconds()
)

@OptIn(ExperimentalTime::class)
fun NewsItem.toEntity(accountId: String): NewsItemEntity = NewsItemEntity(
    id = id,
    guid = guid,
    guidHash = guidHash,
    url = url,
    title = title,
    author = author,
    pubDate = pubDate,
    body = body,
    enclosureMime = enclosureMime,
    enclosureLink = enclosureLink,
    mediaThumbnail = mediaThumbnail,
    mediaDescription = mediaDescription,
    feedId = feedId,
    unread = unread,
    starred = starred,
    lastModified = lastModified,
    fingerprint = fingerprint,
    rtl = rtl,
    accountId = accountId,
    cachedAt = Clock.System.now().toEpochMilliseconds(),
    readSyncStatus = NewsReadSyncStatus.SYNCED,
    starSyncStatus = NewsStarSyncStatus.SYNCED
)
