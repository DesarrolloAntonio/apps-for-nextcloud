package com.desarrollodroide.nextcloudapps.data.security

/**
 * Decides whether the iOS keychain has to be cleared at startup.
 *
 * It lives here, standalone and with no dependencies, so it can be tested from `commonTest`: the
 * real implementation ([createSecureSettings]) is in `iosMain`, which **has no test source set in
 * this repo**, and this was the easy part to break without noticing.
 *
 * The problem it solves: on iOS deleting the app removes the data container —Room databases
 * included— but **not the keychain**, so a reinstalled app started already logged in and with
 * empty databases. On Android this does not happen, because `EncryptedSharedPreferences` lives
 * inside the app data.
 *
 * Why **two** signals are needed and not one:
 *
 * | mark | databases | what it is                          | clear? |
 * |------|-----------|-------------------------------------|--------|
 * | no   | no        | clean install                       | **yes** |
 * | no   | yes       | update from a version without the mark | no  |
 * | yes  | yes       | normal launch                       | no     |
 * | yes  | no        | already cleared, no module opened yet | no   |
 *
 * The row that forces looking at the databases is the second: with the mark alone, the first
 * update would log out **everyone** who already has the app installed.
 */
internal object KeychainResetPolicy {

    /**
     * @param hasInstallMark whether `NSUserDefaults` already holds the mark for "this
     *   installation has started at least once". `NSUserDefaults` is deleted with the app, so its
     *   absence is a candidate for a new install.
     * @param databasesRemain whether any `*_database.db` is still in `Documents`. If so, the app
     *   was already installed even if the mark is missing.
     */
    fun shouldClear(hasInstallMark: Boolean, databasesRemain: Boolean): Boolean =
        !hasInstallMark && !databasesRemain
}
