package com.desarrollodroide.nextcloudapps.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BackgroundUploadRetryTest {

    @Test
    fun given_nothingLeft_noOtherUploadIsAskedFor() {
        for (attempt in 1..MAX_BACKGROUND_UPLOADS) {
            assertFalse(needsAnotherBackgroundUpload(stillWaiting = 0, attemptsMade = attempt))
        }
    }

    @Test
    fun given_changesLeft_anotherUploadIsAskedFor() {
        assertTrue(needsAnotherBackgroundUpload(stillWaiting = 3, attemptsMade = 1))
    }

    @Test
    fun given_changesThatCouldNotBeCounted_anotherUploadIsAskedFor() {
        assertTrue(needsAnotherBackgroundUpload(stillWaiting = -1, attemptsMade = 1))
    }

    @Test
    fun given_aChangeTheServerNeverAccepts_itStopsAsking() {
        var uploads = 1
        while (needsAnotherBackgroundUpload(stillWaiting = 1, attemptsMade = uploads)) uploads++

        assertEquals(MAX_BACKGROUND_UPLOADS, uploads)
    }
}
