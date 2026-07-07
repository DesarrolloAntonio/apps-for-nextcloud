package com.desarrollodroide.nextcloudapps.data.database.dao

// Room tests in KMP cannot run as unit tests with Robolectric
// because BundledSQLiteDriver requires native JNI libraries that are not available on the JVM.
//
// To test Room in KMP you must:
// 1. Move these tests to androidInstrumentedTest (requires a real device/emulator)
// 2. Or create the tests directly in the Android module's androidTest
//
// References:
// - https://developer.android.com/kotlin/multiplatform/room
// - https://github.com/android/kotlin-multiplatform-samples
