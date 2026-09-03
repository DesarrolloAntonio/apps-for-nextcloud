package com.desarrollodroide.nextcloudapps.data.security

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * En iOS el llavero **sobrevive a borrar la app**: el contenedor de datos se va —las bases de Room
 * incluidas— pero las credenciales no, así que la app reinstalada arrancaba en «Welcome back!» con
 * las 4 bases vacías, y con la sesión de quien la tuviera antes. En Android no pasa, porque
 * `EncryptedSharedPreferences` vive dentro de los datos de la app.
 *
 * La corrección se apoya en **dos** señales. Estos cuatro tests son las cuatro combinaciones: el
 * primero es el fallo que se arregla, y el segundo es el que impide que el arreglo se pase de
 * frenada y desconecte a quien sólo estaba actualizando.
 */
class LimpiezaDeLlaveroTest {

    @Test
    fun `instalacion de cero - sin marca y sin bases - se vacia`() {
        assertTrue(
            LimpiezaDeLlavero.hayQueVaciar(hayMarcaDeInstalacion = false, quedanBasesDeDatos = false),
            "borrar la app e instalarla otra vez tiene que dejar la sesión fuera"
        )
    }

    @Test
    fun `actualizacion sobre una instalacion con datos - NO se vacia`() {
        // El mutante que mata: si se decidiera sólo con la marca, esta fila daría `true` y la
        // primera actualización desconectaría a TODOS los que ya tienen la app instalada.
        assertFalse(
            LimpiezaDeLlavero.hayQueVaciar(hayMarcaDeInstalacion = false, quedanBasesDeDatos = true),
            "actualizar no puede desloguear a nadie"
        )
    }

    @Test
    fun `arranque normal - con marca y con bases - NO se vacia`() {
        assertFalse(
            LimpiezaDeLlavero.hayQueVaciar(hayMarcaDeInstalacion = true, quedanBasesDeDatos = true)
        )
    }

    @Test
    fun `ya se limpio y aun no se abrio ningun modulo - NO se vacia`() {
        // Tras la limpieza queda la marca, pero las bases no existen hasta que se abre un módulo:
        // sin esta fila, el segundo arranque volvería a vaciar el llavero y el login recién hecho
        // se perdería.
        assertFalse(
            LimpiezaDeLlavero.hayQueVaciar(hayMarcaDeInstalacion = true, quedanBasesDeDatos = false),
            "la marca manda: no se vacía dos veces"
        )
    }
}
