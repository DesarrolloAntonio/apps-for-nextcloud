package com.desarrollodroide.nextcloudapps.data.database.dao

// Los tests de Room en KMP no pueden ejecutarse como unit tests con Robolectric
// porque BundledSQLiteDriver requiere bibliotecas nativas JNI que no están disponibles en el JVM.
//
// Para testear Room en KMP debes:
// 1. Mover estos tests a androidInstrumentedTest (requiere dispositivo/emulador real)
// 2. O crear los tests directamente en androidTest del módulo Android
//
// Referencias:
// - https://developer.android.com/kotlin/multiplatform/room
// - https://github.com/android/kotlin-multiplatform-samples
