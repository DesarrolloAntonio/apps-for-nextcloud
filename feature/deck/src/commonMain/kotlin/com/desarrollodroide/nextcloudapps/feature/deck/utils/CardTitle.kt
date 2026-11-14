package com.desarrollodroide.nextcloudapps.feature.deck.utils

/**
 * Un título de tarjeta es una línea (F5, QA 2026-11-13): un Intro en el campo lo guardaba con salto
 * de línea («SYNC_A1ios_and\n» en el servidor). Los saltos —también los de un texto pegado— se
 * vuelven espacios y se recortan los bordes antes de mandarlo.
 */
internal fun cardTitleLimpio(raw: String): String = raw.replace(Regex("[\\r\\n]+"), " ").trim()
