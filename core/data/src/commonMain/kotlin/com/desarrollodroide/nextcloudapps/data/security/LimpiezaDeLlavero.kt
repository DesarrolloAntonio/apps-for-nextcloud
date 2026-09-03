package com.desarrollodroide.nextcloudapps.data.security

/**
 * Decide si hay que vaciar el llavero de iOS al arrancar.
 *
 * Vive aquí, suelta y sin dependencias, para que se pueda probar desde `commonTest`: la
 * implementación de verdad ([createSecureSettings]) está en `iosMain`, que **no tiene ningún source
 * set de test en este repo**, y era la parte fácil de romper sin enterarse.
 *
 * El problema que resuelve: en iOS borrar la app se lleva el contenedor de datos —las bases de Room
 * incluidas— pero **no el llavero**, así que la app reinstalada arrancaba ya logueada y con las
 * bases vacías. En Android no pasa, porque `EncryptedSharedPreferences` vive dentro de los datos de
 * la app.
 *
 * Por qué hacen falta **dos** señales y no una:
 *
 * | marca | bases | qué es                        | ¿vaciar? |
 * |-------|-------|-------------------------------|----------|
 * | no    | no    | instalación de cero           | **sí**   |
 * | no    | sí    | actualización de una versión sin la marca | no |
 * | sí    | sí    | arranque normal               | no       |
 * | sí    | no    | ya se limpió y aún no se abrió ningún módulo | no |
 *
 * La fila que obliga a mirar las bases es la segunda: con la marca sola, la primera actualización
 * desconectaría a **todos** los que ya tienen la app instalada.
 */
internal object LimpiezaDeLlavero {

    /**
     * @param hayMarcaDeInstalacion si `NSUserDefaults` guarda ya la marca de «esta instalación
     *   arrancó al menos una vez». `NSUserDefaults` se borra con la app, así que su ausencia es
     *   candidata a instalación nueva.
     * @param quedanBasesDeDatos si sigue habiendo alguna `*_database.db` en `Documents`. Si la hay,
     *   la app ya estaba instalada por mucho que falte la marca.
     */
    fun hayQueVaciar(hayMarcaDeInstalacion: Boolean, quedanBasesDeDatos: Boolean): Boolean =
        !hayMarcaDeInstalacion && !quedanBasesDeDatos
}
