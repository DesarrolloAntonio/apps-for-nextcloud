package com.desarrollodroide.nextcloudapps.data.tripbook

import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * A lowercase UUID v7: 48 bits of Unix time in milliseconds and the rest random. The server refuses any other kind,
 * and Kotlin only makes v4 ones.
 */
internal fun uuidV7(millis: Long = nowMillis(), random: Random = Random.Default): String {
    val bytes = random.nextBytes(16)
    for (i in 0 until 6) bytes[i] = (millis shr (8 * (5 - i))).toByte()
    bytes[6] = (0x70 or (bytes[6].toInt() and 0x0f)).toByte()
    bytes[8] = (0x80 or (bytes[8].toInt() and 0x3f)).toByte()
    val hex = bytes.joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
    return listOf(0..7, 8..11, 12..15, 16..19, 20..31).joinToString("-") { hex.substring(it) }
}

@OptIn(ExperimentalTime::class)
internal fun nowMillis(): Long = Clock.System.now().toEpochMilliseconds()
