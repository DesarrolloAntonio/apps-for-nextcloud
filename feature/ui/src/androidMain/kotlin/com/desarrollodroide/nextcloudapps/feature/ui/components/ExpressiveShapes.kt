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
 * Material 3 Expressive shapes, generated point by point.
 *
 * **`MaterialShapes` DOES exist** in the material3 version we use (`MaterialShapes.Clover4Leaf`,
 * `Cookie9Sided`, `Sunny`, `Burst`, `Pentagon`, `Flower`, `Square`…, with `@OptIn`
 * `ExperimentalMaterial3ExpressiveApi`). Note that the `material3-android` AAR is a 273-byte
 * stub — the real classes live in the KMP artifacts — so unpacking the AAR proves nothing; check
 * by compiling.
 *
 * They are still generated here, for fidelity: the design defines each shape with specific
 * parameters (a 9-lobe cookie at 0.07 amplitude, a 12-lobe sun at 0.055…) that the library's
 * shapes do not reproduce. Since every shape emits the same number of vertices, morphing is a
 * `lerp` between two lists of points — the same trick M3 uses.
 *
 * If being on the official API ever matters more than nailing the design, the change is
 * `MaterialShapes` + `Morph` from `androidx.graphics.shapes`.
 *
 * The [STEPS] straight edges would be noticeable on a full-screen shape; at the 80dp of the Home
 * tiles they cannot be told from a curve.
 */
private const val STEPS = 72

/**
 * Lobed profile: a base radius that oscillates with a cosine. [lobes] is how many lobes, [amp]
 * how far they stick out (a fraction of the radius) and [rot] rotates the shape so a lobe lands
 * where it should (e.g. the pentagon with its tip up).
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
 * Superellipse |x|^n + |y|^n = 1. With [n] = 4 it gives the squircle; lowering it to ~1.35 turns
 * it into a diamond with bulging sides, and raising it to 6 into an almost straight rectangle.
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

/** The shapes of the design, with their exact parameters. */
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

/** The still shape, with no morphing — sugar over [MorphingShape] to avoid repeating `(x, x, 0f)`. */
fun ExpressiveShape.asShape(): Shape = MorphingShape(this, this, 0f)

/**
 * A [Shape] halfway between [from] and [to]. With [progress] at 0 it draws the first, at 1 the
 * second, and animating that float gives the M3 Expressive morph.
 *
 * The shape is always inscribed in a centered square (the shorter side), because a stretched
 * lobed shape stops reading as the shape it is.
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
