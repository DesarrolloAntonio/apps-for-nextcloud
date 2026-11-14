package com.desarrollodroide.nextcloudapps.model.deck

/**
 * El orden de las tarjetas dentro de una lista: `order`, y a igualdad, por id, con las que aún no
 * tienen id del servidor (temporal, negativo) AL FINAL.
 *
 * F26 (QA 2026-11-13): una tarjeta creada sin red lleva el mismo `order` que la última de la lista.
 * Ordenando sólo por `order`, el empate lo decidía el id: el temporal (negativo) la ponía la PRIMERA,
 * y al sincronizar su id real la mandaba la última — la tarjeta saltaba de sitio delante del usuario.
 * El servidor desempata por id, así que una recién creada va al final: aquí también, desde el principio.
 */

val cardBoardOrder: Comparator<Card> = compareBy({ it.order }, { if (it.id < 0) 1 else 0 }, { if (it.id < 0) -it.id else it.id })
