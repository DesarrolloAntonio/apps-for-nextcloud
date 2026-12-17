package com.desarrollodroide.nextcloudapps.data.database.mappers

import com.desarrollodroide.nextcloudapps.data.database.entities.NewsItemEntity
import kotlin.test.Test
import kotlin.test.assertEquals

class NewsMappersTest {

    @Test
    fun `an author that comes between line breaks is readable`() {
        val item = NewsItemEntity(
            id = 1, guid = "g", guidHash = "h", url = null, title = "Title", author = "\n          Nick Indge\n      ",
            pubDate = 1L, body = null, enclosureMime = null, enclosureLink = null, mediaThumbnail = null,
            mediaDescription = null, feedId = 1, unread = true, starred = false, lastModified = 1L, fingerprint = null,
            rtl = false, accountId = "a"
        )

        assertEquals("Nick Indge", item.toDomain().author)
    }
}
