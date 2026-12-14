package com.desarrollodroide.nextcloudapps.e2e.deck

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * It tests nothing: it **leaves the device logged in** with account A from `e2e.properties`.
 *
 * It exists because a manual test pass needs the app already signed in, and the only way into the
 * secure store (`EncryptedSharedPreferences`) is from inside the app's process. `SmokeE2ETest`
 * injects a session but **cleans up at the end**, so it is no use for this.
 *
 * ```
 * ANDROID_SERIAL=<device> ./gradlew :composeApp:connectedPlayDebugAndroidTest \
 *   -Pandroid.testInstrumentationRunnerArguments.class=…QaLoginE2ETest
 * ```
 *
 * With `#leaveSessionOfB` / `#leaveSessionOfC` at the end of `class=` the device is left with
 * account **B** or **C** instead of A, which is what is needed to test the RECIPIENT side of the
 * shares.
 */
@RunWith(AndroidJUnit4::class)
@SmallTest
class QaLoginE2ETest {

    @Test
    fun leaveSessionInPlace() {
        AuthHelper.injectAuthenticatedSession()
        assertTrue("The session should be injected", AuthHelper.hasActiveSession())
    }

    /**
     * Account **B**, the recipient of the shares. The app stores ONE session, so this
     * **replaces** A on this device: use it on the second device.
     */
    @Test
    fun leaveSessionOfB() {
        AuthHelper.injectAuthenticatedSession(E2ETestConfig.accountB)
        assertTrue("B's session should be injected", AuthHelper.hasActiveSession())
    }

    /**
     * Account **A** with an app password the server does not know: a **revoked** session without
     * touching the real one, which every suite uses. Whatever the app has in Room stays; when a
     * module is opened the server answers 401.
     */
    @Test
    fun leaveRevokedSessionOfA() {
        AuthHelper.injectAuthenticatedSession(E2ETestConfig.accountA.copy(appPassword = "QA_revoked_made_up"))
        assertTrue("The revoked session should be injected", AuthHelper.hasActiveSession())
    }

    /**
     * A **made-up** account against a fake server (`fake_server.py` on port 18099, reached with
     * `adb reverse`). It is for error paths that must not be provoked on the real server, e.g. a
     * session that expires with things in the queue: neither the user nor the password exists
     * anywhere.
     */
    @Test
    fun leaveFakeSession() {
        AuthHelper.injectAuthenticatedSession(
            E2ETestConfig.Account(username = "qa-fake", appPassword = "QA_fake_made_up"),
            serverUrl = "http://127.0.0.1:18099"
        )
        assertTrue("The fake session should be injected", AuthHelper.hasActiveSession())
    }

    /** Account **C**, the negative control: nothing is shared with it. */
    @Test
    fun leaveSessionOfC() {
        AuthHelper.injectAuthenticatedSession(E2ETestConfig.accountC)
        assertTrue("C's session should be injected", AuthHelper.hasActiveSession())
    }
}
