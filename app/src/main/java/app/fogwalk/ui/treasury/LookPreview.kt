package app.fogwalk.ui.treasury

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.fogwalk.R
import app.fogwalk.domain.Looks
import app.fogwalk.ui.GameData
import app.fogwalk.ui.components.Confetti
import app.fogwalk.ui.components.LevelFrame
import app.fogwalk.ui.components.ProgressRing
import app.fogwalk.ui.map.LookArt
import app.fogwalk.ui.map.Sprites
import app.fogwalk.ui.theme.U
import app.fogwalk.ui.theme.UType

/** Milliseconds since the preview came on screen, ticking every frame. */
@Composable
private fun frameClock(): Long {
    val t by produceState(0L) {
        val start = withFrameMillis { it }
        while (true) value = withFrameMillis { it } - start
    }
    return t
}

/** A look as it will be worn: the trail on a scrap of map, the stone, the frame, the burst. */
@Composable
fun LookPreview(look: Looks.Look, data: GameData) {
    when (look.kind) {
        Looks.Kind.TRAIL -> TrailPreview(look.id)
        Looks.Kind.STONE -> Image(
            painterResource(Sprites.ids.getValue(Sprites.monument(look.id, 3))), null, Modifier.fillMaxHeight().aspectRatio(0.7f),
        )
        Looks.Kind.FRAME -> Box(Modifier.scale(1.5f), contentAlignment = Alignment.Center) {
            LevelFrame(look.id) {
                ProgressRing(0.62f, Modifier.size(40.dp), stroke = 4.dp) {
                    Text(data.level.toString(), style = UType.Strong.copy(fontSize = 15.sp))
                }
            }
        }
        Looks.Kind.BURST -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Image(painterResource(app.fogwalk.ui.Art.chest(app.fogwalk.domain.Rarity.RARE, open = true)), null, Modifier.fillMaxHeight(0.7f).aspectRatio(1f))
            Confetti(look.key, Modifier.fillMaxSize(), style = look.id, loop = true)
        }
    }
}

/** A winding walk over a pale scrap of map, in the trail [id]. */
@Composable
private fun TrailPreview(id: String) {
    val t = frameClock()
    val accent = U.c.accent.toArgb()
    val path = remember { android.graphics.Path() }
    Box(Modifier.fillMaxWidth().aspectRatio(1.4f).clip(U.RSm).background(Color(0xFFE8E4DA))) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawLine(Color.White, androidx.compose.ui.geometry.Offset(0f, h * 0.3f), androidx.compose.ui.geometry.Offset(w, h * 0.45f), 6f)
            drawLine(Color.White, androidx.compose.ui.geometry.Offset(w * 0.7f, 0f), androidx.compose.ui.geometry.Offset(w * 0.6f, h), 5f)
            path.reset()
            path.moveTo(w * 0.08f, h * 0.8f)
            path.cubicTo(w * 0.3f, h * 0.2f, w * 0.55f, h * 0.95f, w * 0.92f, h * 0.22f)
            drawIntoCanvas { LookArt.trail(it.nativeCanvas, path, id, t, density, accent) }
        }
    }
}

@Composable
fun lookName(look: Looks.Look): String = stringResource(lookRes(look).first)

@Composable
fun lookText(look: Looks.Look): String = stringResource(lookRes(look).second)

private fun lookRes(look: Looks.Look): Pair<Int, Int> = when (look.key) {
    "trail:ink" -> R.string.trail_ink to R.string.trail_ink_text
    "trail:gold" -> R.string.trail_gold to R.string.trail_gold_text
    "trail:ember" -> R.string.trail_ember to R.string.trail_ember_text
    "trail:frost" -> R.string.trail_frost to R.string.trail_frost_text
    "trail:fireflies" -> R.string.trail_fireflies to R.string.trail_fireflies_text
    "trail:paws" -> R.string.trail_paws to R.string.trail_paws_text
    "trail:garland" -> R.string.trail_garland to R.string.trail_garland_text
    "stone:stone" -> R.string.stone_stone to R.string.stone_stone_text
    "stone:marble" -> R.string.stone_marble to R.string.stone_marble_text
    "stone:bronze" -> R.string.stone_bronze to R.string.stone_bronze_text
    "stone:jade" -> R.string.stone_jade to R.string.stone_jade_text
    "stone:obsidian" -> R.string.stone_obsidian to R.string.stone_obsidian_text
    "stone:gold" -> R.string.stone_gold to R.string.stone_gold_text
    "frame:plain" -> R.string.frame_plain to R.string.frame_plain_text
    "frame:silver" -> R.string.frame_silver to R.string.frame_silver_text
    "frame:emerald" -> R.string.frame_emerald to R.string.frame_emerald_text
    "frame:ruby" -> R.string.frame_ruby to R.string.frame_ruby_text
    "frame:aurora" -> R.string.frame_aurora to R.string.frame_aurora_text
    "burst:confetti" -> R.string.burst_confetti to R.string.burst_confetti_text
    "burst:coins" -> R.string.burst_coins to R.string.burst_coins_text
    "burst:petals" -> R.string.burst_petals to R.string.burst_petals_text
    "burst:snow" -> R.string.burst_snow to R.string.burst_snow_text
    "burst:stars" -> R.string.burst_stars to R.string.burst_stars_text
    "burst:fireworks" -> R.string.burst_fireworks to R.string.burst_fireworks_text
    else -> R.string.burst_embers to R.string.burst_embers_text
}
