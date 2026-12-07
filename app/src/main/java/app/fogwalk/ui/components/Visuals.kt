package app.fogwalk.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.fogwalk.ui.theme.U
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * A burst for a reached goal or an opened chest, plays once for [key]: confetti, or the burst [style] bought in the
 * finery room (#109) — gold coins, petals, snow, stars or embers. [loop] keeps it going, for the shop's preview.
 */
@Composable
fun Confetti(key: Any, modifier: Modifier = Modifier, style: String = "confetti", loop: Boolean = false) {
    val colors = when (style) {
        "coins" -> listOf(Color(0xFFF2C14E), Color(0xFFE0A93A), Color(0xFFFFDE85))
        "petals" -> listOf(Color(0xFFF6A8C0), Color(0xFFFFD0DC), Color(0xFFF08AAE))
        "snow" -> listOf(Color(0xFFFFFFFF), Color(0xFFE3F1FF), Color(0xFFC9E2FA))
        "stars" -> listOf(Color(0xFFFFE07A), Color(0xFFFFF6D0), Color(0xFFF2C14E))
        "embers" -> listOf(Color(0xFFFF8A3D), Color(0xFFFFC44D), Color(0xFFFF5A1F))
        "fireworks" -> listOf(Color(0xFFFF5A5A), Color(0xFFFFD45A), Color(0xFF6AD1FF), Color(0xFF9DFF7A), Color(0xFFE48BFF))
        else -> listOf(U.c.accent, U.c.gold, U.c.sage, U.c.sky, U.c.rose, U.c.violet)
    }
    val count = when (style) {
        "coins", "stars" -> 46
        "snow" -> 70
        "fireworks" -> 120
        else -> 90
    }
    val pieces = remember(key, style) {
        val rnd = Random(key.hashCode())
        List(count) { Piece(rnd.nextFloat(), -rnd.nextFloat() * 0.4f, 0.25f + rnd.nextFloat() * 0.5f, rnd.nextFloat() * 360f, (rnd.nextFloat() - 0.5f) * 0.3f, colors[it % colors.size]) }
    }
    val span = 3200L
    var elapsed by remember(key, style) { mutableLongStateOf(0L) }
    LaunchedEffect(key, style, loop) {
        val start = withFrameMillis { it }
        while (loop || elapsed < span) {
            elapsed = withFrameMillis { it } - start
        }
    }
    if (!loop && elapsed >= span) return
    Canvas(modifier) {
        // Sizes were set for a phone of about 2.75 px a dp; others scale.
        val k = density / 2.75f
        pieces.forEachIndexed { i, p ->
            // Played once, all pieces go together; looped, each runs on its own phase so the burst never empties.
            val t = (if (loop) (elapsed + (p.rot / 360f * span).toLong()) % span else elapsed) / 1000f
            val fade = if (loop) (1f - abs(t / 3.2f - 0.5f) * 2f).coerceIn(0f, 1f).let { kotlin.math.sqrt(it) }
                else (1f - (t - 2.2f).coerceAtLeast(0f)).coerceIn(0f, 1f)
            when (style) {
                // The New Year's Eve gift: shells rise, burst into rings of sparks one after another, and the sparks sag and fade.
                "fireworks" -> {
                    val shell = i % FIREWORK_SHELLS
                    val tt = (if (loop) ((elapsed + shell * span / FIREWORK_SHELLS) % span) else elapsed) / 1000f - shell * 0.25f * (if (loop) 0f else 1f)
                    if (tt < 0f) return@forEachIndexed
                    val rnd = Random(key.hashCode() * 31 + shell)
                    val cx = (0.2f + 0.6f * rnd.nextFloat()) * size.width
                    val cy = (0.14f + 0.3f * rnd.nextFloat()) * size.height
                    val color = colors[(shell + key.hashCode()).mod(colors.size)]
                    val rise = 0.45f
                    if (tt < rise) {
                        // The shell climbing, drawn once per shell.
                        if (i < FIREWORK_SHELLS) {
                            val y = size.height - (size.height - cy) * (tt / rise)
                            drawCircle(Color(0xFFFFF4C8), 3.5f * k, Offset(cx, y))
                            drawLine(Color(0x88FFD27A), Offset(cx, y), Offset(cx, y + 26f * k), 2f * k)
                        }
                        return@forEachIndexed
                    }
                    val s = tt - rise
                    val a = (1f - s / 1.7f).coerceIn(0f, 1f)
                    if (a <= 0f) return@forEachIndexed
                    val dir = Math.toRadians(p.rot.toDouble())
                    val reach = size.minDimension * (0.22f + 0.26f * p.speed) * (1f - kotlin.math.exp(-3.2f * s))
                    val x = cx + (cos(dir) * reach).toFloat()
                    val y = cy + (sin(dir) * reach).toFloat() + 60f * k * s * s
                    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = a), color.copy(alpha = 0f)), Offset(x, y), 14f * k), 14f * k, Offset(x, y))
                    drawCircle(color.copy(alpha = a), 4f * k, Offset(x, y))
                    drawCircle(Color.White.copy(alpha = a * 0.9f), 2.2f * k, Offset(x, y))
                }
                // Embers rise from below and go out.
                "embers" -> {
                    val y = (1.05f + p.y - p.speed * t * 0.55f) * size.height
                    val x = (p.x + 0.03f * sin(t * 5 + p.rot)) * size.width
                    val a = (fade * (1f - t / 3.2f)).coerceIn(0f, 1f)
                    drawCircle(Brush.radialGradient(listOf(p.color.copy(alpha = a), p.color.copy(alpha = 0f)), Offset(x, y), 12f * k), 12f * k, Offset(x, y))
                    drawCircle(Color(0xFFFFF4C8).copy(alpha = a), 3f * k, Offset(x, y))
                }
                else -> {
                    // Snow and petals drift down slowly and sway; coins and stars fall like confetti.
                    val slow = if (style == "snow" || style == "petals") 0.45f else 1f
                    val y = (p.y + (p.speed * t * t * 0.6f + p.speed * t * 0.4f) * slow) * size.height
                    val sway = if (style == "snow" || style == "petals") 0.05f else 0.02f
                    val x = (p.x + p.drift * t + sway * sin(t * 3 + p.rot)) * size.width
                    val c = p.color.copy(alpha = fade)
                    when (style) {
                        "coins" -> {
                            // A coin turning: its width breathes as it spins.
                            val w = 11f * k * abs(cos(t * 6 + p.rot))
                            drawOval(c, Offset(x - w, y - 11f * k), Size(2 * w + 1f, 22f * k))
                            drawOval(Color(0xFFFFF2B8).copy(alpha = fade * 0.8f), Offset(x - w * 0.5f, y - 7f * k), Size(w + 0.5f, 6f * k))
                        }
                        "petals" -> rotate(p.rot + t * 90f * (p.drift * 8), Offset(x, y)) {
                            drawOval(c, Offset(x - 9f * k, y - 5f * k), Size(18f * k, 10f * k))
                        }
                        "snow" -> {
                            drawCircle(Color(0xFF6F9CC4).copy(alpha = fade * 0.6f), (5.5f + (p.rot % 3f)) * k, Offset(x, y))
                            drawCircle(c, (4f + (p.rot % 3f)) * k, Offset(x, y))
                        }
                        "stars" -> {
                            val r = 11f * k * (0.7f + 0.3f * sin(t * 8 + p.rot))
                            drawPath(star(x, y, r), c)
                        }
                        else -> rotate(p.rot + t * 220f * p.drift * 6, Offset(x, y)) {
                            drawRect(c, Offset(x - 5f * k, y - 9f * k), Size(10f * k, 18f * k))
                        }
                    }
                }
            }
        }
    }
}

private fun star(x: Float, y: Float, r: Float): Path = Path().apply {
    for (i in 0 until 10) {
        val a = -PI / 2 + i * PI / 5
        val rr = if (i % 2 == 0) r else r * 0.42f
        val px = x + (cos(a) * rr).toFloat()
        val py = y + (sin(a) * rr).toFloat()
        if (i == 0) moveTo(px, py) else lineTo(px, py)
    }
    close()
}

private const val FIREWORK_SHELLS = 5

private class Piece(val x: Float, val y: Float, val speed: Float, val rot: Float, val drift: Float, val color: Color)

/**
 * The walker's level in the frame bought in the finery room (#109): silver, emerald or ruby with gems at the
 * corners, or the aurora turning around it. The plain frame is the ring alone.
 */
@Composable
fun LevelFrame(style: String, content: @Composable () -> Unit) {
    if (style == "plain") {
        content()
        return
    }
    val spin = rememberInfiniteTransition(label = "frame")
    val angle by spin.animateFloat(0f, 360f, infiniteRepeatable(tween(6000, easing = LinearEasing), RepeatMode.Restart), label = "angle")
    Box(contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(48.dp)) {
            val r = size.minDimension / 2 - 2.dp.toPx()
            val w = 3.dp.toPx()
            val (main, light, gem) = when (style) {
                "silver" -> Triple(Color(0xFFB8BEC6), Color(0xFFF2F5F8), Color(0xFF8E98A4))
                "emerald" -> Triple(Color(0xFF2E9E6A), Color(0xFFB9F0D2), Color(0xFF1E7A50))
                "ruby" -> Triple(Color(0xFFC23A4E), Color(0xFFFFC2CC), Color(0xFF8E1F33))
                else -> Triple(Color(0xFF7FB8FF), Color(0xFFE6D2FF), Color(0xFF6CC27A))
            }
            if (style == "aurora") {
                rotate(angle) {
                    drawCircle(
                        Brush.sweepGradient(listOf(Color(0xFF6CC27A), Color(0xFF7FB8FF), Color(0xFFB58CFF), Color(0xFFFF8FB8), Color(0xFF6CC27A))),
                        r, style = Stroke(w),
                    )
                }
                drawCircle(Brush.radialGradient(listOf(Color(0x337FB8FF), Color(0x007FB8FF)), center, r + w * 2), r + w * 2)
            } else {
                drawCircle(Brush.sweepGradient(listOf(main, light, main, light, main)), r, style = Stroke(w))
                for (i in 0 until 4) {
                    val a = PI / 4 + i * PI / 2
                    val o = Offset(center.x + (cos(a) * r).toFloat(), center.y + (sin(a) * r).toFloat())
                    drawCircle(gem, w * 0.95f, o)
                    drawCircle(light, w * 0.4f, o.copy(x = o.x - w * 0.25f, y = o.y - w * 0.25f))
                }
            }
        }
        content()
    }
}

