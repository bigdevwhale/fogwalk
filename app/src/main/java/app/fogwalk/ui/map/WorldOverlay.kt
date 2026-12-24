package app.fogwalk.ui.map

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.MotionEvent
import app.fogwalk.domain.Cache
import app.fogwalk.domain.Caches
import app.fogwalk.domain.FogStore
import app.fogwalk.domain.Altars
import app.fogwalk.domain.Races
import app.fogwalk.domain.Rarity
import app.fogwalk.domain.Shrine
import app.fogwalk.domain.ShrineKind
import app.fogwalk.domain.TreasureMap
import app.fogwalk.explore.Fix
import app.fogwalk.geo.Grid
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Something on the map the walker can tap. */
sealed interface Pick {
    data class OfCache(val cache: Cache, val sensed: Boolean) : Pick
    data class OfShrine(val kind: ShrineKind) : Pick
    data class OfLand(val sector: Long) : Pick
    data object OfTreasure : Pick
    /** The shadow race's route, by its start or finish flag. */
    data object OfRace : Pick
}

/** A race in progress, ready to draw: the route, when the old walk passed each point, and how far along each is. */
class RaceView(
    val route: List<Pair<Double, Double>>,
    val times: LongArray,
    val along: DoubleArray,
    val started: Long,
    val reached: Int,
) {
    /** Metres along the route the shadow has come at [now]. */
    fun shadowM(now: Long): Double = if (started == 0L) 0.0 else Races.shadow(times, along, now - started)
}

/** What the overlay needs from the app; swapped as a whole when anything changes. */
class Scene(
    val fix: Fix?,
    val trail: List<Pair<Double, Double>>,
    val shrines: List<Shrine>,
    /** The shrine reached today, or the one set out for. */
    val shrineChosen: ShrineKind?,
    val shrineReached: Boolean,
    /** Altars set on the ground, in order. */
    val ring: List<Pair<Double, Double>>,
    val week: Long,
    val opened: Set<String>,
    val radar: Boolean,
    val style: String,
    val density: Float,
    val rarityColors: IntArray,
    val accent: Int,
    val gold: Int,
    /** The shadow's colour: its route and the part of it walked again. */
    val shadow: Int,
    /** The land tapped on the map, highlighted. */
    val picked: Long?,
    /** How far chests glimmer through the mist. */
    val senseM: Double,
    /** A chest the tavern told of, shown through the mist. */
    val rumor: String?,
    val treasure: TreasureMap?,
    val race: RaceView?,
    /** How near the walker must come to the tapped chest or shrine: lat, lon and metres. */
    val reach: Triple<Double, Double, Double>? = null,
    /** Who walks in the walker's place (#41); the token draws as before. */
    val companion: String = app.fogwalk.domain.Companions.TOKEN,
    /** Monuments on lands, by level. */
    val monuments: Map<Long, Int> = emptyMap(),
    /** Where monuments stand, by land; one without a site stands at its land's heart. */
    val sites: Map<Long, app.fogwalk.domain.Monuments.Site> = emptyMap(),
    /** The chest the seeker's compass points to, shown through the mist like the rumoured one. */
    val compass: String? = null,
    /** The looks worn: the trail's and the monuments' stone (#109). */
    val trailStyle: String = "ink",
    val stone: String = "stone",
    /** The expedition under way, its camps on the map. */
    val expedition: app.fogwalk.domain.Expedition? = null,
    /** True while a falling star is being aimed (#132): a tap on the map places [aim] instead of picking. */
    val aiming: Boolean = false,
    /** Where the star would fall, and whether that is inside the walker's land. */
    val aim: Pair<Double, Double>? = null,
    val aimOk: Boolean = false,
    val aimM: Double = 0.0,
    /** The colour of a spot the star may not fall on. */
    val warn: Int = 0xFFC0533A.toInt(),
    /** The walker's own marks (#128). */
    val marks: List<app.fogwalk.domain.Mark> = emptyList(),
)

/**
 * The fog and everything that lives in it, drawn over the tiles. The fog is painted into a bitmap at
 * a fraction of the screen size, explored cells are cut out as circles, and the bitmap is scaled up
 * with filtering, which gives soft cloud-like edges for free. It is rebuilt only when the view or the
 * explored ground changes; the pulsing markers on top redraw every frame.
 */
class WorldOverlay(
    private val fog: FogStore,
    private val density: Float,
    private val onPick: (Pick?) -> Unit,
    private val onLongPress: ((Double, Double) -> Unit)?,
    /** A tap while a falling star is aimed: where it should fall. */
    private val onAim: (Double, Double) -> Unit = { _, _ -> },
    /** A tap on one of the walker's own marks. */
    private val onMark: (app.fogwalk.domain.Mark) -> Unit = {},
    /** The painted figures by name (a companion or a monument tier), null when there is none. */
    private val sprite: (String) -> Bitmap? = { null },
) : Overlay() {
    /** How far the map is turned, so figures can stand upright on it. */
    private var turn = 0f
    private val spritePaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val spriteDst = RectF()
    @Volatile
    var scene: Scene? = null

    private val scale = 3
    private var fogBitmap: Bitmap? = null
    private var fogCanvas: Canvas? = null
    private var fogKey: List<Any>? = null
    /** The view the fog bitmap was rendered for: scale and world corner, in Mercator units. */
    private var cacheAx = 1.0
    private var cacheAy = 1.0
    private var cacheOx = 0.0
    private var cacheOy = 0.0
    private var lastAx = 0.0
    private var zoomedAt = 0L
    private val dst = RectF()

    private val clearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }
    private val texPaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP) }
    private val blitPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val path = Path()

    /** Screen = a * mercator + b, refreshed each frame. */
    private var ax = 0.0
    private var bx = 0.0
    private var ay = 0.0
    private var by = 0.0

    /** Lands are drawn at this map scale, so a tap between markers may pick one. */
    private var landsShown = false

    /** Markers drawn this frame, for taps. */
    private val hits = ArrayList<Pair<Pick, FloatArray>>()
    private val markHits = ArrayList<Pair<app.fogwalk.domain.Mark, FloatArray>>()

    private fun sx(lon: Double) = (ax * Grid.mx(lon) + bx).toFloat()
    private fun sy(lat: Double) = (ay * Grid.my(lat) + by).toFloat()

    override fun draw(c: Canvas, mv: MapView, shadow: Boolean) {
        if (shadow) return
        val s = scene ?: return
        val w = mv.width
        val h = mv.height
        if (w == 0 || h == 0) return
        val proj = mv.projection
        val bb = proj.boundingBox
        val nw = proj.toPixels(GeoPoint(bb.latNorth, bb.lonWest), null)
        val se = proj.toPixels(GeoPoint(bb.latSouth, bb.lonEast), null)
        val mx0 = Grid.mx(bb.lonWest)
        val mx1 = Grid.mx(bb.lonEast)
        val my0 = Grid.my(bb.latNorth)
        val my1 = Grid.my(bb.latSouth)
        if (mx1 - mx0 <= 0 || my1 - my0 <= 0) return
        ax = (se.x - nw.x) / (mx1 - mx0)
        bx = nw.x - ax * mx0
        ay = (se.y - nw.y) / (my1 - my0)
        by = nw.y - ay * my0

        turn = mv.mapOrientation
        drawFog(c, s, w, h, mv.mapOrientation)
        drawLands(c, s, w, h, mx0, mx1, my0, my1)
        hits.clear()
        val t = System.currentTimeMillis()
        drawMonuments(c, s, mx0, mx1, my0, my1)
        drawTreasure(c, s)
        drawExpedition(c, s, t)
        drawTrail(c, s, t)
        drawRace(c, s, t)
        drawRing(c, s, t)
        drawReach(c, s)
        drawAim(c, s, t)
        drawCaches(c, s, mx0, mx1, my0, my1, t)
        drawShrines(c, s, t)
        drawMarks(c, s, w, h)
        drawWalker(c, s)
    }

    /** The walker's own marks (#128): pins standing upright, their words under them once the map is near enough. */
    private fun drawMarks(c: Canvas, s: Scene, w: Int, h: Int) {
        markHits.clear()
        val d = density
        // Room for a turned map's corners and for the words beside a pin just off the screen.
        val m = max(w, h) / 2f
        for (k in s.marks) {
            val x = sx(k.lon)
            val y = sy(k.lat)
            if (x < -m || y < -m || x > w + m || y > h + m) continue
            c.save()
            c.rotate(-turn, x, y)
            val r = 9 * d
            val cy = y - 22 * d
            path.reset()
            path.moveTo(x, y)
            path.lineTo(x - r * 0.88f, cy + r * 0.48f)
            path.arcTo(RectF(x - r, cy - r, x + r, cy + r), 151f, 238f)
            path.close()
            fill.shader = null
            fill.color = 0x40000000
            c.drawOval(RectF(x - 5 * d, y - 2 * d, x + 5 * d, y + 2 * d), fill)
            fill.color = MARKS[Math.floorMod(k.color, MARKS.size)]
            c.drawPath(path, fill)
            stroke.color = 0xFF4A3420.toInt()
            stroke.strokeWidth = 1.6f * d
            c.drawPath(path, stroke)
            fill.color = 0xFFFFF6E0.toInt()
            c.drawCircle(x, cy, 3.4f * d, fill)
            if (k.words.isNotEmpty() && metersPx(k.lat) * 1000 > 60 * d) {
                val label = if (k.words.length > 22) k.words.take(21).trimEnd() + "…" else k.words
                text.textSize = 11 * d
                val half = text.measureText(label) / 2 + 6 * d
                fill.color = 0xE6FFF6E0.toInt()
                c.drawRoundRect(RectF(x - half, y + 4 * d, x + half, y + 20 * d), 8 * d, 8 * d, fill)
                text.color = 0xFF4A3420.toInt()
                c.drawText(label, x, y + 15.8f * d, text)
            }
            c.restore()
            // The finger aims at the pin's head, which stands above its foot on the screen, not on the turned map.
            val a = Math.toRadians(turn.toDouble())
            markHits += k to floatArrayOf(x - (18 * d * sin(a)).toFloat(), y - (18 * d * kotlin.math.cos(a)).toFloat())
        }
    }

    /**
     * The fog is rendered once, with a margin around the screen and pinned to a fixed lattice of the
     * world, then only moved and scaled while the map pans or zooms. Re-rendering it every frame made
     * the soft edges shimmer as they landed on the coarse bitmap's pixels a fraction differently.
     * It is redrawn when new ground is revealed, when the view leaves the margin, or once a zoom settles.
     */
    private fun drawFog(c: Canvas, s: Scene, w: Int, h: Int, turn: Float) {
        // A turned map draws on a turned canvas: the fog must cover the screen's turned rectangle (#37).
        val rad = Math.toRadians(turn.toDouble())
        val cs = abs(kotlin.math.cos(rad)); val sn = abs(kotlin.math.sin(rad))
        val ex = (w * cs + h * sn) / 2 - w / 2.0
        val ey = (w * sn + h * cs) / 2 - h / 2.0
        val key = listOf(fog.version.value, s.style, s.density, w, h)
        val now = android.os.SystemClock.uptimeMillis()
        if (ax != lastAx) zoomedAt = now
        lastAx = ax
        val bmp = fogBitmap
        val ratio = ax / cacheAx
        val rebuild = bmp == null || key != fogKey || run {
            val l = ax * cacheOx + bx
            val t = ay * cacheOy + by
            val r = l + bmp.width * scale * ratio
            val b = t + bmp.height * scale * (ay / cacheAy)
            val covers = l <= -ex && t <= -ey && r >= w + ex && b >= h + ey
            // Mid-zoom the old fog is stretched; it is redrawn sharp when the fingers rest.
            val settled = abs(ratio - 1) > 0.002 && now - zoomedAt > 220
            !covers || ratio !in 0.7..1.45 || settled
        }
        if (rebuild) {
            render(s, w, h, max(ex, ey))
            fogKey = key
        }
        val f = fogBitmap ?: return
        val l = (ax * cacheOx + bx).toFloat()
        val t = (ay * cacheOy + by).toFloat()
        dst.set(l, t, l + (f.width * scale * ax / cacheAx).toFloat(), t + (f.height * scale * ay / cacheAy).toFloat())
        c.drawBitmap(f, null, dst, blitPaint)
    }

    private fun render(s: Scene, w: Int, h: Int, turned: Double = 0.0) {
        val margin = max(w, h) * 0.3 + turned
        // Mercator units per fog pixel, and the cache's corner snapped to that lattice.
        cacheAx = ax
        cacheAy = ay
        val ux = scale / ax
        val uy = scale / ay
        cacheOx = floor(((-margin - bx) / ax) / ux) * ux
        cacheOy = floor(((-margin - by) / ay) / uy) * uy
        val fw = ((w + 2 * margin) / scale).toInt() + 3
        val fh = ((h + 2 * margin) / scale).toInt() + 3
        var bmp = fogBitmap
        if (bmp == null || bmp.width != fw || bmp.height != fh) {
            bmp?.recycle()
            bmp = Bitmap.createBitmap(fw, fh, Bitmap.Config.ARGB_8888)
            fogBitmap = bmp
            fogCanvas = Canvas(bmp)
        }
        val fc = fogCanvas!!
        bmp.eraseColor(0)
        val look = FogStyles.look(s.style)
        fill.shader = null
        fill.color = look.base
        fill.alpha = (s.density * 255).toInt()
        fc.drawRect(0f, 0f, fw.toFloat(), fh.toFloat(), fill)
        // The cloud texture sticks to the world, scaled to stay a few hundred pixels wide.
        val tex = FogStyles.texture(s.style)
        val shader = BitmapShader(tex, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        var tilePx = ax / scale / (1 shl 14)
        while (tilePx < 200) tilePx *= 2
        while (tilePx > 400) tilePx /= 2
        val m = Matrix()
        val k = (tilePx / tex.width).toFloat()
        m.setScale(k, k)
        m.postTranslate(((-cacheOx / ux) % tilePx).toFloat(), ((-cacheOy / uy) % tilePx).toFloat())
        shader.setLocalMatrix(m)
        texPaint.shader = shader
        texPaint.alpha = 255
        fc.drawRect(0f, 0f, fw.toFloat(), fh.toFloat(), texPaint)
        cutExplored(fc, cacheOx, cacheOx + fw * ux, cacheOy, cacheOy + fh * uy)
    }

    private fun cutExplored(fc: Canvas, mx0: Double, mx1: Double, my0: Double, my1: Double) {
        // The finest level whose cells are still a few pixels wide.
        var level = FogStore.LEVELS.last()
        for (l in FogStore.LEVELS) {
            if (ax / (1 shl l) >= 4 * density) {
                level = l
                break
            }
        }
        val n = 1 shl level
        val cellPx = ax / n / scale
        val margin = 2
        val x0 = max(0, floor(mx0 * n).toInt() - margin)
        val x1 = min(n - 1, floor(mx1 * n).toInt() + margin)
        val y0 = max(0, floor(my0 * n).toInt() - margin)
        val y1 = min(n - 1, floor(my1 * n).toInt() + margin)
        val capacity = 1 shl ((Grid.Z - level) * 2)
        val r = max(1.2, cellPx * 1.05).toFloat()
        clearPaint.color = 0xFF000000.toInt()
        // A soft edge on each cut so the clearing reads as thinning fog, not a row of coins.
        clearPaint.maskFilter = if (r >= 3) BlurMaskFilter(r * 0.7f, BlurMaskFilter.Blur.NORMAL) else null
        val kx = ax / scale
        val ky = ay / scale
        fog.visit(level, x0, y0, x1, y1) { x, y, count ->
            val strength = if (level == Grid.Z) 1.0 else min(1.0, 0.3 + sqrt(count.toDouble() / capacity) * 1.15)
            clearPaint.alpha = (strength * 255).toInt()
            val cx = (((x + 0.5) / n - mx0) * kx).toFloat()
            val cy = (((y + 0.5) / n - my0) * ky).toFloat()
            fc.drawCircle(cx, cy, r, clearPaint)
        }
    }

    /**
     * Borders of the lands as dashed gilt lines, the walker's own land drawn bolder. Names stay off
     * the map; tapping a land shows its card.
     */
    private fun drawLands(c: Canvas, s: Scene, w: Int, h: Int, mx0: Double, mx1: Double, my0: Double, my1: Double) {
        val n = 1 shl Grid.SECTOR_Z
        val sidePx = ax / n
        landsShown = sidePx >= 70 * density
        if (!landsShown) return
        val x0 = floor(mx0 * n).toInt()
        val x1 = floor(mx1 * n).toInt()
        val y0 = floor(my0 * n).toInt()
        val y1 = floor(my1 * n).toInt()
        if ((x1 - x0 + 1).toLong() * (y1 - y0 + 1) > 400) return
        val d = density
        border.color = s.gold
        border.alpha = 150
        border.strokeWidth = 1.6f * d
        border.pathEffect = android.graphics.DashPathEffect(floatArrayOf(9 * d, 6 * d), 0f)
        for (x in x0..x1 + 1) {
            val px = (ax * x / n + bx).toFloat()
            c.drawLine(px, 0f, px, h.toFloat(), border)
        }
        for (y in y0..y1 + 1) {
            val py = (ay * y / n + by).toFloat()
            c.drawLine(0f, py, w.toFloat(), py, border)
        }
        val here = s.fix?.takeIf { it.time > 0 }?.let { Grid.sector(Grid.cell(it.lat, it.lon)) }
        if (here != null) {
            val hx = Grid.x(here)
            val hy = Grid.y(here)
            border.alpha = 235
            border.strokeWidth = 3f * d
            border.pathEffect = android.graphics.DashPathEffect(floatArrayOf(14 * d, 6 * d), 0f)
            c.drawRect((ax * hx / n + bx).toFloat(), (ay * hy / n + by).toFloat(), (ax * (hx + 1) / n + bx).toFloat(), (ay * (hy + 1) / n + by).toFloat(), border)
        }
        border.pathEffect = null
        // The land picked on the map, washed in gold.
        s.picked?.let { k ->
            val px = Grid.x(k)
            val py = Grid.y(k)
            val r = RectF((ax * px / n + bx).toFloat(), (ay * py / n + by).toFloat(), (ax * (px + 1) / n + bx).toFloat(), (ay * (py + 1) / n + by).toFloat())
            fill.shader = null
            fill.color = withAlpha(s.gold, 40)
            c.drawRect(r, fill)
            border.color = s.gold
            border.alpha = 255
            border.strokeWidth = 3f * d
            c.drawRect(r, border)
        }
    }

    private fun metersPx(lat: Double) = (ax / Grid.N / Grid.cellMeters(lat)).toFloat()

    /** The treasure map's circle: a dashed gilt ring with a faint wash and a "?" at its heart. */
    private fun drawTreasure(c: Canvas, s: Scene) {
        val t = s.treasure ?: return
        val x = sx(t.cLon)
        val y = sy(t.cLat)
        val d = density
        val r = (t.radius.toFloat() * metersPx(t.cLat)).coerceAtLeast(10 * d)
        fill.shader = null
        fill.color = withAlpha(s.gold, 34)
        c.drawCircle(x, y, r, fill)
        stroke.pathEffect = android.graphics.DashPathEffect(floatArrayOf(10 * d, 7 * d), 0f)
        stroke.strokeWidth = 2.4f * d
        stroke.color = s.gold
        stroke.alpha = 230
        c.drawCircle(x, y, r, stroke)
        stroke.pathEffect = null
        text.color = s.gold
        text.textSize = 20 * d
        text.setShadowLayer(4 * d, 0f, 0f, 0x88FFFFFF.toInt())
        // Upright on a turned map, not a «¿» (#107).
        c.save()
        c.rotate(-turn, x, y)
        c.drawText("?", x, y + 7 * d, text)
        c.restore()
        text.clearShadowLayer()
        hits += Pick.OfTreasure to floatArrayOf(x, y)
    }

    /** The raced route, the part already retraced in ink, the start and finish, and the shadow on its way. */
    private fun drawRace(c: Canvas, s: Scene, now: Long) {
        val r = s.race ?: return
        if (r.route.size < 2) return
        val d = density
        path.reset()
        r.route.forEachIndexed { i, (lat, lon) -> if (i == 0) path.moveTo(sx(lon), sy(lat)) else path.lineTo(sx(lon), sy(lat)) }
        stroke.strokeCap = Paint.Cap.ROUND
        stroke.strokeJoin = Paint.Join.ROUND
        // The shadow's way in its own colour, never the trail's green: dotted ahead, solid where walked again.
        stroke.pathEffect = android.graphics.DashPathEffect(floatArrayOf(2 * d, 8 * d), 0f)
        stroke.strokeWidth = 5f * d
        stroke.color = s.shadow
        stroke.alpha = 230
        c.drawPath(path, stroke)
        stroke.pathEffect = null
        if (r.started > 0 && r.reached > 0) {
            path.reset()
            for (i in 0..r.reached) {
                val (lat, lon) = r.route[i]
                if (i == 0) path.moveTo(sx(lon), sy(lat)) else path.lineTo(sx(lon), sy(lat))
            }
            stroke.color = 0xFFFFFFFF.toInt()
            stroke.alpha = 200
            stroke.strokeWidth = 8.5f * d
            c.drawPath(path, stroke)
            stroke.color = s.shadow
            stroke.alpha = 255
            stroke.strokeWidth = 5 * d
            c.drawPath(path, stroke)
        }
        // Start and finish as little pennants on poles: round marks were taken for a second walker.
        fun flag(p: Pair<Double, Double>, color: Int) {
            val x = sx(p.second)
            val y = sy(p.first)
            c.save()
            c.rotate(-turn, x, y)
            fill.shader = null
            fill.color = 0x55000000
            c.drawOval(RectF(x - 5 * d, y - 2 * d, x + 5 * d, y + 2 * d), fill)
            stroke.pathEffect = null
            stroke.strokeWidth = 2.2f * d
            stroke.color = 0xFF4A3420.toInt()
            stroke.alpha = 255
            c.drawLine(x, y, x, y - 26 * d, stroke)
            path.reset()
            path.moveTo(x, y - 26 * d)
            path.lineTo(x + 15 * d, y - 21 * d)
            path.lineTo(x, y - 15 * d)
            path.close()
            fill.color = color
            c.drawPath(path, fill)
            stroke.strokeWidth = 1.2f * d
            c.drawPath(path, stroke)
            c.restore()
        }
        flag(r.route.first(), 0xFF5E8C4A.toInt())
        flag(r.route.last(), s.gold)
        // Either flag opens the race's card; the flag's cloth sits above its foot.
        for ((lat, lon) in listOf(r.route.first(), r.route.last())) hits += Pick.OfRace to floatArrayOf(sx(lon), sy(lat) - 18 * d)
        if (r.started > 0) {
            val (lat, lon) = Races.pointAt(r.route, r.along, r.shadowM(now))
            val x = sx(lon)
            val y = sy(lat)
            // The shadow: the walker's own figure in smoke.
            glow.shader = RadialGradient(x, y, 26 * d, intArrayOf(withAlpha(s.shadow, 153), withAlpha(s.shadow, 0)), null, Shader.TileMode.CLAMP)
            c.drawCircle(x, y, 26 * d, glow)
            glow.shader = null
            val pal = s.companion.takeIf { it != app.fogwalk.domain.Companions.TOKEN }?.let { sprite("companion_$it") }
            if (pal != null) {
                spritePaint.colorFilter = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix().apply { setSaturation(0f) })
                spritePaint.alpha = 150
                drawSprite(c, pal, x, y, 46 * d, centred = true)
                spritePaint.colorFilter = null
                spritePaint.alpha = 255
            } else {
                fill.color = 0xCC3C3946.toInt()
                c.drawCircle(x, y, 11 * d, fill)
                fill.color = 0x99D8D4E0.toInt()
                c.drawCircle(x, y, 6 * d, fill)
            }
        }
    }

    /**
     * The altars set so far, joined in the order they stood up, and the side that would close the ring,
     * in faint ink while it is too long or too few stand.
     */
    private fun drawRing(c: Canvas, s: Scene, t: Long) {
        val ring = s.ring
        if (ring.isEmpty()) return
        val d = density
        stroke.strokeCap = Paint.Cap.ROUND
        stroke.strokeJoin = Paint.Join.ROUND
        if (ring.size >= 2) {
            path.reset()
            ring.forEachIndexed { i, (lat, lon) -> if (i == 0) path.moveTo(sx(lon), sy(lat)) else path.lineTo(sx(lon), sy(lat)) }
            stroke.pathEffect = null
            stroke.strokeWidth = 3.5f * d
            stroke.color = AZURE
            stroke.alpha = 220
            c.drawPath(path, stroke)
        }
        if (ring.size >= 2) {
            val ok = Altars.canClose(ring)
            stroke.pathEffect = android.graphics.DashPathEffect(floatArrayOf(7 * d, 7 * d), -(t / 40f) % (14 * d))
            stroke.strokeWidth = 2.5f * d
            stroke.color = if (ok) AZURE else 0xFF9C9488.toInt()
            stroke.alpha = if (ok) 230 else 150
            c.drawLine(sx(ring.last().second), sy(ring.last().first), sx(ring.first().second), sy(ring.first().first), stroke)
            stroke.pathEffect = null
        }
        if (Altars.canClose(ring)) {
            path.reset()
            ring.forEachIndexed { i, (lat, lon) -> if (i == 0) path.moveTo(sx(lon), sy(lat)) else path.lineTo(sx(lon), sy(lat)) }
            path.close()
            fill.shader = null
            fill.color = withAlpha(AZURE, 40)
            c.drawPath(path, fill)
        }
        val art = sprite("altar")
        ring.forEachIndexed { i, (lat, lon) ->
            val x = sx(lon)
            val y = sy(lat)
            if (art != null) {
                drawAltar(c, art, x, y, t, i)
                return@forEachIndexed
            }
            // A small standing stone with a blue flame.
            fill.shader = null
            fill.color = 0x55000000
            c.drawOval(RectF(x - 8 * d, y - 1 * d, x + 8 * d, y + 4 * d), fill)
            fill.color = 0xFF6B6259.toInt()
            c.drawRoundRect(RectF(x - 6 * d, y - 12 * d, x + 6 * d, y + 2 * d), 2 * d, 2 * d, fill)
            val flick = (sin(t / 180.0 + lat * 1e4) * 1.5 * d).toFloat()
            glow.shader = RadialGradient(x, y - 16 * d, 12 * d, intArrayOf(withAlpha(AZURE, 220), withAlpha(AZURE, 0)), null, Shader.TileMode.CLAMP)
            c.drawCircle(x, y - 16 * d, 12 * d, glow)
            glow.shader = null
            fill.color = 0xFFDDEEFF.toInt()
            c.drawCircle(x, y - 15 * d - flick, 3 * d, fill)
        }
    }

    /**
     * The painted altar from the merchant's shelf (#80), stood upright on a turned map: an azure halo breathing
     * behind it, its rune glowing in time, and a thin thread of light rising from it so the ring reads from afar.
     */
    private fun drawAltar(c: Canvas, art: Bitmap, x: Float, y: Float, t: Long, i: Int) {
        val d = density
        val h = 34 * d
        // Each altar breathes a little out of step with the last, so the ring shimmers rather than blinks.
        val breath = ((sin(t / 520.0 + i * 1.3) + 1) / 2).toFloat()
        c.save()
        c.rotate(-turn, x, y)
        fill.shader = null
        fill.color = 0x48000000
        c.drawOval(RectF(x - h * 0.5f, y - h * 0.08f, x + h * 0.5f, y + h * 0.1f), fill)
        glow.shader = android.graphics.LinearGradient(x, y - h * 2.6f, x, y - h * 0.5f, withAlpha(AZURE, 0), withAlpha(AZURE, (90 + 60 * breath).toInt()), Shader.TileMode.CLAMP)
        c.drawRect(x - 2.5f * d, y - h * 2.6f, x + 2.5f * d, y - h * 0.5f, glow)
        glow.shader = RadialGradient(x, y - h * 0.5f, h * (0.85f + 0.1f * breath), intArrayOf(withAlpha(AZURE, (110 + 50 * breath).toInt()), withAlpha(AZURE, 0)), null, Shader.TileMode.CLAMP)
        c.drawCircle(x, y - h * 0.5f, h * (0.85f + 0.1f * breath), glow)
        drawSprite(c, art, x, y + 2 * d, h, upright = true)
        // The rune on its face sits about 40% up the stone.
        val rx = x
        val ry = y + 2 * d - h * 0.4f
        glow.shader = RadialGradient(rx, ry, h * 0.28f, intArrayOf(withAlpha(0xFFDDF4FF.toInt(), (70 + 120 * breath).toInt()), withAlpha(AZURE, 0)), null, Shader.TileMode.CLAMP)
        c.drawCircle(rx, ry, h * 0.28f, glow)
        glow.shader = null
        c.restore()
    }

    /** A dashed ring around the tapped chest or shrine: step inside it and it is yours. */
    private fun drawReach(c: Canvas, s: Scene) {
        val (lat, lon, m) = s.reach ?: return
        val x = sx(lon)
        val y = sy(lat)
        val d = density
        val r = m.toFloat() * metersPx(lat)
        if (r < 6 * d) return
        fill.shader = null
        fill.color = withAlpha(s.accent, 26)
        c.drawCircle(x, y, r, fill)
        stroke.pathEffect = android.graphics.DashPathEffect(floatArrayOf(8 * d, 6 * d), 0f)
        stroke.strokeWidth = 2.2f * d
        stroke.color = s.accent
        stroke.alpha = 220
        c.drawCircle(x, y, r, stroke)
        stroke.pathEffect = null
    }

    /** Where the falling star would land: a gilt circle of the ground it clears, warning red outside the walker's land. */
    private fun drawAim(c: Canvas, s: Scene, t: Long) {
        val (lat, lon) = s.aim ?: return
        val x = sx(lon)
        val y = sy(lat)
        val d = density
        val color = if (s.aimOk) s.gold else s.warn
        val r = (s.aimM.toFloat() * metersPx(lat)).coerceAtLeast(10 * d)
        fill.shader = null
        fill.color = withAlpha(color, 72)
        c.drawCircle(x, y, r, fill)
        stroke.pathEffect = android.graphics.DashPathEffect(floatArrayOf(10 * d, 6 * d), (t / 40 % 16).toFloat() * d)
        stroke.strokeWidth = 3.2f * d
        stroke.color = color
        stroke.alpha = 235
        c.drawCircle(x, y, r, stroke)
        stroke.pathEffect = null
        // The cross-hairs at its heart.
        stroke.strokeWidth = 2f * d
        val k = 9 * d
        c.drawLine(x - k, y, x + k, y, stroke)
        c.drawLine(x, y - k, x, y + k, stroke)
    }

    /** The walk so far, in the trail the walker wears (#109). */
    private fun drawTrail(c: Canvas, s: Scene, t: Long) {
        if (s.trail.size < 2) return
        path.reset()
        s.trail.forEachIndexed { i, (lat, lon) ->
            if (i == 0) path.moveTo(sx(lon), sy(lat)) else path.lineTo(sx(lon), sy(lat))
        }
        LookArt.trail(c, path, s.trailStyle, t, density, s.accent)
    }

    /**
     * The expedition's camps as painted flags with their number, the goal's golden one taller, joined by a faint
     * dashed way; the next is ringed by how near it must be come, and camps behind stand pale.
     */
    private fun drawExpedition(c: Canvas, s: Scene, t: Long) {
        val x = s.expedition ?: return
        val d = density
        val ink = 0xFF8A5A2B.toInt()
        path.reset()
        s.fix?.takeIf { it.time > 0 }?.let { f -> path.moveTo(sx(f.lon), sy(f.lat)) } ?: x.camps.firstOrNull()?.let { (la, lo) -> path.moveTo(sx(lo), sy(la)) }
        for (i in x.reached until x.camps.size) path.lineTo(sx(x.camps[i].second), sy(x.camps[i].first))
        stroke.pathEffect = android.graphics.DashPathEffect(floatArrayOf(3 * d, 9 * d), 0f)
        stroke.strokeCap = Paint.Cap.ROUND
        stroke.strokeWidth = 3.5f * d
        stroke.color = ink
        stroke.alpha = 150
        c.drawPath(path, stroke)
        stroke.pathEffect = null
        x.next?.let { (la, lo) ->
            val px = sx(lo)
            val py = sy(la)
            val r = (app.fogwalk.domain.Expeditions.REACH_M * metersPx(la)).toFloat().coerceAtLeast(10 * d)
            val pulse = (0.5 + 0.5 * sin(t / 500.0)).toFloat()
            fill.shader = null
            fill.color = withAlpha(0xFFE0A050.toInt(), (30 + 30 * pulse).toInt())
            c.drawCircle(px, py, r, fill)
        }
        x.camps.forEachIndexed { i, (la, lo) ->
            val px = sx(lo)
            val py = sy(la)
            val behind = i < x.reached
            val goal = i == x.camps.lastIndex
            val art = sprite(if (goal) "flag_goal" else "flag_camp") ?: return@forEachIndexed
            val tall = if (goal) 54 * d else 44 * d
            // The mound's foot sits a little below the spot, so the pole stands on it.
            spritePaint.alpha = if (behind) 120 else 255
            drawSprite(c, art, px, py + tall * 0.06f, tall)
            spritePaint.alpha = 255
            if (goal) return@forEachIndexed
            // The camp's number in a small gold seal at the pole's foot.
            c.save()
            c.rotate(-turn, px, py)
            fill.shader = null
            fill.color = if (behind) 0xFF9C8F78.toInt() else s.gold
            c.drawCircle(px + tall * 0.2f, py + 2 * d, 7.5f * d, fill)
            text.textSize = 10 * d
            text.color = 0xFFFFFFFF.toInt()
            c.drawText((i + 1).toString(), px + tall * 0.2f, py + 5.5f * d, text)
            c.restore()
        }
    }

    private fun drawCaches(c: Canvas, s: Scene, mx0: Double, mx1: Double, my0: Double, my1: Double, t: Long) {
        val tiles = 1 shl Caches.Z
        // Caches show from street level only; farther out they would be a rash of dots.
        if (ax / tiles < 60 * density) return
        val list = Caches.inBox(floor(mx0 * tiles).toInt(), floor(my0 * tiles).toInt(), floor(mx1 * tiles).toInt(), floor(my1 * tiles).toInt(), s.week)
        val me = s.fix
        for (cache in list) {
            if (cache.key in s.opened) continue
            val revealed = Grid.cell(cache.lat, cache.lon) in fog
            val told = cache.key == s.rumor || cache.key == s.compass
            val near = me != null && me.accuracy < 200 && Grid.distance(me.lat, me.lon, cache.lat, cache.lon) <= s.senseM
            if (!revealed && !s.radar && !near && !told) continue
            val x = sx(cache.lon)
            val y = sy(cache.lat)
            val color = s.rarityColors[cache.rarity.ordinal]
            val phase = ((t + cache.key.hashCode()) % 1600) / 1600.0
            val pulse = (0.5 + 0.5 * sin(phase * 2 * PI)).toFloat()
            if (revealed || told) {
                drawGem(c, x, y, color, Math.floorMod(t + cache.key.hashCode(), 3000L) / 3000f, cache.rarity, sprite("chest_${cache.rarity.ordinal}"))
                hits += Pick.OfCache(cache, false) to floatArrayOf(x, y)
            } else if (!near) {
                // The stone shows where a chest lies in the mist, not what it holds.
                drawGem(c, x, y, UNKNOWN, Math.floorMod(t + cache.key.hashCode(), 3000L) / 3000f, Rarity.COMMON, sprite("chest_unknown"))
                hits += Pick.OfCache(cache, true) to floatArrayOf(x, y)
            } else {
                // Felt, not seen: a shimmer with a question mark, the stone or no stone.
                val r = (14 + 6 * pulse) * density
                glow.shader = RadialGradient(x, y, r * 1.6f, intArrayOf(withAlpha(color, 150), withAlpha(color, 0)), null, Shader.TileMode.CLAMP)
                c.drawCircle(x, y, r * 1.6f, glow)
                glow.shader = null
                text.color = 0xFFFFFFFF.toInt()
                text.textSize = 15 * density
                text.setShadowLayer(4 * density, 0f, 0f, 0x99000000.toInt())
                c.save()
                c.rotate(-turn, x, y)
                c.drawText("?", x, y + 5 * density, text)
                c.restore()
                text.clearShadowLayer()
                hits += Pick.OfCache(cache, true) to floatArrayOf(x, y)
            }
        }
    }

    private fun drawGem(c: Canvas, x: Float, y: Float, color: Int, pulse: Float, rarity: Rarity, art: Bitmap? = null) {
        val d = density
        val size = (10 + rarity.ordinal * 1.5f) * d
        // A halo in the chest's rarity, breathing: [pulse] runs 0..1 and starts over, so the light swells and
        // ebbs on a cosine instead of following it, which flared up and then snapped back dim (#65).
        val breath = (0.5 - 0.5 * kotlin.math.cos(pulse * 2 * PI)).toFloat()
        glow.shader = RadialGradient(x, y, size * 3f, intArrayOf(withAlpha(color, (110 + 90 * breath).toInt()), withAlpha(color, 0)), null, Shader.TileMode.CLAMP)
        c.drawCircle(x, y, size * 3f, glow)
        glow.shader = null
        // The painted chest, standing up on a turned map.
        if (art != null) {
            drawSprite(c, art, x, y, size * 2.6f, centred = true)
            if (rarity.ordinal >= 2) motes(c, x, y, size, pulse)
            return
        }
        // A wooden chest bound in bands of its rarity, with a gold lock.
        val body = RectF(x - size, y - size * 0.3f, x + size, y + size * 0.8f)
        val lid = RectF(x - size, y - size * 0.95f, x + size, y - size * 0.15f)
        fill.shader = null
        fill.color = 0x66000000
        c.drawRoundRect(RectF(body.left + 1.5f * d, body.top + 2.5f * d, body.right + 1.5f * d, body.bottom + 3f * d), 3 * d, 3 * d, fill)
        fill.color = 0xFF6E4320.toInt()
        c.drawRoundRect(body, 2.5f * d, 2.5f * d, fill)
        fill.color = 0xFF8C5A2E.toInt()
        c.drawRoundRect(lid, size * 0.5f, size * 0.5f, fill)
        fill.color = color
        val band = size * 0.22f
        for (bx in floatArrayOf(x - size * 0.62f, x + size * 0.62f - band)) {
            c.drawRect(bx, lid.top + 1.5f * d, bx + band, body.bottom, fill)
        }
        c.drawRect(body.left, body.top, body.right, body.top + band * 0.8f, fill)
        stroke.pathEffect = null
        stroke.strokeWidth = 1.3f * d
        stroke.color = 0xFF3A2410.toInt()
        stroke.alpha = 255
        c.drawRoundRect(body, 2.5f * d, 2.5f * d, stroke)
        c.drawRoundRect(lid, size * 0.5f, size * 0.5f, stroke)
        fill.color = 0xFFF2C14E.toInt()
        c.drawRoundRect(RectF(x - size * 0.2f, y - size * 0.32f, x + size * 0.2f, y + size * 0.2f), 2 * d, 2 * d, fill)
        fill.color = 0xFF3A2410.toInt()
        c.drawCircle(x, y - size * 0.08f, size * 0.07f, fill)
        if (rarity.ordinal >= 2) motes(c, x, y, size, pulse)
    }

    /** Epic and legendary chests throw off motes of light. */
    private fun motes(c: Canvas, x: Float, y: Float, size: Float, pulse: Float) {
        fill.shader = null
        fill.color = 0xFFFFF3C4.toInt()
        // Whole turns only (a figure of eight), so the motes don't jump when the pulse starts over.
        for (i in 0 until 3) {
            val a = (pulse + i / 3f) * 2 * PI
            c.drawCircle(x + (size * 1.4f * kotlin.math.cos(a)).toFloat(), y - size * 0.4f + (size * 0.9f * sin(a * 2)).toFloat(), 1.6f * density, fill)
        }
    }

    /** The day's shrines; once one is reached or set out for, the others fade. */
    private fun drawShrines(c: Canvas, s: Scene, t: Long) {
        for (sh in s.shrines) {
            val color = when {
                s.shrineChosen == sh.kind && s.shrineReached -> s.accent
                s.shrineChosen != null && s.shrineChosen != sh.kind -> 0xFF9C9488.toInt()
                else -> shrineColor(sh.kind)
            }
            val faded = (s.shrineChosen != null && s.shrineChosen != sh.kind) || (s.shrineReached && s.shrineChosen == null)
            drawShrine(c, sh, color, if (faded) 0.45f else 1f, t)
        }
    }

    private fun drawShrine(c: Canvas, sh: Shrine, color: Int, opacity: Float, t: Long) {
        val x = sx(sh.lon)
        val y = sy(sh.lat)
        val d = density
        // The canvas turns with the map; the light rises up the screen like the sprite stands (#61).
        c.save()
        c.rotate(-turn, x, y)
        c.saveLayerAlpha(x - 70 * d, y - 100 * d, x + 70 * d, y + 40 * d, (opacity * 255).toInt())
        // Hit where the shrine stands on the screen: 16 dp above its foot, turned into the canvas.
        val rad = Math.toRadians(turn.toDouble())
        val hit = floatArrayOf(x - (16 * d * sin(rad)).toFloat(), y - (16 * d * kotlin.math.cos(rad)).toFloat())
        // Runic rings ripple out from the shrine.
        for (i in 0 until 3) {
            val p = (((t / 2400.0) + i / 3.0) % 1.0).toFloat()
            stroke.pathEffect = android.graphics.DashPathEffect(floatArrayOf(6 * d, 4 * d), p * 40 * d)
            stroke.strokeWidth = 2.2f * d
            stroke.color = color
            stroke.alpha = ((1 - p) * 220).toInt()
            c.drawOval(RectF(x - (12 + p * 50) * d, y - (6 + p * 25) * d, x + (12 + p * 50) * d, y + (6 + p * 25) * d), stroke)
        }
        stroke.pathEffect = null
        // A pillar of light rising into the sky.
        glow.shader = android.graphics.LinearGradient(x, y - 90 * d, x, y, withAlpha(color, 0), withAlpha(color, 170), Shader.TileMode.CLAMP)
        c.drawRect(x - 5 * d, y - 90 * d, x + 5 * d, y, glow)
        glow.shader = RadialGradient(x, y - 14 * d, 34 * d, intArrayOf(withAlpha(color, 190), withAlpha(color, 0)), null, Shader.TileMode.CLAMP)
        c.drawCircle(x, y - 14 * d, 34 * d, glow)
        glow.shader = null
        // The painted shrine on its stone, bobbing a little; greyed when another was chosen.
        val art = sprite("shrine_${sh.kind.name}")
        if (art != null) {
            val bob = (sin(t / 500.0) * 1.5 * d).toFloat()
            spritePaint.colorFilter = if (color == 0xFF9C9488.toInt()) android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix().apply { setSaturation(0f) }) else null
            drawSprite(c, art, x, y + 4 * d + bob, 44 * d, upright = true)
            spritePaint.colorFilter = null
            c.restore()
            c.restore()
            hits += Pick.OfShrine(sh.kind) to hit
            return
        }
        // Stone plinth.
        fill.shader = null
        fill.color = 0xFF6B6259.toInt()
        c.drawRoundRect(RectF(x - 10 * d, y - 3 * d, x + 10 * d, y + 4 * d), 2 * d, 2 * d, fill)
        // The floating crystal.
        val bob = (sin(t / 500.0) * 2.5 * d).toFloat()
        path.reset()
        path.moveTo(x, y - 34 * d + bob)
        path.lineTo(x + 8 * d, y - 18 * d + bob)
        path.lineTo(x, y - 6 * d + bob)
        path.lineTo(x - 8 * d, y - 18 * d + bob)
        path.close()
        fill.color = color
        c.drawPath(path, fill)
        fill.color = 0xAAFFFFFF.toInt()
        path.reset()
        path.moveTo(x, y - 34 * d + bob)
        path.lineTo(x + 3 * d, y - 18 * d + bob)
        path.lineTo(x, y - 6 * d + bob)
        path.close()
        c.drawPath(path, fill)
        stroke.strokeWidth = 1.2f * d
        stroke.color = 0xFFFFFFFF.toInt()
        stroke.alpha = 200
        path.reset()
        path.moveTo(x, y - 34 * d + bob)
        path.lineTo(x + 8 * d, y - 18 * d + bob)
        path.lineTo(x, y - 6 * d + bob)
        path.lineTo(x - 8 * d, y - 18 * d + bob)
        path.close()
        c.drawPath(path, stroke)
        c.restore()
        c.restore()
        hits += Pick.OfShrine(sh.kind) to hit
    }

    private fun drawWalker(c: Canvas, s: Scene) {
        val f = s.fix ?: return
        if (f.time == 0L) return
        val x = sx(f.lon)
        val y = sy(f.lat)
        val d = density
        val metersPx = (ax / Grid.N / Grid.cellMeters(f.lat)).toFloat()
        if (f.accuracy in 15f..2000f) {
            fill.shader = null
            fill.color = withAlpha(s.accent, 34)
            c.drawCircle(x, y, f.accuracy * metersPx, fill)
        }
        f.bearing?.let { b ->
            glow.shader = RadialGradient(x, y, 34 * d, intArrayOf(withAlpha(s.accent, 140), withAlpha(s.accent, 0)), null, Shader.TileMode.CLAMP)
            c.save()
            c.rotate(b, x, y)
            path.reset()
            path.moveTo(x, y)
            path.lineTo(x - 18 * d, y - 32 * d)
            path.quadTo(x, y - 40 * d, x + 18 * d, y - 32 * d)
            path.close()
            c.drawPath(path, glow)
            c.restore()
            glow.shader = null
        }
        // A companion walks in the walker's place, centred on the spot like the token, facing the way it goes (#41).
        val pal = s.companion.takeIf { it != app.fogwalk.domain.Companions.TOKEN }?.let { sprite("companion_$it") }
        if (pal != null) {
            val tall = 50 * d
            c.save()
            c.rotate(-turn, x, y)
            fill.shader = null
            fill.color = 0x44000000
            c.drawOval(RectF(x - 11 * d, y + tall / 2 - 3.5f * d, x + 11 * d, y + tall / 2 + 3.5f * d), fill)
            c.restore()
            // Heading left on the screen, it turns to face left.
            val heading = ((f.bearing ?: 90f) + turn + 360f) % 360f
            drawSprite(c, pal, x, y, tall, flip = heading > 180f, centred = true)
            return
        }
        // The traveller: a gilt token with an emerald heart.
        fill.shader = null
        fill.color = 0x50000000
        c.drawCircle(x, y + 2f * d, 12 * d, fill)
        fill.color = s.gold
        c.drawCircle(x, y, 11.5f * d, fill)
        fill.color = 0xFFFFF3D0.toInt()
        c.drawCircle(x, y, 9 * d, fill)
        fill.color = s.accent
        c.drawCircle(x, y, 6.5f * d, fill)
    }

    /**
     * [b] standing upright on the screen, [height] px tall, mirrored if [flip]: its base at ([x], [y]), or
     * its middle there when [centred]. [upright] when the canvas is already turned back to the screen.
     */
    private fun drawSprite(c: Canvas, b: Bitmap, x: Float, y: Float, height: Float, flip: Boolean = false, centred: Boolean = false, upright: Boolean = false) {
        val width = height * b.width / b.height
        c.save()
        // The canvas turns with the map; the figure turns back to stand up.
        if (!upright) c.rotate(-turn, x, y)
        if (flip) c.scale(-1f, 1f, x, y)
        val bottom = if (centred) y + height / 2 else y
        spriteDst.set(x - width / 2, bottom - height, x + width / 2, bottom)
        c.drawBitmap(b, null, spriteDst, spritePaint)
        c.restore()
    }

    /** Monuments raised on lands (#50), where each was set (#78) or at its land's heart, grander with their level, with the level beneath. */
    private fun drawMonuments(c: Canvas, s: Scene, mx0: Double, mx1: Double, my0: Double, my1: Double) {
        if (s.monuments.isEmpty()) return
        val n = 1 shl Grid.SECTOR_Z
        val sidePx = (ax / n).toFloat()
        val d = density
        // Too far out the lands are specks; a monument would only clutter.
        if (sidePx < 36 * d) return
        for ((sector, level) in s.monuments) {
            val (lat, lon) = app.fogwalk.domain.Monuments.spot(sector, s.sites[sector])
            val gx = Grid.mx(lon)
            val gy = Grid.my(lat)
            if (gx < mx0 - 0.5 / n || gx > mx1 + 0.5 / n || gy < my0 - 0.5 / n || gy > my1 + 0.5 / n) continue
            val x = (ax * gx + bx).toFloat()
            val y = (ay * gy + by).toFloat()
            val tier = app.fogwalk.domain.Monuments.tier(level)
            // In the stone the walker chose (#109), each painted on its own.
            val b = sprite(Sprites.monument(s.stone, tier)) ?: sprite("monument_$tier") ?: continue
            val height = min(sidePx * 0.6f, (34 + tier * 8) * d)
            fill.shader = null
            fill.color = 0x40000000
            c.drawOval(RectF(x - height * 0.3f, y - height * 0.06f, x + height * 0.3f, y + height * 0.06f), fill)
            drawSprite(c, b, x, y, height)
            c.save()
            c.rotate(-turn, x, y)
            text.textSize = 11 * d
            val label = level.toString()
            val bw = max(18 * d, text.measureText(label) + 10 * d)
            fill.color = s.gold
            c.drawRoundRect(RectF(x - bw / 2, y + 3 * d, x + bw / 2, y + 18 * d), 8 * d, 8 * d, fill)
            text.color = 0xFFFFFFFF.toInt()
            c.drawText(label, x, y + 14.5f * d, text)
            c.restore()
            hits += Pick.OfLand(sector) to floatArrayOf(x, y - height / 2)
        }
    }

    override fun onSingleTapConfirmed(e: MotionEvent, mapView: MapView): Boolean {
        val r = 30 * density
        // MapView already turns the finger back onto the turned canvas before overlays see it; turning it
        // once more threw taps off the chests and shrines on a turned map (#89).
        val ex = e.x
        val ey = e.y
        // Aiming a star, a tap anywhere chooses where it falls (#132).
        if (scene?.aiming == true) {
            val g = mapView.projection.fromPixels(e.x.toInt(), e.y.toInt())
            onAim(g.latitude, g.longitude)
            return true
        }
        val hit = hits.minByOrNull { (_, p) -> (p[0] - ex) * (p[0] - ex) + (p[1] - ey) * (p[1] - ey) }
            ?.takeIf { (_, p) -> (p[0] - ex) * (p[0] - ex) + (p[1] - ey) * (p[1] - ey) <= r * r }
        fun far(p: FloatArray) = (p[0] - ex) * (p[0] - ex) + (p[1] - ey) * (p[1] - ey)
        val mark = markHits.minByOrNull { (_, p) -> far(p) }?.takeIf { (_, p) -> far(p) <= r * r && (hit == null || far(p) < far(hit.second)) }
        if (mark != null) {
            onMark(mark.first)
            return true
        }
        if (hit != null) {
            onPick(hit.first)
            return true
        }
        // Between markers a tap names the land beneath it; tapping the picked land again lets it go.
        if (!landsShown) {
            onPick(null)
            return false
        }
        val g = mapView.projection.fromPixels(e.x.toInt(), e.y.toInt())
        val land = Grid.sector(Grid.cell(g.latitude, g.longitude))
        onPick(if (scene?.picked == land) null else Pick.OfLand(land))
        return true
    }

    override fun onLongPress(e: MotionEvent, mapView: MapView): Boolean {
        val cb = onLongPress ?: return false
        if (scene?.aiming == true) return false
        val p = mapView.projection.fromPixels(e.x.toInt(), e.y.toInt())
        cb(p.latitude, p.longitude)
        return true
    }

    override fun onDetach(mapView: MapView?) {
        fogBitmap?.recycle()
        fogBitmap = null
        super.onDetach(mapView)
    }

    companion object {
        /** A chest of unknown worth: bands of weathered iron. */
        const val UNKNOWN = 0xFF8E8A84.toInt()
        const val AZURE = 0xFF7FB8FF.toInt()
        /** The colours of the walker's own marks, by [app.fogwalk.domain.Mark.color]. */
        val MARKS = intArrayOf(0xFFC8402E.toInt(), 0xFFE0A030.toInt(), 0xFF3E8E5A.toInt(), 0xFF3F7FBF.toInt(), 0xFF8658B0.toInt())

        fun shrineColor(kind: ShrineKind): Int = when (kind) {
            ShrineKind.GOLD -> 0xFFF0B83C.toInt()
            ShrineKind.GROVE -> 0xFF6CC27A.toInt()
            ShrineKind.AZURE -> AZURE
        }
    }

    private fun withAlpha(color: Int, a: Int) = (color and 0x00FFFFFF) or (a.coerceIn(0, 255) shl 24)

    private fun lighten(color: Int): Int {
        fun ch(s: Int) = (((color shr s) and 255) + (255 - ((color shr s) and 255)) * 0.3).toInt()
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }
}
