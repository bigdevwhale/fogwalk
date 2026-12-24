package app.fogwalk.ui.journal

import app.fogwalk.ui.components.frame
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.border
import app.fogwalk.ui.GameIcon
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Flare
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.fogwalk.R
import app.fogwalk.data.Units
import app.fogwalk.domain.Arms
import app.fogwalk.domain.Badge
import app.fogwalk.domain.Badges
import app.fogwalk.domain.Sectors
import app.fogwalk.domain.Streaks
import app.fogwalk.geo.Grid
import app.fogwalk.ui.GameData
import app.fogwalk.ui.Go
import app.fogwalk.ui.MapFocus
import app.fogwalk.ui.Tab
import app.fogwalk.ui.area
import app.fogwalk.ui.armIcon
import app.fogwalk.ui.badgeColor
import app.fogwalk.ui.badgeIcon
import app.fogwalk.ui.components.Bar
import app.fogwalk.ui.components.CelebrateDialog
import app.fogwalk.ui.components.SectionTitle
import app.fogwalk.ui.components.UCard
import app.fogwalk.ui.content
import app.fogwalk.ui.distance
import app.fogwalk.ui.locale
import app.fogwalk.container
import app.fogwalk.ui.share.Postcard
import app.fogwalk.ui.share.PostcardDialog
import app.fogwalk.ui.share.ShareButton
import app.fogwalk.ui.theme.U
import app.fogwalk.ui.theme.UType
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.sqrt

@Composable
fun JournalTab(data: GameData, go: Go, focus: MutableStateFlow<MapFocus?>) {
    val imperial = data.settings.units == Units.IMPERIAL
    val c = content()
    var sharing by remember { mutableStateOf(false) }
    if (sharing) PostcardDialog(Postcard.Progress, data) { sharing = false }
    var arms by remember { mutableStateOf(false) }
    var allLands by remember { mutableStateOf(false) }
    if (arms) ArmsSheet(data) { arms = false }
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 24.dp),
    ) {
        // The walker's title over the old atlas: rank, how much of the world is charted, the streak.
        app.fogwalk.ui.components.Banner(R.drawable.banner_chronicle, Modifier.padding(top = 8.dp), height = 176.dp) {
            Column(Modifier.align(Alignment.CenterStart).padding(start = 18.dp, end = 96.dp)) {
                val cream = Color(0xFFFFF6E0)
                Text(
                    c.rank(app.fogwalk.domain.Levels.rank(data.level)) + " · " + stringResource(R.string.level_n, data.level),
                    style = UType.Eyebrow.copy(color = cream.copy(alpha = 0.9f)),
                )
                Spacer(Modifier.height(4.dp))
                Text(area(data.areaM2, imperial), style = UType.Display.copy(color = cream, fontSize = 34.sp), maxLines = 1)
                Text(stringResource(R.string.world_share, worldShare(data.areaM2)), style = UType.Small.copy(color = cream.copy(alpha = 0.85f)))
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GameIcon(Icons.Rounded.LocalFireDepartment, null, Modifier.size(18.dp), tint = if (data.streak.todayDone) U.c.flame else U.c.faint)
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.journal_streak, data.streak.current, data.streak.best), style = UType.Strong.copy(color = cream, fontSize = 14.sp))
                }
            }
            // Light discs under the buttons, so they show on the painting.
            Row(Modifier.align(Alignment.TopEnd).padding(8.dp).clip(CircleShape).background(U.c.surface.copy(alpha = 0.85f))) {
                ShareButton { sharing = true }
                IconButton(onClick = { go.settings() }) { GameIcon(Icons.Rounded.Settings, stringResource(R.string.settings), tint = U.c.muted) }
            }
        }

        Spacer(Modifier.height(12.dp))
        Figures(data, imperial)

        // The three books: deeds, relics and arms, each a door of its own.
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Door(R.drawable.ui_trophy, stringResource(R.string.door_deeds), data.badges.size, Badges.all.size, Modifier.weight(1f)) { go.deeds() }
            Door(R.drawable.ui_cabinet, stringResource(R.string.door_relics), data.relics.size, app.fogwalk.domain.Relics.all.size, Modifier.weight(1f)) { go.relics() }
            Door(R.drawable.ui_castle, stringResource(R.string.door_arms), data.arms.size, Arms.COUNT, Modifier.weight(1f)) { arms = true }
        }

        SectionTitle(stringResource(R.string.activity))
        UCard { Heatmap(data) }

        SectionTitle(stringResource(R.string.sectors))
        val sectors = data.sectors.first.indices.sortedByDescending { data.sectors.second[it] }.take(if (allLands) 12 else 3)
        if (sectors.isEmpty()) {
            Text(stringResource(R.string.sectors_empty), style = UType.Muted, modifier = Modifier.padding(horizontal = 4.dp))
        } else UCard {
            sectors.forEachIndexed { n, i ->
                val key = data.sectors.first[i]
                val share = data.sectors.second[i].toDouble() / Grid.SECTOR_CELLS
                Column(
                    Modifier.fillMaxWidth().clip(U.RSm).clickable {
                        focus.value = MapFocus(Grid.centerLat(key, Grid.SECTOR_Z), Grid.centerLon(key, Grid.SECTOR_Z), 14.6)
                        go.tab(Tab.MAP)
                    }.padding(vertical = 8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val arm = Arms.of(key)
                        GameIcon(armIcon(arm), c.armName(arm), Modifier.size(16.dp), tint = if (share >= Sectors.CHARTED) U.c.accent else U.c.faint)
                        Spacer(Modifier.width(8.dp))
                        Text(c.sectorName(key), style = UType.Strong.copy(fontSize = 15.sp), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(percent(share), style = UType.Strong.copy(fontSize = 14.sp, color = if (share >= Sectors.CHARTED) U.c.accent else U.c.muted))
                    }
                    Spacer(Modifier.height(6.dp))
                    SectorBar(share)
                }
                if (n < sectors.size - 1) Spacer(Modifier.height(2.dp))
            }
            if (data.sectors.first.size > 3) Text(
                stringResource(if (allLands) R.string.lands_fewer else R.string.lands_all, data.sectors.first.size), style = UType.Button.copy(color = U.c.accent),
                modifier = Modifier.fillMaxWidth().clip(U.RSm).clickable { allLands = !allLands }.padding(top = 10.dp, bottom = 2.dp),
            )
        }

        val walks = remember(data.walks) { journeys(data.walks) }
        if (walks.isNotEmpty()) {
            SectionTitle(stringResource(R.string.recent_walks))
            UCard(padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                walks.take(3).forEachIndexed { i, w ->
                    Box(Modifier.fillMaxWidth().clip(U.RSm).clickable { go.walk(w.id) }.padding(vertical = 8.dp)) { WalkRow(w, data, imperial) }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(U.c.line))
                }
                Text(
                    stringResource(R.string.walks_all, walks.size), style = UType.Button.copy(color = U.c.accent),
                    modifier = Modifier.fillMaxWidth().clip(U.RSm).clickable { go.walks() }.padding(vertical = 12.dp, horizontal = 4.dp),
                )
            }
        }
    }
}

/** The walker's figures, all time or today, in one card: a switch instead of two cards saying nearly the same. */
@Composable
private fun Figures(data: GameData, imperial: Boolean) {
    var today by remember { mutableStateOf(false) }
    val dao = androidx.compose.ui.platform.LocalContext.current.container.db.dao()
    val day = data.todayRow
    val lands by androidx.compose.runtime.produceState(0, data.today, day.cells) {
        val since = java.time.LocalDate.ofEpochDay(data.today).atStartOfDay(data.zone).toInstant().toEpochMilli()
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            dao.cellsSince(since).mapTo(HashSet()) { Grid.sector(it) }.size
        }
    }
    UCard {
        Row(Modifier.clip(CircleShape).background(U.c.surface2).padding(3.dp)) {
            listOf(false to R.string.figures_all, true to R.string.journal_today).forEach { (t, label) ->
                Text(
                    stringResource(label), style = UType.Strong.copy(fontSize = 13.sp, color = if (today == t) Color.White else U.c.muted),
                    modifier = Modifier.clip(CircleShape).background(if (today == t) U.c.accent else Color.Transparent)
                        .clickable { today = t }.padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth()) {
            if (today) {
                Stat(Icons.AutoMirrored.Rounded.DirectionsWalk, distance(day.meters, imperial), stringResource(R.string.stat_walked), U.c.sage, Modifier.weight(1f))
                Stat(Icons.Rounded.GridView, "%,d".format(day.cells), stringResource(R.string.stat_cells), U.c.sky, Modifier.weight(1f))
                Stat(Icons.Rounded.Inventory2, day.caches.toString(), stringResource(R.string.stat_caches), U.c.gold, Modifier.weight(1f))
                Stat(Icons.Rounded.Explore, lands.toString(), stringResource(R.string.stat_sectors), U.c.accent, Modifier.weight(1f))
            } else {
                Stat(Icons.AutoMirrored.Rounded.DirectionsWalk, distance(data.facts.km * 1000, imperial), stringResource(R.string.stat_walked), U.c.sage, Modifier.weight(1f))
                Stat(Icons.Rounded.GridView, "%,d".format(data.cells), stringResource(R.string.stat_cells), U.c.sky, Modifier.weight(1f))
                Stat(Icons.Rounded.Inventory2, data.facts.caches.toString(), stringResource(R.string.stat_caches), U.c.gold, Modifier.weight(1f))
                Stat(Icons.Rounded.Flare, data.facts.beacons.toString(), stringResource(R.string.stat_beacons), U.c.rose, Modifier.weight(1f))
            }
        }
    }
}

/** A way into one of the walker's books, with its picture and how much of it is filled. */
@Composable
private fun Door(@androidx.annotation.DrawableRes art: Int, title: String, have: Int, of: Int, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.frame().clickable(onClick = onClick).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        app.fogwalk.ui.ArtImage(art, Modifier.size(54.dp))
        Spacer(Modifier.height(6.dp))
        Text(title, style = UType.Strong.copy(fontSize = 14.sp), maxLines = 1)
        Text("$have / $of", style = UType.Small)
        Spacer(Modifier.height(6.dp))
        Bar(have.toFloat() / of.coerceAtLeast(1), Modifier.height(5.dp))
    }
}

/** The arms of every land, in a sheet of their own. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun ArmsSheet(data: GameData, onClose: () -> Unit) {
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onClose, containerColor = U.c.bg,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
            Text(stringResource(R.string.arms_title, data.arms.size, Arms.COUNT), style = UType.Title.copy(fontSize = 22.sp))
            Spacer(Modifier.height(12.dp))
            ArmsCard(data)
        }
    }
}

/** "0.000012 %": the share of the Earth's surface explored, with enough digits to show something. */
internal fun worldShare(m2: Double): String {
    val p = m2 / 1_000_000 / Grid.EARTH_KM2 * 100
    if (p <= 0) return "0"
    var digits = 2
    while (digits < 12 && p * Math.pow(10.0, digits.toDouble()) < 10) digits++
    return String.format(java.util.Locale.ROOT, "%.${digits}f", p)
}

private fun percent(share: Double): String = if (share < 0.01) "<1%" else "${app.fogwalk.domain.percentUp(share, app.fogwalk.domain.landMarks)}%"

@Composable
private fun Stat(icon: ImageVector, value: String, label: String, color: Color, modifier: Modifier) {
    Column(modifier) {
        GameIcon(icon, null, Modifier.size(18.dp), tint = color)
        Spacer(Modifier.height(4.dp))
        Text(value, style = UType.Number.copy(fontSize = 18.sp), maxLines = 1)
        Text(label, style = UType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A sector's progress with ticks at each milestone. */
@Composable
private fun SectorBar(share: Double) {
    val track = U.c.accentSoft
    val fill = U.c.accent
    val tick = U.c.gold
    val max = 0.5
    Canvas(Modifier.fillMaxWidth().height(8.dp)) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = r)
        drawRoundRect(fill, size = Size(size.width * (share / max).coerceIn(0.02, 1.0).toFloat(), size.height), cornerRadius = r)
        Sectors.milestones.forEach { (at, _, _) ->
            val x = (size.width * at / max).toFloat()
            drawCircle(if (share >= at) Color.White else tick, size.height * 0.28f, Offset(x, size.height / 2))
        }
    }
}

/** Sixteen weeks of new ground, a square per day, darker for more; palest for a day walked on known ground only. */
@Composable
private fun Heatmap(data: GameData) {
    val weeks = 16
    val byDay = remember(data.days) { data.days.filter { Streaks.walked(it) }.associate { it.day to it.cells } }
    val max = (byDay.values.maxOrNull() ?: 0).coerceAtLeast(1)
    val monday = data.today - Math.floorMod(data.today + 3, 7L)
    val first = monday - (weeks - 1) * 7
    val empty = U.c.surface2
    val color = U.c.accent
    val todayRing = U.c.ink
    Canvas(Modifier.fillMaxWidth().aspectRatio(weeks / 7f)) {
        val cell = size.width / weeks
        val gap = cell * 0.16f
        for (w in 0 until weeks) for (d in 0 until 7) {
            val day = first + w * 7 + d
            if (day > data.today) continue
            val v = byDay[day]
            val k = if (v == null) 0f else (0.25f + 0.75f * sqrt(v.toFloat() / max))
            val tl = Offset(w * cell + gap / 2, d * cell + gap / 2)
            val sz = Size(cell - gap, cell - gap)
            drawRoundRect(if (v == null) empty else color.copy(alpha = k), tl, sz, CornerRadius(cell * 0.2f))
            if (day == data.today) drawRoundRect(todayRing, tl, sz, CornerRadius(cell * 0.2f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5f))
        }
    }
    Spacer(Modifier.height(8.dp))
    Text(
        stringResource(R.string.activity_note, byDay.size),
        style = UType.Small,
    )
}

/** Every charge of the arms, lit once a charted land raises its banner. */
@Composable
private fun ArmsCard(data: GameData) {
    val c = content()
    UCard {
        (0 until Arms.COUNT).chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { arm ->
                    val raised = arm in data.arms
                    Column(
                        Modifier.weight(1f).clip(U.RSm).background(if (raised) U.c.accentSoft else U.c.surface2).padding(vertical = 8.dp, horizontal = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        GameIcon(armIcon(arm), null, Modifier.size(22.dp), tint = if (raised) U.c.accent else U.c.faint.copy(alpha = 0.5f))
                        Spacer(Modifier.height(4.dp))
                        Text(
                            c.armName(arm), style = UType.Small.copy(fontSize = 11.sp, color = if (raised) U.c.ink else U.c.faint, textAlign = TextAlign.Center),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.arms_intro, Arms.COINS), style = UType.Muted)
    }
}

/** The deeds closest to done, and the way into the full book. */
@Composable
private fun DeedsSummary(data: GameData, go: Go) {
    val c = content()
    val done = data.badges.map { it.id }.toSet()
    // The next rung of each ladder, nearest first.
    val next = Badges.groups.mapNotNull { g -> Badges.all.firstOrNull { it.group == g.id && it.id !in done } }
        .sortedByDescending { it.share(data.facts) }.take(4)
    UCard(onClick = { go.deeds() }) {
        Text(stringResource(R.string.deeds_next), style = UType.Eyebrow)
        next.forEach { b ->
            val (color, soft) = badgeColor(b)
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(soft), contentAlignment = Alignment.Center) {
                    GameIcon(badgeIcon(b), null, Modifier.size(20.dp), tint = color)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(c.badgeTitle(b.id), style = UType.Strong.copy(fontSize = 15.sp))
                    Text(c.badgeText(b, app.fogwalk.ui.imperialUnits()), style = UType.Muted)
                    Spacer(Modifier.height(5.dp))
                    Bar(b.share(data.facts).toFloat(), Modifier.height(6.dp), color = color, track = soft)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(stringResource(R.string.deeds_open), style = UType.Button.copy(color = U.c.accent))
    }
}
