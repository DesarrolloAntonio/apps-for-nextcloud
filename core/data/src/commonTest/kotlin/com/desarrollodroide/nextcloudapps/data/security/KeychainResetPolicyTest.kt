package com.desarrollodroide.nextcloudapps.data.security

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * On iOS the keychain **survives deleting the app**: the data container goes —Room databases
 * included— but the credentials do not, so the reinstalled app started on "Welcome back!" with
 * the 4 databases empty, and with the session of whoever had it before. On Android this does not
 * happen, because `EncryptedSharedPreferences` lives inside the app data.
 *
 * The fix relies on **two** signals. These four tests are the four combinations: the first is the
 * failure being fixed, and the second is the one that stops the fix from overshooting and logging
 * out someone who was only updating.
 */
class KeychainResetPolicyTest {

    @Test
    fun `clean install - no mark and no databases - is cleared`() {
        assertTrue(
            KeychainResetPolicy.shouldClear(hasInstallMark = false, databasesRemain = false),
            "deleting the app and installing it again has to leave the session out"
        )
    }

    @Test
    fun `update over an installation with data - is NOT cleared`() {
        // The mutant it kills: if it were decided by the mark alone, this row would give `true` and
        // the first update would log out EVERYONE who already has the app installed.
        assertFalse(
            KeychainResetPolicy.shouldClear(hasInstallMark = false, databasesRemain = true),
            "updating cannot log anyone out"
        )
    }

    @Test
    fun `normal launch - with mark and with databases - is NOT cleared`() {
        assertFalse(
            KeychainResetPolicy.shouldClear(hasInstallMark = true, databasesRemain = true)
        )
    }

    @Test
    fun `already cleared and no module opened yet - is NOT cleared`() {
        // After clearing, the mark stays but the databases do not exist until a module is opened:
        // without this row, the second launch would clear the keychain again and the login just
        // made would be lost.
        assertFalse(
            KeychainResetPolicy.shouldClear(hasInstallMark = true, databasesRemain = false),
            "the mark rules: it is not cleared twice"
        )
    }
}
