package app.fogwalk.ui.map

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * The looks bought in the merchant's finery room (#109), drawn on a plain canvas so the map and the shop's
 * previews draw them alike: the trail a walk leaves.
 * Drawn on the main thread only; the paints are shared.
 */
object LookArt {
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shape = Path()
    private val measure = PathMeasure()
    private val pos = FloatArray(2)
    private val tan = FloatArray(2)

    /** The walk's [path] on screen in the trail [style]; [t] runs in milliseconds, [d] is the screen density. */
    fun trail(c: Canvas, path: Path, style: String, t: Long, d: Float, accent: Int) {
        line.pathEffect = null
        line.maskFilter = null
        line.shader = null
        when (style) {
            "gold" -> {
                stroke(c, path, 0x55F0C04A, 10 * d)
                stroke(c, path, 0xFFE2B040.toInt(), 3.6f * d)
                stroke(c, path, 0xCCFFF2B8.toInt(), 1.2f * d)
            }
            "ember" -> {
                stroke(c, path, 0x40FF6A1F, 11 * d)
                line.pathEffect = DashPathEffect(floatArrayOf(9 * d, 6 * d), -(t % 1500) / 1500f * 15 * d)
                stroke(c, path, 0xFFFF7F32.toInt(), 4 * d)
                line.pathEffect = DashPathEffect(floatArrayOf(9 * d, 6 * d), -(t % 1500) / 1500f * 15 * d)
                stroke(c, path, 0xFFFFD27A.toInt(), 1.4f * d)
                line.pathEffect = null
            }
            "frost" -> {
                stroke(c, path, 0x50B8E2FF, 9 * d)
                stroke(c, path, 0xFF8CC8F2.toInt(), 4 * d)
                stroke(c, path, 0xE6FFFFFF.toInt(), 1.4f * d)
                along(path, 26 * d) { x, y, _, i ->
                    val a = (0.5 + 0.5 * sin(t / 380.0 + i * 1.7)).toFloat()
                    sparkle(c, x, y, (2.2f + 1.6f * a) * d, (110 + 145 * a).toInt())
                }
            }
            "fireflies" -> {
                stroke(c, path, withAlpha(accent, 70), 2 * d)
                along(path, 18 * d) { x, y, _, i ->
                    val a = (0.5 + 0.5 * sin(t / 450.0 + i * 2.3)).toFloat()
                    val r = (5 + 3 * a) * d
                    dot.shader = RadialGradient(x, y, r, intArrayOf(withAlpha(0xFFE8FF7A.toInt(), (90 + 150 * a).toInt()), 0x00E8FF7A), null, Shader.TileMode.CLAMP)
                    c.drawCircle(x, y, r, dot)
                    dot.shader = null
                    dot.color = withAlpha(0xFFFFFFD8.toInt(), (140 + 115 * a).toInt())
                    c.drawCircle(x, y, 1.3f * d, dot)
                }
            }
            "paws" -> {
                stroke(c, path, withAlpha(accent, 45), 6 * d)
                along(path, 15 * d) { x, y, angle, i ->
                    val side = if (i % 2 == 0) 1 else -1
                    val nx = -sin(angle) * 3.6f * d * side
                    val ny = cos(angle) * 3.6f * d * side
                    paw(c, x + nx, y + ny, angle, d, 0xC85A3B22.toInt())
                }
            }
            // The New Year's Eve gift: a dark wire hung with bulbs of four colours, each twinkling in its turn.
            "garland" -> {
                stroke(c, path, 0xFF2E3B2A.toInt(), 1.8f * d)
                along(path, 16 * d) { x, y, angle, i ->
                    val color = GARLAND[i % GARLAND.size]
                    val a = (0.5 + 0.5 * sin(t / 300.0 + i * 1.9)).toFloat()
                    val r = (6 + 3 * a) * d
                    dot.shader = RadialGradient(x, y, r, intArrayOf(withAlpha(color, (70 + 140 * a).toInt()), withAlpha(color, 0)), null, Shader.TileMode.CLAMP)
                    c.drawCircle(x, y, r, dot)
                    dot.shader = null
                    // The bulb hangs off the wire, its cap toward it.
                    val nx = -sin(angle) * 2.2f * d
                    val ny = cos(angle) * 2.2f * d
                    dot.color = color
                    c.drawCircle(x + nx, y + ny, 2.6f * d, dot)
                    dot.color = withAlpha(0xFFFFFFFF.toInt(), (120 + 135 * a).toInt())
                    c.drawCircle(x + nx - 0.7f * d, y + ny - 0.7f * d, 0.9f * d, dot)
                }
            }
            else -> stroke(c, path, withAlpha(accent, 170), 4 * d)
        }
    }

    private val GARLAND = intArrayOf(0xFFE8453C.toInt(), 0xFFF2C14E.toInt(), 0xFF3FA6E8.toInt(), 0xFF4CC26A.toInt())

    private fun stroke(c: Canvas, path: Path, color: Int, width: Float) {
        line.color = color
        line.strokeWidth = width
        c.drawPath(path, line)
    }

    /** Calls [f] every [step] px along [path] with the point, the heading in radians and the count; a long walk is thinned. */
    private inline fun along(path: Path, step: Float, f: (Float, Float, Float, Int) -> Unit) {
        measure.setPath(path, false)
        var i = 0
        do {
            val length = measure.length
            val gap = maxOf(step, length / 400f)
            var at = gap / 2
            while (at < length) {
                measure.getPosTan(at, pos, tan)
                f(pos[0], pos[1], atan2(tan[1], tan[0]), i++)
                at += gap
            }
        } while (measure.nextContour())
    }

    private fun sparkle(c: Canvas, x: Float, y: Float, r: Float, alpha: Int) {
        dot.shader = null
        dot.color = withAlpha(0xFFFFFFFF.toInt(), alpha)
        shape.reset()
        shape.moveTo(x, y - r)
        shape.quadTo(x, y, x + r, y)
        shape.quadTo(x, y, x, y + r)
        shape.quadTo(x, y, x - r, y)
        shape.quadTo(x, y, x, y - r)
        shape.close()
        c.drawPath(shape, dot)
    }

    /** A paw print heading [angle]: a pad and three toes ahead of it. */
    private fun paw(c: Canvas, x: Float, y: Float, angle: Float, d: Float, color: Int) {
        c.save()
        c.rotate((angle * 180 / PI).toFloat() + 90f, x, y)
        dot.shader = null
        dot.color = color
        c.drawOval(x - 2.6f * d, y - 1.6f * d, x + 2.6f * d, y + 2.6f * d, dot)
        c.drawCircle(x - 2.6f * d, y - 3.2f * d, 1.1f * d, dot)
        c.drawCircle(x, y - 4.2f * d, 1.15f * d, dot)
        c.drawCircle(x + 2.6f * d, y - 3.2f * d, 1.1f * d, dot)
        c.restore()
    }

    private fun withAlpha(color: Int, a: Int) = (color and 0x00FFFFFF) or (a.coerceIn(0, 255) shl 24)
}
