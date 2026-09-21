package com.desarrollodroide.nextcloudapps.network.ktor

/**
 * Exception thrown when an HTTP request fails
 */
class HttpException(
    val statusCode: Int,
    override val message: String
) : Exception(message)

/**
 * Thrown when a write is rejected because the server's copy changed since the
 * client last synced (e.g. HTTP 412 Precondition Failed on a note update).
 * Carries a user-facing message; the caller decides how to resolve it.
 */
class ConflictException(
    override val message: String
) : Exception(message)

/**
 * El servidor ha contestado y ha dicho que **no**: 401 (no autenticado) o 403 (sin permiso).
 *
 * Existe para distinguirlo de «no se ha podido llegar al servidor», que es lo que dispara el modo
 * offline. Los dos llegan como excepción al mismo `catch`, pero **no se tratan igual**: si no hay
 * red, la escritura se guarda como pendiente y se reintenta; si el servidor la ha rechazado por
 * permisos, reintentarla no va a funcionar **nunca** y encolarla sólo deja basura en la cola.
 *
 * QA 2026-08-13: pasó de verdad. Con una cuenta que en un tablero compartido tiene `edit` pero no
 * `manage`, crear una columna daba 403 → `createStack` lo tomaba por «estamos sin red» → columna en
 * `PENDING_CREATE` para siempre, reintentando contra un servidor que siempre iba a decir que no, y
 * sin un solo aviso al usuario.
 */
//
// QA17-07b-10: SÓLO el 403. Un 401 no dice nada de esta escritura: dice que la sesión ya no vale
// (app-password revocada o caducada), y eso lo cuenta el diálogo global de QA17-01-11, que promete
// «Nothing on this device is deleted». Tomarlo por un rechazo hacía justo lo contrario: Notes marcaba
// la nota de SÓLO LECTURA —para siempre: el listado no puede desmarcarla— y tiraba lo escrito, y el
// drenaje de Deck tiraba las etiquetas puestas sin red (medido contra el servidor falso). Con un 401
// la escritura espera en la cola, como sin red, y sube en cuanto se vuelve a entrar.
fun Throwable.isAuthorizationFailure(): Boolean =
    this is HttpException && statusCode == 403