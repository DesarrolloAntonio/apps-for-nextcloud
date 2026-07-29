package com.desarrollodroide.nextcloudapps.data.sync

import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.fetchAndIncrement
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * DATA-13: ids temporales para las entidades creadas sin conexión.
 *
 * Antes cada repositorio hacía `id = -Clock.System.now().epochSeconds.toInt()`. Resolución: **un
 * segundo**. Crear dos tarjetas seguidas —o dos notas, o una carpeta y un marcador— dentro del
 * mismo segundo daba el MISMO id, y como los DAO insertan con `onConflict = REPLACE`, la segunda
 * **sobrescribía a la primera**: el usuario veía desaparecer lo que acababa de escribir. Y no es un
 * caso raro: pegar varias tarjetas seguidas o teclear rápido basta.
 *
 * Aquí el reloj solo da la **semilla** (en milisegundos, para que dos arranques en el mismo segundo
 * no coincidan) y a partir de ahí manda un contador que siempre avanza. Dentro de una ejecución no
 * puede haber dos iguales, se creen a la velocidad que se creen.
 *
 * Los ids van en **negativo** para distinguirlos de los del servidor, y nunca valen `-1`, que en
 * Bookmarks significa «carpeta raíz».
 */
object TempIds {

    @OptIn(ExperimentalAtomicApi::class, ExperimentalTime::class)
    private val counter = AtomicInt(
        // Módulo para no desbordar Int al negarlo, y un mínimo de 2 para dejar libre el -1.
        ((Clock.System.now().toEpochMilliseconds() % 2_000_000_000L).toInt()).coerceAtLeast(2)
    )

    /** Un id temporal negativo, único dentro de esta ejecución. */
    @OptIn(ExperimentalAtomicApi::class)
    fun next(): Int {
        val value = counter.fetchAndIncrement()
        // Si el contador llegara al techo de Int, se vuelve a un valor bajo en vez de desbordar.
        if (value >= Int.MAX_VALUE - 1) counter.store(2)
        return -value.coerceAtLeast(2)
    }

    /** ¿Este id es de una entidad que todavía no existe en el servidor? */
    fun isTemp(id: Int): Boolean = id < 0 && id != -1
}
