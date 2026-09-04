package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.util.lerp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Formas de Material 3 Expressive, generadas punto a punto.
 *
 * **`MaterialShapes` SÍ existe** en el material3 que usamos (`MaterialShapes.Clover4Leaf`,
 * `Cookie9Sided`, `Sunny`, `Burst`, `Pentagon`, `Flower`, `Square`…, con `@OptIn`
 * `ExperimentalMaterial3ExpressiveApi`). Una versión anterior de este comentario decía lo
 * contrario «comprobado desempaquetando el AAR»: el AAR de `material3-android` es un stub de
 * 273 bytes —las clases reales viven en los artefactos KMP— así que aquella comprobación no
 * probaba nada. Se verificó de verdad compilando.
 *
 * Aun así se generan aquí, y el motivo es la fidelidad: el lienzo define cada forma con unos
 * parámetros concretos (galleta de 9 lóbulos a 0.07 de amplitud, sol de 12 a 0.055…) que las
 * de la librería no reproducen. Emitiendo el mismo número de vértices en todas, morfear es un
 * `lerp` entre dos listas de puntos — que es el mismo truco que usa M3.
 *
 * Si algún día pesa más estar en la API oficial que clavar el diseño, el cambio es
 * `MaterialShapes` + `Morph` de `androidx.graphics.shapes`.
 *
 * Las [STEPS] aristas rectas se notarían en una forma a pantalla completa; a los 80dp de
 * las baldosas de Home no se distinguen de una curva.
 */
private const val STEPS = 72

/**
 * Perfil lobulado: un radio base que oscila con un coseno. [lobes] es cuántos lóbulos,
 * [amp] cuánto sobresalen (fracción del radio) y [rot] gira la forma para que un lóbulo
 * caiga donde toca (p. ej. el pentágono con la punta arriba).
 */
private fun lobed(size: Float, lobes: Int, amp: Float, rot: Float = 0f): FloatArray {
    val c = size / 2f
    val a = c * amp
    val baseR = c - a
    val out = FloatArray(STEPS * 2)
    for (i in 0 until STEPS) {
        val th = i.toFloat() / STEPS * 2f * PI.toFloat() + rot
        val r = baseR + a * cos(lobes.toFloat() * th)
        out[i * 2] = c + r * cos(th)
        out[i * 2 + 1] = c + r * sin(th)
    }
    return out
}

/**
 * Superelipse |x|^n + |y|^n = 1. Con [n] = 4 sale el squircle; bajándolo a ~1.35 se
 * convierte en un rombo de lados abombados, y subiéndolo a 6 en un rectángulo casi recto.
 */
private fun superellipse(size: Float, n: Float, rot: Float = 0f): FloatArray {
    val c = size / 2f
    val out = FloatArray(STEPS * 2)
    for (i in 0 until STEPS) {
        val th = i.toFloat() / STEPS * 2f * PI.toFloat() + rot
        val ct = cos(th)
        val st = sin(th)
        val r = 1f / (abs(ct).pow(n) + abs(st).pow(n)).pow(1f / n)
        out[i * 2] = c + c * r * ct
        out[i * 2 + 1] = c + c * r * st
    }
    return out
}

/** Las formas del lienzo, con sus parámetros exactos. */
enum class ExpressiveShape {
    Circle,
    Clover,
    Cookie,
    Flower,
    Sunny,
    Burst,
    Pentagon,
    Squircle,
    Diamond,
    Slate;

    internal fun points(size: Float): FloatArray = when (this) {
        Circle -> lobed(size, lobes = 0, amp = 0.0005f)
        Clover -> lobed(size, lobes = 4, amp = 0.16f, rot = -PI.toFloat() / 4f)
        Cookie -> lobed(size, lobes = 9, amp = 0.07f)
        Flower -> lobed(size, lobes = 7, amp = 0.115f)
        Sunny -> lobed(size, lobes = 12, amp = 0.055f)
        Burst -> lobed(size, lobes = 6, amp = 0.13f)
        Pentagon -> lobed(size, lobes = 5, amp = 0.14f, rot = -PI.toFloat() / 2f)
        Squircle -> superellipse(size, n = 4f)
        Diamond -> superellipse(size, n = 1.35f, rot = PI.toFloat() / 4f)
        Slate -> superellipse(size, n = 6f)
    }
}

/** La forma quieta, sin morfeo — azúcar sobre [MorphingShape] para no repetir `(x, x, 0f)`. */
fun ExpressiveShape.asShape(): Shape = MorphingShape(this, this, 0f)

/**
 * [Shape] a medio camino entre [from] y [to]. Con [progress] a 0 dibuja la primera, a 1 la
 * segunda, y animando ese float se obtiene el morfeo de M3 Expressive.
 *
 * La forma se inscribe siempre en un cuadrado centrado (el lado menor), porque un lobulado
 * estirado deja de leerse como la forma que es.
 */
@Immutable
class MorphingShape(
    private val from: ExpressiveShape,
    private val to: ExpressiveShape,
    private val progress: Float,
) : Shape {

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val side = min(size.width, size.height)
        val dx = (size.width - side) / 2f
        val dy = (size.height - side) / 2f
        val a = from.points(side)
        val b = if (from == to) a else to.points(side)

        val path = Path()
        for (i in 0 until STEPS) {
            val x = dx + lerp(a[i * 2], b[i * 2], progress)
            val y = dy + lerp(a[i * 2 + 1], b[i * 2 + 1], progress)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }

    override fun equals(other: Any?): Boolean =
        other is MorphingShape && other.from == from && other.to == to && other.progress == progress

    override fun hashCode(): Int = (from.hashCode() * 31 + to.hashCode()) * 31 + progress.hashCode()

    override fun toString(): String = "MorphingShape($from -> $to, $progress)"
}
