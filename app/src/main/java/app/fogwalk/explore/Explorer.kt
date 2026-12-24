package app.fogwalk.explore

import app.fogwalk.data.Cell
import app.fogwalk.data.Day
import app.fogwalk.data.Entry
import app.fogwalk.data.Find
import app.fogwalk.data.FogDatabase
import app.fogwalk.data.SettingsStore
import app.fogwalk.data.Walk
import app.fogwalk.data.Waypoint
import app.fogwalk.domain.Altars
import app.fogwalk.domain.Arms
import app.fogwalk.domain.Beacons
import app.fogwalk.domain.Bonds
import app.fogwalk.domain.Cache
import app.fogwalk.domain.Caches
import app.fogwalk.domain.FogStore
import app.fogwalk.domain.Gear
import app.fogwalk.domain.Hook
import app.fogwalk.domain.Oath
import app.fogwalk.domain.Oaths
import app.fogwalk.domain.Race
import app.fogwalk.domain.Races
import app.fogwalk.domain.Rumors
import app.fogwalk.domain.TreasureMap
import app.fogwalk.domain.Treasures
import app.fogwalk.domain.pickRelic
import app.fogwalk.domain.Levels
import app.fogwalk.domain.Monuments
import app.fogwalk.domain.Rarity
import app.fogwalk.domain.Relics
import app.fogwalk.domain.Sectors
import app.fogwalk.domain.Shop
import app.fogwalk.domain.Skew
import app.fogwalk.domain.Shrine
import app.fogwalk.domain.ShrineDay
import app.fogwalk.domain.ShrineKind
import app.fogwalk.domain.Streaks
import app.fogwalk.domain.Wallet
import app.fogwalk.domain.Expedition
import app.fogwalk.domain.Expeditions
import app.fogwalk.domain.Shards
import app.fogwalk.domain.WeekEvent
import app.fogwalk.domain.WeekEvents
import app.fogwalk.domain.Workshop
import app.fogwalk.geo.Grid
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import androidx.room.withTransaction
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** Where the dot goes while there's no good GPS fix to walk on. */
object Dot {
    /** A newer fix this much older than the shown one replaces it whatever its accuracy, ms. */
    const val STALE_MS = 15_000L

    /** True if [new] should move the dot from [shown]: it's no worse, or lands inside the shown circle, or that one is stale. */
    fun moves(shown: Fix?, new: Fix): Boolean {
        if (shown == null || shown.time <= 0 || shown.simulated) return true
        if (new.time - shown.time > STALE_MS) return true
        if (new.accuracy <= shown.accuracy) return true
        return app.fogwalk.geo.Grid.distance(shown.lat, shown.lon, new.lat, new.lon) <= shown.accuracy
    }
}

/** When a walk goes on and when the next one begins. */
object Journey {
    /** A pause this long ends a walk. */
    const val GAP_MS = 20 * 60_000L

    /**
     * True if a fix at [at] belongs to the walk that ended at [end]. A fix a little older than the walk's end still
     * does: the phone sets its clock back by a second now and then. One far older means the end was stamped by a
     * clock that ran ahead, and nothing more is written into such a walk.
     */
    fun goesOn(end: Long, at: Long): Boolean = at - end <= GAP_MS && end - at <= Skew.SLACK_MS
}

/** A position from GPS (or the debug walker). */
data class Fix(
    val lat: Double,
    val lon: Double,
    val accuracy: Float,
    val time: Long,
    val bearing: Float? = null,
    /** From the debug walker: skips the vehicle check. */
    val simulated: Boolean = false,
    /** False for network (cell and Wi-Fi) positions, which are shown but never walked on. */
    val gps: Boolean = true,
    /** Ground speed from the satellites, m/s, when the phone reports it. */
    val speed: Float? = null,
)

/** What the map shows live: where the walker is and how the current walk goes. */
data class Live(
    val fix: Fix? = null,
    val walk: Walk? = null,
    /** Points of the current walk, for the trail on the map. */
    val trail: List<Pair<Double, Double>> = emptyList(),
    /** True while the last fixes looked like a car or a train: nothing is revealed then. */
    val tooFast: Boolean = false,
    /**
     * True while only coarse fixes come (network, or GPS worse than [Track.MAX_ACCURACY]) and the satellites
     * have been silent a while: the dot still moves, but nothing is walked on (#82).
     */
    val weak: Boolean = false,
)

sealed interface GameEvent {
    data class Opened(val find: Find) : GameEvent
    data class NewSector(val sector: Long) : GameEvent
    data class Milestone(val sector: Long, val share: Double, val coins: Int) : GameEvent
    /** A shrine of [kind] reached; [gift] is the grove's, see [Beacons.gift]. */
    data class Beacon(val kind: ShrineKind, val gift: Int = -1) : GameEvent
    /** The altars' ring closed and [cells] came clear of the mist. */
    data class RingClosed(val cells: Int) : GameEvent
    /** The walker came on foot to their monument on [sector] and earned [xp]. */
    data class Pilgrim(val sector: Long, val xp: Int) : GameEvent
    data class Near(val cache: Cache, val meters: Int) : GameEvent
    data object RaceStarted : GameEvent
    /** [margin] ms the walker beat the shadow by; negative when the shadow won. */
    data class RaceDone(val won: Boolean, val margin: Long) : GameEvent
    /** A chest held [item], a thing from the workshop, and it went into the bag. */
    data class Gift(val item: String) : GameEvent
    /** A falling star from the workshop cleared [cells] of mist. */
    data class StarFell(val cells: Int) : GameEvent
    /** Camp [index] (from 1) of an expedition of [of] reached, for [xp]; the last one shows its find instead. */
    data class Camp(val index: Int, val of: Int, val xp: Int) : GameEvent
    /** The expedition's days ran out before its goal was reached. */
    data object ExpeditionLost : GameEvent
}

/** How a purchase went. */
/** [LIMIT]: no more of it today. */
enum class Bought { OK, NO_GOLD, NO_FIX, NOTHING, BUSY, FAR, NO_SHARDS, LIMIT }

/**
 * Turns positions into explored ground. Fixes are processed one at a time on a single worker:
 * the line from the previous fix is filled in so a walk leaves a continuous corridor, then caches,
 * the beacon and sector milestones are checked, and everything is written to the database.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class Explorer(
    private val db: FogDatabase,
    private val settings: SettingsStore,
    val fog: FogStore,
    private val scope: CoroutineScope,
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
) {
    private val worker = Dispatchers.Default.limitedParallelism(1)

    /**
     * The day's row is read and written back around suspending database calls, during which the worker
     * runs others: steps from the pedometer wrote back a row read before a fix's metres landed, and the day
     * fell behind the walk (#101). Every change to it goes through [editDay], under this lock.
     */
    private val dayLock = Mutex()

    /** Changes [day]'s row as it stands now; [f] returning null leaves it be. */
    private suspend fun editDay(day: Long, f: (Day) -> Day?) = dayLock.withLock {
        val dao = db.dao()
        val row = dao.day(day) ?: Day(day)
        f(row)?.let { if (it != row) dao.upsertDay(it) }
    }

    /**
     * One fix, or one batch of steps, at a time, in the order they came. The worker alone doesn't see to that: it
     * runs others while one waits for the database. A fix could then find the walk already ended by a later one
     * and begin a new walk in the middle of the way, and steps wrote back a walk read before its last metres
     * (#152, #162). Everything that changes [walk] holds this.
     */
    private val turn = Mutex()
    private val ready = CompletableDeferred<Unit>()

    private val _live = MutableStateFlow(Live())
    val live: StateFlow<Live> = _live

    private val _events = MutableSharedFlow<GameEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<GameEvent> = _events

    private val track = Track()
    private var walk: Walk? = null
    /** The walk whose route already has its starting point. */
    private var routed = -1L
    private var opened = HashSet<String>()
    private var openedWeek = Long.MIN_VALUE
    private val ownedRelics = HashSet<String>()
    private val relicCopies = HashMap<String, Int>()
    private val raisedArms = HashSet<Int>()
    private val grantedSectors = HashSet<String>()
    private val nearNotified = HashSet<String>()
    private var lastSaved = 0L
    /** Metres walked with each companion since they were last written down. */
    private val pendingBond = HashMap<String, Double>()
    private var upkeepDay = Long.MIN_VALUE
    /** Monument levels by land, kept at hand for pilgrimages; refreshed when one is raised and each new day. */
    @Volatile
    private var monuments: Map<Long, Int> = emptyMap()
    @Volatile
    private var simulatingUntil = 0L
    /** Set when a race ends: the walk after it is a new one, so the raced stretch stands as a journey of its own. */
    private var splitWalk = false

    fun load() {
        scope.launch(worker) {
            val dao = db.dao()
            dao.cellIds().forEach { fog.add(it) }
            fog.changed()
            mendClock()
            walk = dao.lastWalk()
            // A walk still under way when the app was closed or killed keeps its line on the map (#162).
            walk?.takeIf { Journey.goesOn(it.end, System.currentTimeMillis()) }?.let { w ->
                val way = Races.clean(dao.waypoints(w.id), { it.lat }, { it.lon }, { it.at }).map { it.lat to it.lon }
                _live.update { it.copy(walk = w, trail = way.takeLast(4000)) }
            }
            dao.finds().forEach { if (it.relic.isNotEmpty()) found(it.relic) }
            val ledger = dao.ledger()
            monuments = Monuments.levels(ledger)
            ledger.forEach {
                if (it.ref.startsWith("sec:")) grantedSectors += it.ref
                if (it.ref.startsWith("arms:")) it.ref.substringAfter(':').toIntOrNull()?.let { a -> raisedArms += a }
            }
            // Lands charted before the arms were there raise their banners now.
            val now = System.currentTimeMillis()
            grantedSectors.filter { it.endsWith(":${(Sectors.CHARTED * 100).toInt()}") }
                .forEach { ref -> ref.split(":")[1].toLongOrNull()?.let { raiseArms(it, now) } }
            // So do the stars of copies found before stars were counted.
            grantSets(now)
            // And monuments raised before raising them gave experience (#85).
            Monuments.raised(ledger).forEach { (sector, level) -> dao.grant(Entry(Monuments.raiseRef(sector, level), now, 0, Monuments.raiseXp(level))) }
            val s = settings.now()
            if (s.lastLat != 0.0 || s.lastLon != 0.0) {
                _live.update { it.copy(fix = Fix(s.lastLat, s.lastLon, 9999f, 0)) }
            }
            ready.complete(Unit)
            upkeep(today())
            payOldDeeds()
        }
    }

    suspend fun awaitReady() = ready.await()

    fun submit(fix: Fix) {
        scope.launch(worker) {
            ready.await()
            turn.withLock { process(fix) }
        }
    }

    /** Daily chores: streak shields for missed days. */
    private suspend fun upkeep(today: Long) {
        if (upkeepDay == today) return
        upkeepDay = today
        monuments = Monuments.levels(db.dao().ledger())
        val s = settings.now()
        val days = db.dao().days()
        val cover = Streaks.toShield(days, s.shielded, s.shields, today)
        if (cover.isNotEmpty()) settings.update { it.copy(shields = it.shields - cover.size, shielded = it.shielded + cover) }
        // An expedition whose days ran out is over; the camps reached have paid already.
        val x = s.expedition
        if (x != null && x.until < today) {
            settings.update { if (it.expedition?.started == x.started) it.copy(expedition = null) else it }
            _events.tryEmit(GameEvent.ExpeditionLost)
        }
    }

    private fun today(): Long = LocalDate.now(zone()).toEpochDay()

    /**
     * Moves back what a satellite clock running ahead stamped before fixes took the phone's (see [Skew]):
     * the walk, its route, cells, finds and rewards, and the day rows that landed in the future fold into
     * the days they were walked.
     */
    private suspend fun mendClock() {
        val dao = db.dao()
        val now = System.currentTimeMillis()
        val limit = now + Skew.SLACK_MS
        val ahead = dao.waypointsAfter(limit).groupBy { it.walk }
        val shifts = dao.walks().filter { it.start > limit || it.end > limit }.mapNotNull { w ->
            val pts = ahead[w.id].orEmpty()
            val anchor = pts.maxOfOrNull { it.id }?.let { dao.firstAtAfter(it, limit) } ?: w.end
            Skew.shift(w.id, pts.map { it.at } + w.start + w.end, anchor, now)
        }
        val today = today()
        val future = dao.days().filter { it.day > today }
        if (shifts.isEmpty() && future.isEmpty()) return
        fun dayOf(t: Long) = Instant.ofEpochMilli(t).atZone(zone()).toLocalDate().toEpochDay()
        db.withTransaction {
            for (x in shifts) {
                dao.shiftCells(x.from, x.to, x.by)
                dao.shiftWaypoints(x.from, x.to, x.by)
                dao.shiftFinds(x.from, x.to, x.by)
                dao.shiftLedger(x.from, x.to, x.by)
                val w = dao.walks().firstOrNull { it.id == x.walk } ?: continue
                val move = { t: Long -> if (t in x.from..x.to) t - x.by else t }
                val start = move(w.start)
                dao.upsertWalk(w.copy(start = start, end = maxOf(start, move(w.end))))
            }
            for (d in future) {
                val x = shifts.firstOrNull { d.day in dayOf(it.from)..dayOf(it.to) }
                val start = LocalDate.ofEpochDay(d.day).atStartOfDay(zone()).toInstant().toEpochMilli()
                val into = x?.let { dayOf(maxOf(it.from, start) - it.by) }?.coerceAtMost(today) ?: today
                val row = dao.day(into) ?: Day(into)
                dao.deleteDay(d.day)
                dao.upsertDay(
                    row.copy(
                        cells = row.cells + d.cells, meters = row.meters + d.meters, caches = row.caches + d.caches,
                        rare = row.rare + d.rare, beacon = row.beacon || d.beacon, night = row.night + d.night,
                        dawn = row.dawn + d.dawn, steps = row.steps + d.steps,
                    )
                )
            }
        }
    }

    private suspend fun process(f: Fix) {
        // While the debug walker runs, real GPS would drag the walker back home.
        if (!f.simulated && System.currentTimeMillis() < simulatingUntil) return
        val prev = _live.value.fix
        // Out-of-order fixes are dropped; a shown one stamped in the future would otherwise hold back every fix after it.
        if (prev != null && prev.time > 0 && f.time <= prev.time && prev.time <= System.currentTimeMillis() + Skew.SLACK_MS && !f.simulated) return
        // The shrine needs only a rough idea of where the day begins; a cell tower's guess indoors will do.
        if (f.accuracy <= BEACON_ACCURACY) ensureBeacon(f)
        val step = track.add(f)
        if (step == null) {
            // Not walkable; still worth a dot on the map while satellites are silent, but only a fix no
            // worse than the one shown, so a poor GPS and the cell towers don't toss the dot about (#35).
            if (!track.hasGps(f.time)) _live.update { (if (Dot.moves(it.fix, f)) it.copy(fix = f) else it).copy(weak = true) }
            return
        }
        _live.update { it.copy(fix = f.copy(lat = step.lat, lon = step.lon), tooFast = step.fast, weak = false) }
        if (step.fast) return

        val local = Instant.ofEpochMilli(f.time).atZone(zone())
        val day = local.toLocalDate().toEpochDay()
        upkeep(day)
        val s = settings.now()
        val radius = Bonds.revealM(s, local.hour) * (if (s.lanternUntil > f.time) Shop.LANTERN_FACTOR else 1.0) *
            (if (WeekEvents.on(day) == WeekEvent.CLEAR_SKY) WeekEvents.CLEAR_FACTOR else 1.0) *
            // New Year's Eve: the mist parts wider all day.
            if (day == app.fogwalk.domain.Holiday.NIGHT) app.fogwalk.domain.Holiday.NIGHT_FACTOR else 1.0

        // The way from the last committed point, filled in so a walk leaves a continuous corridor.
        val points = ArrayList<Pair<Double, Double>>()
        val from = step.from
        val moved = step.meters
        if (from == null) {
            points += step.lat to step.lon
        } else {
            val steps = ceil(moved / FILL_STEP).toInt().coerceAtLeast(1)
            for (i in 1..steps) {
                val t = i.toDouble() / steps
                points += (from.first + (step.lat - from.first) * t) to (from.second + (step.lon - from.second) * t)
            }
        }

        val fresh = ArrayList<Long>()
        val newSectors = HashSet<Long>()
        val touched = HashSet<Long>()
        for ((lat, lon) in points) {
            Grid.around(lat, lon, radius) { k ->
                val sector = Grid.sector(k)
                val wasNew = fog.count(sector, Grid.SECTOR_Z) == 0
                if (fog.add(k)) {
                    fresh += k
                    touched += sector
                    if (wasNew) newSectors += sector
                }
            }
        }

        val dao = db.dao()
        if (fresh.isNotEmpty()) dao.insertCells(fresh.map { Cell(it, f.time) })

        // Caches.
        val week = Caches.week(day)
        if (week != openedWeek) {
            opened = dao.findKeys("c:$week:").toHashSet()
            openedWeek = week
        }
        var foundHere = 0
        var rareHere = 0
        val reach = Bonds.openM(s) + min(f.accuracy.toDouble(), 20.0)
        for (c in Caches.near(step.lat, step.lon, NEAR_M + moved, week)) {
            if (c.key in opened) continue
            // Anywhere along the step counts, so a chest isn't missed between two fixes.
            val m = points.minOf { (la, lo) -> Grid.distance(la, lo, c.lat, c.lon) }
            if (m <= reach) {
                if (open(c, f.time, s)) {
                    foundHere++
                    if (c.rarity >= Rarity.RARE) rareHere++
                }
            } else if (c.key !in nearNotified && c.key !in s.dismissed) {
                nearNotified += c.key
                _events.tryEmit(GameEvent.Near(c, m.toInt()))
            }
        }

        s.treasure?.let { t -> digFor(t, points, f) }
        s.race?.let { r -> runRace(r, points, f.time) }
        s.expedition?.let { x -> expedite(x, points, f) }

        // The shrines: placed at the day's first fix (see [ensureBeacon]), reached by coming within REACH_M, farther in better boots.
        // The first one reached wakes, or only the chosen one when the walker set out for it.
        var beacon = false
        val sd = settings.now().shrines
        val today = dao.day(day) ?: Day(day)
        if (monuments.isNotEmpty()) pilgrimage(points, f, day, today.meters + moved, s)
        if (sd.day == day && !today.beacon) {
            val reachM = Bonds.shrineM(s) + min(f.accuracy.toDouble(), 20.0)
            val hit = sd.shrines.filter { sd.chosen == null || it.kind == sd.chosen }
                .firstOrNull { sh -> points.any { (la, lo) -> Grid.distance(la, lo, sh.lat, sh.lon) <= reachM } }
            if (hit != null) {
                beacon = true
                wake(hit, day, f.time)
            }
        }

        milestones(touched, f.time)
        newSectors.forEach { _events.tryEmit(GameEvent.NewSector(it)) }

        val hour = local.hour
        if (fresh.isNotEmpty() || moved > 0 || foundHere > 0 || beacon) {
            editDay(day) {
                it.copy(
                    cells = it.cells + fresh.size,
                    meters = it.meters + moved,
                    caches = it.caches + foundHere,
                    rare = it.rare + rareHere,
                    beacon = it.beacon || beacon,
                    night = it.night + if (hour >= 22 || hour < 4) fresh.size else 0,
                    dawn = it.dawn + if (hour in 4..6) fresh.size else 0,
                )
            }
            var w = walk
            if (w == null || !Journey.goesOn(w.end, f.time)) {
                w = Walk(start = f.time, end = f.time, lat = step.lat, lon = step.lon)
                w = w.copy(id = dao.insertWalk(w))
                _live.update { it.copy(trail = emptyList()) }
            }
            w = w.copy(end = max(w.end, f.time), meters = w.meters + moved, cells = w.cells + fresh.size, caches = w.caches + foundHere)
            dao.upsertWalk(w)
            walk = w
            if (splitWalk) {
                splitWalk = false
                walk = null
            }
            if (from != null) {
                val route = ArrayList<Waypoint>(2)
                if (routed != w.id) route += Waypoint(walk = w.id, at = f.time, lat = from.first, lon = from.second)
                route += Waypoint(walk = w.id, at = f.time, lat = step.lat, lon = step.lon)
                dao.insertWaypoints(route)
                routed = w.id
            }
            // The trail follows steps only; a point for every wobble in place would scribble.
            if (from != null) _live.update { l -> l.copy(walk = w, trail = (l.trail.ifEmpty { listOf(from) } + points).takeLast(4000)) }
            else _live.update { it.copy(walk = w) }
        }
        if (fresh.isNotEmpty()) fog.changed()

        // The companion on the map walks every metre with the walker.
        if (moved > 0 && Bonds.befriends(s.companion)) pendingBond[s.companion] = (pendingBond[s.companion] ?: 0.0) + moved

        if (f.time - lastSaved > 60_000) {
            lastSaved = f.time
            val walked = HashMap(pendingBond)
            pendingBond.clear()
            settings.update { st ->
                st.copy(lastLat = step.lat, lastLon = step.lon, bond = (st.bond.keys + walked.keys).associateWith { (st.bond[it] ?: 0.0) + (walked[it] ?: 0.0) })
            }
        }
    }

    /** The pedometer started or stopped listening; see [Track.pedometerRestarted]. */
    fun pedometerRestarted() = track.pedometerRestarted()

    /** The pedometer heard steps just now: the walker is not at rest. Called at once, unlike [addSteps]. */
    fun stepped(at: Long) = track.stepped(at)

    /**
     * True while steps come from Health Connect: the pedometer then only tells walking from resting,
     * and its counts are dropped, as Health Connect already has those steps and would count them twice.
     */
    @Volatile
    var healthCounts = false

    /** Steps from the pedometer: they go to the day, and to the walk while one is under way. */
    fun addSteps(n: Int, at: Long) {
        if (healthCounts) return
        scope.launch(worker) {
            ready.await()
            val dao = db.dao()
            val day = Instant.ofEpochMilli(at).atZone(zone()).toLocalDate().toEpochDay()
            editDay(day) { it.copy(steps = it.steps + n) }
            turn.withLock {
                val w = walk?.takeIf { at - it.end <= Journey.GAP_MS } ?: return@launch
                val next = w.copy(steps = w.steps + n)
                dao.upsertWalk(next)
                walk = next
                _live.update { it.copy(walk = next) }
            }
        }
    }

    /** Walks that ended at or after [since] (epoch ms), the current one as it stands now. */
    suspend fun walksSince(since: Long): List<Walk> = withContext(worker) {
        ready.await()
        val current = walk
        db.dao().walks().filter { it.end >= since }.map { if (it.id == current?.id) current else it }
    }

    /**
     * Steps from Health Connect: [days] are totals per epoch day, [walks] per walk id. Each is taken
     * when it is more than Fogwalk already has, since Health Connect also holds the steps the phone's
     * own pedometer heard; so nothing is counted twice and steps once shown are never taken back.
     */
    suspend fun healthSteps(days: Map<Long, Long>, walks: Map<Long, Long>) = withContext(worker) {
        ready.await()
        val dao = db.dao()
        for ((day, total) in days) {
            val n = min(total, MAX_DAY_STEPS).toInt()
            editDay(day) { if (n > it.steps) it.copy(steps = n) else null }
        }
        for ((id, total) in walks) turn.withLock {
            val n = min(total, MAX_DAY_STEPS).toInt()
            val current = walk
            if (current?.id == id) {
                if (n <= current.steps) return@withLock
                val next = current.copy(steps = n)
                dao.upsertWalk(next)
                walk = next
                _live.update { it.copy(walk = next) }
            } else {
                val w = dao.walks().firstOrNull { it.id == id } ?: return@withLock
                if (n > w.steps) dao.upsertWalk(w.copy(steps = n))
            }
        }
    }

    /** Opens [c] for its loot; false when it was already open. */
    private suspend fun open(c: Cache, at: Long, s: app.fogwalk.data.Settings): Boolean {
        val day = Instant.ofEpochMilli(at).atZone(zone()).toLocalDate().toEpochDay()
        val loot = Caches.open(c, ownedRelics, Relics.openOn(day, c.lat))
        // A golden key turned in the workshop doubles the next chest; read afresh, as one fix may open two.
        val lucky = settings.now().luck > 0
        val k = if (lucky) Workshop.KEY_FACTOR else 1
        val find = Find(
            key = c.key, at = at, rarity = c.rarity.ordinal,
            relic = loot.relic?.id.orEmpty(), duplicate = loot.duplicate,
            // The cat has an eye for a coin left in the corner.
            coins = Bonds.chestCoins(s, loot.coins) * k, xp = loot.xp * k, lat = c.lat, lon = c.lon,
        )
        if (db.dao().insertFind(find) == -1L) return false
        if (lucky) {
            settings.update { it.copy(luck = (it.luck - 1).coerceAtLeast(0)) }
            db.dao().grant(Entry(Workshop.keyedRef(c.key), at))
        }
        if (c.key.startsWith("c:$openedWeek:")) opened += c.key
        loot.relic?.let { found(it.id) }
        _events.tryEmit(GameEvent.Opened(find))
        // A thing from the workshop in the chest goes into the bag, while there is room for it.
        loot.item?.let { item ->
            if ((settings.now().bag[item] ?: 0) < Workshop.MAX) {
                settings.update { it.copy(bag = it.bag + (item to (it.bag[item] ?: 0) + 1)) }
                _events.tryEmit(GameEvent.Gift(item))
            }
        }
        grantSets(at)
        return true
    }

    /** Pulls in [c] with the day's grappling hook, if it is within the throw. */
    suspend fun hook(c: Cache): Bought = withContext(worker) {
        val fix = _live.value.fix?.takeIf { it.time > 0 } ?: return@withContext Bought.NO_FIX
        val dao = db.dao()
        val now = System.currentTimeMillis()
        val day = today()
        val s = settings.now()
        val gear = s.gear
        if (dao.ledger().count { it.ref.startsWith("buy:${Hook.ref(day)}:") } >= Hook.throws(gear)) return@withContext Bought.BUSY
        if (dao.findKeys(c.key).contains(c.key)) return@withContext Bought.BUSY
        val beyond = Grid.distance(fix.lat, fix.lon, c.lat, c.lon) - Bonds.openM(s)
        if (beyond > Hook.range(gear)) return@withContext Bought.FAR
        if (!buy(Hook.ref(day), Hook.price(beyond))) return@withContext Bought.NO_GOLD
        if (open(c, now, s)) {
            editDay(day) { it.copy(caches = it.caches + 1, rare = it.rare + if (c.rarity >= Rarity.RARE) 1 else 0) }
        }
        Bought.OK
    }

    /** Places the day's shrines around [f] unless today's are already there. */
    private suspend fun ensureBeacon(f: Fix) {
        val day = Instant.ofEpochMilli(f.time).atZone(zone()).toLocalDate().toEpochDay()
        if (settings.now().shrines.day == day) return
        val dao = db.dao()
        val level = Levels.level(Wallet.xp(fog.size, dao.finds(), dao.ledger()))
        val past = past(settings.now())
        val shrines = Beacons.place(day, 0, f.lat, f.lon, level, past) { la, lo -> fog.exploredAround(la, lo, 120.0) }
        settings.update { it.copy(shrines = ShrineDay(day, shrines), shrinesPast = past) }
        ontoPaths(day, 0, f.lat, f.lon, level, shrines)
    }

    /** Where shrines stood lately, the ones about to be replaced first. */
    private fun past(s: app.fogwalk.data.Settings): List<Pair<Double, Double>> =
        (s.shrines.shrines.map { it.lat to it.lon } + s.shrinesPast).take(Beacons.PAST)

    /**
     * Then, if OpenStreetMap answers, moves the shrines just set onto paths and out of factory yards (#21):
     * the day's first ones and those the scroll of wandering moved (#68) alike.
     */
    private fun ontoPaths(day: Long, salt: Int, lat: Double, lon: Double, level: Int, placed: List<Shrine>) {
        val cands = Beacons.candidates(day, salt, lat, lon, level)
        scope.launch {
            val ways = Paths.near(cands.flatMap { it.second }) ?: return@launch
            withContext(worker) {
                val moved = Beacons.onPaths(placed, cands, ways) { la, lo, w -> Paths.snap(la, lo, w) }
                    ?: return@withContext
                // Not once one has been reached, nor after one was chosen, nor on another day, nor after the
                // scroll moved them again meanwhile.
                if (db.dao().day(day)?.beacon == true) return@withContext
                settings.update { s ->
                    if (s.shrines.day == day && s.shrines.chosen == null && s.shrines.shrines == placed) s.copy(shrines = s.shrines.copy(shrines = moved)) else s
                }
            }
        }
    }

    /** The day's quest is done, and the shrine adds what its kind gives. */
    private suspend fun wake(sh: Shrine, day: Long, at: Long) {
        val dao = db.dao()
        // The pilgrims' week: a shrine gives twice its gold and experience.
        val m = if (WeekEvents.on(day) == WeekEvent.PILGRIMS) WeekEvents.SHRINE_FACTOR else 1
        dao.grant(Entry("q:$day:2", at, Beacons.COINS * m, Beacons.XP * m))
        val ref = Beacons.ref(day, sh.kind)
        var gift = -1
        when (sh.kind) {
            ShrineKind.GOLD -> dao.grant(Entry(ref, at, Beacons.GOLD_COINS * m, 0))
            ShrineKind.GROVE -> if (dao.grant(Entry(ref, at, 0, Beacons.GROVE_XP * m)) != -1L) {
                val s = settings.now()
                val boost = Bonds.boostMs(s)
                gift = Beacons.gift(day, s.shields)
                settings.update {
                    when (gift) {
                        0 -> it.copy(lanternUntil = max(it.lanternUntil, at) + boost)
                        1 -> it.copy(radarUntil = max(it.radarUntil, at) + boost)
                        else -> it.copy(shields = (it.shields + 1).coerceAtMost(Shop.MAX_SHIELDS))
                    }
                }
            }
            ShrineKind.AZURE -> if (dao.grant(Entry(ref, at, 0, 0)) != -1L) settings.update { it.copy(altars = it.altars + 1) }
        }
        // The news waits to be shown big, like a chest's (#52), even if the app was closed when it came.
        settings.update { it.copy(shrines = it.shrines.copy(chosen = sh.kind), shrineNews = "$day|${sh.kind.name}|$gift") }
        _events.tryEmit(GameEvent.Beacon(sh.kind, gift))
    }

    /** Reads the scroll of wandering: today's shrines move elsewhere, each reading in a day dearer than the last (#46). */
    suspend fun rerollShrines(): Bought = withContext(worker) {
        val fix = _live.value.fix?.takeIf { it.time > 0 } ?: return@withContext Bought.NO_FIX
        val day = today()
        val dao = db.dao()
        if (settings.now().shrines.day != day || dao.day(day)?.beacon == true) return@withContext Bought.BUSY
        val ledger = dao.ledger()
        val read = Shop.rerollsOn(day, ledger, zone())
        if (!buy("reroll", Shop.rerollPrice(read))) return@withContext Bought.NO_GOLD
        val level = Levels.level(Wallet.xp(fog.size, dao.finds(), ledger))
        // The scroll moves them away from where they stood, not back to the same spots in new colours (#99).
        val past = past(settings.now())
        val shrines = Beacons.place(day, read + 1, fix.lat, fix.lon, level, past) { a, b -> fog.exploredAround(a, b, 120.0) }
        settings.update { it.copy(shrines = ShrineDay(day, shrines), rerollDay = day, shrinesPast = past) }
        ontoPaths(day, read + 1, fix.lat, fix.lon, level, shrines)
        Bought.OK
    }

    /** Buys an altar into the satchel (#51); the week's next one costs twice as much. */
    suspend fun buyAltar(): Bought = withContext(worker) {
        val week = Caches.week(today())
        val price = Shop.altarPrice(Shop.altarsBought(week, db.dao().ledger())) ?: return@withContext Bought.BUSY
        if (!buy("altar:$week", price)) return@withContext Bought.NO_GOLD
        settings.update { it.copy(altars = it.altars + 1) }
        Bought.OK
    }

    /**
     * Raises the monument on [sector] a level (#50); only a land charted enough to fly its banner takes one.
     * The first level is raised on the spot (#78): the walker must stand in that land, and it stands where they do.
     */
    suspend fun raiseMonument(sector: Long): Bought = withContext(worker) {
        if (fog.sectorShare(sector) < Sectors.CHARTED) return@withContext Bought.NOTHING
        val level = Monuments.levels(db.dao().ledger())[sector] ?: 0
        val spot = if (level == 0) when (standingIn(sector)) {
            null -> return@withContext Bought.NO_FIX
            false -> return@withContext Bought.FAR
            else -> _live.value.fix!!
        } else null
        if (coins() < Monuments.price(level)) return@withContext Bought.NO_GOLD
        if (!buy(Monuments.item(sector, level + 1), Monuments.price(level))) return@withContext Bought.NO_GOLD
        if (spot != null) settings.update { it.copy(sites = it.sites + (sector to Monuments.Site(spot.lat, spot.lon))) }
        db.dao().grant(Entry(Monuments.raiseRef(sector, level + 1), System.currentTimeMillis(), 0, Monuments.raiseXp(level + 1)))
        monuments = Monuments.levels(db.dao().ledger())
        Bought.OK
    }

    /** Reads the monument levels anew, after they were granted from outside (the demo's seed). */
    fun refreshMonuments() {
        scope.launch(worker) { monuments = Monuments.levels(db.dao().ledger()) }
    }

    /** A monument from before sites, still at its land's heart, moved once to where the walker stands (#78). */
    suspend fun settleMonument(sector: Long): Bought = withContext(worker) {
        if ((monuments[sector] ?: 0) == 0 || !Monuments.unsettled(sector, settings.now().sites[sector])) return@withContext Bought.NOTHING
        when (standingIn(sector)) {
            null -> return@withContext Bought.NO_FIX
            false -> return@withContext Bought.FAR
            else -> Unit
        }
        val fix = _live.value.fix!!
        // The words carved on it move with it.
        settings.update { it.copy(sites = it.sites + (sector to Monuments.Site(fix.lat, fix.lon, it.sites[sector]?.words.orEmpty()))) }
        Bought.OK
    }

    /**
     * Moves a raised monument to where the walker stands, in its own land, for gold (#130); each move of it
     * costs twice the last. The words carved on it go along.
     */
    suspend fun moveMonument(sector: Long): Bought = withContext(worker) {
        if ((monuments[sector] ?: 0) == 0) return@withContext Bought.NOTHING
        when (standingIn(sector)) {
            null -> return@withContext Bought.NO_FIX
            false -> return@withContext Bought.FAR
            else -> Unit
        }
        val fix = _live.value.fix!!
        val price = Monuments.movePrice(Monuments.moves(sector, db.dao().ledger()))
        if (!buy(Monuments.moveItem(sector), price)) return@withContext Bought.NO_GOLD
        settings.update { it.copy(sites = it.sites + (sector to Monuments.Site(fix.lat, fix.lon, it.sites[sector]?.words.orEmpty()))) }
        Bought.OK
    }

    /** Carves [words] on the monument of [sector]; blank words wipe it clean. */
    fun inscribe(sector: Long, words: String) {
        scope.launch(worker) {
            val clean = words.replace('\n', ' ').replace('|', '/').trim().take(Monuments.WORDS_MAX)
            settings.update { s ->
                val site = s.sites[sector] ?: Monuments.spot(sector, null).let { (la, lo) -> Monuments.Site(la, lo) }
                s.copy(sites = s.sites + (sector to site.copy(words = clean)))
            }
        }
    }

    /** Null without a fix good enough to set a stone by, else whether the walker stands in [sector]. */
    private fun standingIn(sector: Long): Boolean? {
        val fix = _live.value.fix?.takeIf { it.time > 0 && it.accuracy <= ALTAR_ACCURACY } ?: return null
        return Grid.sector(Grid.cell(fix.lat, fix.lon)) == sector
    }

    /**
     * Coming on foot to one's own monument, once a day each: experience by its level. The day must already
     * hold a walk, so a monument raised by the front door doesn't pay for stepping out of it.
     */
    private suspend fun pilgrimage(points: List<Pair<Double, Double>>, f: Fix, day: Long, dayMeters: Double, s: app.fogwalk.data.Settings) {
        if (dayMeters < Monuments.PILGRIM_DAY_M) return
        val reach = Monuments.REACH_M + min(f.accuracy.toDouble(), 20.0)
        val (la0, lo0) = points.last()
        for ((sector, level) in monuments) {
            val (lat, lon) = Monuments.spot(sector, s.sites[sector])
            if (Grid.distance(la0, lo0, lat, lon) > 3000) continue
            if (points.none { (la, lo) -> Grid.distance(la, lo, lat, lon) <= reach }) continue
            val xp = Monuments.pilgrimXp(level)
            if (db.dao().grant(Entry(Monuments.pilgrimRef(day, sector), f.time, 0, xp)) != -1L) _events.tryEmit(GameEvent.Pilgrim(sector, xp))
        }
    }

    /** Takes a chest that can't be reached off the map until the week's chests change (#46). Walked up to, it still opens. */
    fun dismiss(c: Cache) {
        scope.launch(worker) {
            val week = c.key.split(":").getOrNull(1) ?: return@launch
            settings.update { s -> s.copy(dismissed = s.dismissed.filterTo(HashSet()) { it.startsWith("c:$week:") } + c.key) }
        }
    }

    /** How many cells were first charted between [from] and [to]. */
    suspend fun cellsBetween(from: Long, to: Long): Int = withContext(worker) { db.dao().countCellsBetween(from, to) }

    /**
     * Brings the mist back over what was charted between [from] and [to] (#46): a stretch a GPS glitch drew.
     * Its cells go, and with them its part of [walkId]'s route, distance and count; chests opened on it stay.
     * Returns how many cells were taken back.
     */
    suspend fun refog(walkId: Long, from: Long, to: Long): Int = withContext(worker) {
        ready.await()
        turn.withLock { mistBack(walkId, from, to) }
    }

    private suspend fun mistBack(walkId: Long, from: Long, to: Long): Int {
        val dao = db.dao()
        val ids = dao.cellsBetween(from, to)
        if (ids.isNotEmpty()) {
            dao.deleteCellsBetween(from, to)
            fog.removeAll(ids)
        }
        // The route loses the stretch, and the journey its metres: a straight line joins what is left.
        val route = dao.waypoints(walkId)
        var meters = 0.0
        for (i in 1 until route.size) {
            if (route[i].at in from..to) meters += Grid.distance(route[i - 1].lat, route[i - 1].lon, route[i].lat, route[i].lon)
        }
        dao.deleteWaypointsBetween(walkId, from, to)
        val w = walk?.takeIf { it.id == walkId } ?: dao.walks().firstOrNull { it.id == walkId }
        if (w != null) {
            val next = w.copy(cells = (w.cells - ids.size).coerceAtLeast(0), meters = (w.meters - meters).coerceAtLeast(0.0))
            dao.upsertWalk(next)
            if (walk?.id == walkId) {
                walk = next
                _live.update { it.copy(walk = next) }
            }
        }
        val dayNo = Instant.ofEpochMilli(from).atZone(zone()).toLocalDate().toEpochDay()
        editDay(dayNo) { d -> d.copy(cells = (d.cells - ids.size).coerceAtLeast(0), meters = (d.meters - meters).coerceAtLeast(0.0)) }
        if (ids.isNotEmpty()) fog.changed()
        return ids.size
    }

    /** Sets out for one of the day's shrines, so the others don't wake on the way; null lets any of them. */
    fun choose(kind: ShrineKind?) {
        scope.launch(worker) {
            if (db.dao().day(today())?.beacon == true) return@launch
            settings.update { it.copy(shrines = it.shrines.copy(chosen = kind)) }
        }
    }

    /** Sets an altar from the satchel where the walker stands. */
    suspend fun placeAltar(): Bought = withContext(worker) {
        val fix = _live.value.fix?.takeIf { it.time > 0 && it.accuracy <= ALTAR_ACCURACY } ?: return@withContext Bought.NO_FIX
        val s = settings.now()
        if (s.altars <= 0) return@withContext Bought.NOTHING
        val last = s.ring.lastOrNull()
        if (last != null && Grid.distance(last.first, last.second, fix.lat, fix.lon) > Altars.sideM(s.gear)) return@withContext Bought.FAR
        settings.update { it.copy(altars = it.altars - 1, ring = it.ring + (fix.lat to fix.lon)) }
        Bought.OK
    }

    /**
     * Closes the ring: the mist inside lifts and the altars are spent. With the altars' gear far enough along,
     * the week's chests inside open too (#100): the ring was walked around for them.
     */
    suspend fun closeRing(): Bought = withContext(worker) {
        val s = settings.now()
        val ring = s.ring
        if (ring.size < Altars.MIN) return@withContext Bought.NOTHING
        if (!Altars.canClose(ring, s.gear)) return@withContext Bought.FAR
        val now = System.currentTimeMillis()
        val fresh = ArrayList<Long>()
        val touched = HashSet<Long>()
        val newSectors = HashSet<Long>()
        Altars.inside(ring) { k ->
            val sector = Grid.sector(k)
            val wasNew = fog.count(sector, Grid.SECTOR_Z) == 0
            if (fog.add(k)) {
                fresh += k
                touched += sector
                if (wasNew) newSectors += sector
            }
        }
        val dao = db.dao()
        if (fresh.isNotEmpty()) {
            dao.insertCells(fresh.map { Cell(it, now) })
            // Every altar was set where the walker stood, so the ground inside was walked for: it counts
            // towards the day's cells and the quests that ask for them (#83).
            val local = Instant.ofEpochMilli(now).atZone(zone())
            val day = local.toLocalDate().toEpochDay()
            val hour = local.hour
            editDay(day) { row ->
                row.copy(
                    cells = row.cells + fresh.size,
                    night = row.night + if (hour >= 22 || hour < 4) fresh.size else 0,
                    dawn = row.dawn + if (hour in 4..6) fresh.size else 0,
                )
            }
        }
        milestones(touched, now)
        newSectors.forEach { _events.tryEmit(GameEvent.NewSector(it)) }
        settings.update { it.copy(ring = emptyList()) }
        if (fresh.isNotEmpty()) fog.changed()
        _events.tryEmit(GameEvent.RingClosed(fresh.size))
        if (Altars.gathers(s.gear)) gatherInside(ring, now, s)
        Bought.OK
    }

    /** Opens the week's chests inside [ring], counting them for the day like chests walked up to. */
    private suspend fun gatherInside(ring: List<Pair<Double, Double>>, now: Long, s: app.fogwalk.data.Settings) {
        val lat = ring.sumOf { it.first } / ring.size
        val lon = ring.sumOf { it.second } / ring.size
        val radius = ring.maxOf { Grid.distance(lat, lon, it.first, it.second) }
        val day = Instant.ofEpochMilli(now).atZone(zone()).toLocalDate().toEpochDay()
        val week = Caches.week(day)
        val done = db.dao().findKeys("c:$week:").toHashSet()
        var n = 0
        var rare = 0
        for (c in Caches.near(lat, lon, radius, week)) {
            if (c.key in done || !Altars.contains(ring, c.lat, c.lon)) continue
            if (open(c, now, s)) {
                n++
                if (c.rarity >= Rarity.RARE) rare++
            }
        }
        if (n > 0) editDay(day) { it.copy(caches = it.caches + n, rare = it.rare + rare) }
    }

    /** Takes the altars back up into the satchel. */
    fun liftAltars() {
        scope.launch(worker) { settings.update { it.copy(altars = it.altars + it.ring.size, ring = emptyList()) } }
    }

    /** Sector milestones for lands that have just gained ground. */
    private suspend fun milestones(touched: Set<Long>, time: Long) {
        val dao = db.dao()
        for (sector in touched) {
            val share = fog.sectorShare(sector)
            for ((at, coins, xp) in Sectors.milestones) {
                if (share < at) break
                val ref = Sectors.ref(sector, at)
                if (ref in grantedSectors) continue
                grantedSectors += ref
                if (dao.grant(Entry(ref, time, coins, xp)) != -1L) _events.tryEmit(GameEvent.Milestone(sector, at, coins))
            }
            if (share >= Sectors.CHARTED) raiseArms(sector, time)
        }
    }

    /** Digs up the map's treasure once the walker passes over it. */
    private suspend fun digFor(t: TreasureMap, points: List<Pair<Double, Double>>, f: Fix) {
        val m = points.minOf { (la, lo) -> Grid.distance(la, lo, t.lat, t.lon) }
        if (m > Treasures.FIND_M + min(f.accuracy.toDouble(), 15.0)) return
        val tier = Treasures.tiers[t.tier]
        val day = Instant.ofEpochMilli(f.time).atZone(zone()).toLocalDate().toEpochDay()
        val (relic, dup) = pickRelic(tier.rarity, ownedRelics, t.bought, Relics.openOn(day, t.lat))
        val find = Find(
            key = t.key, at = f.time, rarity = tier.rarity.ordinal, relic = relic.id, duplicate = dup,
            coins = tier.coins + if (dup) Relics.dupeCoins(relic) else 0, xp = tier.xp, lat = t.lat, lon = t.lon,
        )
        if (db.dao().insertFind(find) != -1L) {
            found(relic.id)
            _events.tryEmit(GameEvent.Opened(find))
            grantSets(f.time)
        }
        settings.update { it.copy(treasure = null) }
    }

    private var raceRoute: Pair<Long, List<Waypoint>>? = null

    private suspend fun route(walk: Long): List<Waypoint> {
        raceRoute?.takeIf { it.first == walk }?.let { return it.second }
        // The same route the map draws: without the GPS leaps.
        return Races.clean(db.dao().waypoints(walk), { it.lat }, { it.lon }, { it.at }).also { raceRoute = walk to it }
    }

    /** Starts the race at the route's first point, follows the walker along it, and settles it at the last. */
    private suspend fun runRace(r: Race, points: List<Pair<Double, Double>>, now: Long) {
        val route = route(r.walk)
        if (route.size < 2) {
            settings.update { it.copy(race = null) }
            return
        }
        val pts = route.map { it.lat to it.lon }
        if (r.started == 0L) {
            if (points.any { (la, lo) -> Grid.distance(la, lo, pts[0].first, pts[0].second) <= Races.NEAR_M }) {
                // The race is a journey of its own from here, so a winning route can be kept and raced in turn.
                walk = null
                settings.update { it.copy(race = r.copy(started = now, reached = 0)) }
                _events.tryEmit(GameEvent.RaceStarted)
            }
            return
        }
        val duration = route.last().at - route.first().at
        val reached = Races.advance(pts, r.reached, points)
        val elapsed = now - r.started
        when {
            reached == pts.lastIndex -> {
                val won = elapsed < duration
                db.dao().grant(Entry(Races.ref(r.walk, r.started, won), now, 0, if (won) Races.WIN_XP else Races.LOSE_XP))
                settings.update { it.copy(race = null) }
                splitWalk = true
                _events.tryEmit(GameEvent.RaceDone(won, duration - elapsed))
            }
            elapsed > Races.timeout(duration) -> {
                db.dao().grant(Entry(Races.ref(r.walk, r.started, false), now, 0, Races.LOSE_XP))
                settings.update { it.copy(race = null) }
                _events.tryEmit(GameEvent.RaceDone(false, duration - elapsed))
            }
            reached != r.reached -> settings.update { it.copy(race = r.copy(reached = reached)) }
        }
    }

    /** Challenges the shadow of [walk]: the race begins at its first point. */
    fun startRace(walk: Long) {
        scope.launch(worker) { settings.update { it.copy(race = Race(walk, 0, 0)) } }
    }

    fun cancelRace() {
        scope.launch(worker) { settings.update { it.copy(race = null) } }
    }

    private suspend fun coins(): Int {
        val dao = db.dao()
        return Wallet.coins(dao.finds(), dao.ledger())
    }

    /** Swears [o] with [stake] gold on it; the day's progress so far doesn't count. */
    suspend fun swear(o: Oath, stake: Int): Bought = withContext(worker) {
        val s = settings.now()
        if (s.oath?.week == o.week) return@withContext Bought.BUSY
        if (coins() < stake) return@withContext Bought.NO_GOLD
        val dao = db.dao()
        val base = dao.day(o.day)?.let { Oaths.metric(o.goal, it) } ?: 0.0
        dao.grant(Entry(Oaths.stakeRef(o.week), System.currentTimeMillis(), -stake, 0))
        settings.update { it.copy(oath = o.copy(stake = stake, base = base)) }
        Bought.OK
    }

    /** A kept oath returns its stake with a relic and experience, shown as a find. */
    suspend fun keepOath(): Boolean = withContext(worker) {
        val o = settings.now().oath ?: return@withContext false
        val dao = db.dao()
        if (!Oaths.kept(o, dao.days())) return@withContext false
        val at = _live.value.fix
        val (relic, dup) = pickRelic(Oaths.rarity(o.stake, o.level), ownedRelics, o.week * 31 + o.stake, Relics.openOn(today(), at?.lat ?: 0.0))
        val find = Find(
            key = "o:${o.week}", at = System.currentTimeMillis(), rarity = relic.rarity.ordinal, relic = relic.id, duplicate = dup,
            coins = o.stake + if (dup) Relics.dupeCoins(relic) else 0, xp = Oaths.xp(o.stake, o.level),
            lat = at?.lat ?: 0.0, lon = at?.lon ?: 0.0,
        )
        if (dao.insertFind(find) == -1L) return@withContext false
        found(relic.id)
        grantSets(find.at)
        true
    }

    /** Buys a treasure map of [tier], its treasure hidden where the mist is thickest around the walker. */
    suspend fun buyTreasure(tier: Int): Bought = withContext(worker) {
        if (settings.now().treasure != null) return@withContext Bought.BUSY
        val fix = _live.value.fix?.takeIf { it.time > 0 } ?: return@withContext Bought.NO_FIX
        val t = Treasures.tiers[tier]
        val now = System.currentTimeMillis()
        val map = Treasures.place(now, tier, fix.lat, fix.lon) { a, b -> fog.exploredAround(a, b, 120.0) }
        if (!buy("treasure:$tier", t.price)) return@withContext Bought.NO_GOLD
        settings.update { it.copy(treasure = map) }
        Bought.OK
    }

    fun dropTreasure() {
        scope.launch(worker) { settings.update { it.copy(treasure = null) } }
    }

    /** The tavern's rumour: free when there is nothing worth telling. */
    suspend fun hearRumor(): Bought = withContext(worker) {
        val fix = _live.value.fix?.takeIf { it.time > 0 } ?: return@withContext Bought.NO_FIX
        val week = Caches.week(today())
        if (settings.now().rumor?.week == week) return@withContext Bought.BUSY
        val opened = db.dao().findKeys("c:$week:").toSet() + settings.now().dismissed
        val rumor = Rumors.hear(fix.lat, fix.lon, week, opened) ?: return@withContext Bought.NOTHING
        if (!buy("rumor:$week", Rumors.PRICE)) return@withContext Bought.NO_GOLD
        settings.update { it.copy(rumor = rumor) }
        Bought.OK
    }

    /** The next step of a piece of gear. */
    suspend fun buyGear(id: String): Bought = withContext(worker) {
        val level = settings.now().gear[id] ?: 0
        val price = Gear.price(id, level) ?: return@withContext Bought.BUSY
        if (!buy("gear:$id:${level + 1}", price)) return@withContext Bought.NO_GOLD
        settings.update { it.copy(gear = it.gear + (id to level + 1)) }
        Bought.OK
    }

    /** Takes the chapters and gifts of the Great Road's stations reached and not yet taken. */
    suspend fun claimStations(): Int = withContext(worker) {
        ready.await()
        val dao = db.dao()
        val claimed = dao.ledger().mapTo(HashSet()) { it.ref }
        val reached = app.fogwalk.domain.Road.reached(app.fogwalk.domain.Road.km(dao.days()))
        val now = System.currentTimeMillis()
        var n = 0
        for (i in 0 until reached) {
            if (app.fogwalk.domain.Road.ref(i) in claimed) continue
            if (dao.grant(Entry(app.fogwalk.domain.Road.ref(i), now, app.fogwalk.domain.Road.coins(i), app.fogwalk.domain.Road.xp(i))) == -1L) continue
            n++
            val ref = app.fogwalk.domain.Road.giftRef(i)
            when (val g = app.fogwalk.domain.Road.gift(i)) {
                app.fogwalk.domain.Road.Gift.Ward -> giveWard(ref, now, app.fogwalk.domain.Road.WARD_COINS, 0)
                app.fogwalk.domain.Road.Gift.Altar -> if (dao.grant(Entry(ref, now)) != -1L) settings.update { it.copy(altars = it.altars + 1) }
                is app.fogwalk.domain.Road.Gift.Relic -> giveRelic(ref, g.rarity, now, i * 104_729L + 17, 0, 0)
            }
        }
        n
    }

    /** Empties the satchel of the road's finds into the walker's hands; returns how many there were. */
    suspend fun openSatchel(): Int = withContext(worker) {
        ready.await()
        val dao = db.dao()
        val claimed = dao.ledger().mapTo(HashSet()) { it.ref }
        val finds = app.fogwalk.domain.Wayside.satchel(app.fogwalk.domain.Road.km(dao.days()), claimed)
        val now = System.currentTimeMillis()
        for (f in finds) {
            val ref = app.fogwalk.domain.Wayside.ref(f.km)
            when (f.kind) {
                app.fogwalk.domain.Wayside.Kind.WARD -> giveWard(ref, now, app.fogwalk.domain.Wayside.WARD_COINS, f.xp)
                app.fogwalk.domain.Wayside.Kind.RELIC -> giveRelic(ref, f.rarity ?: Rarity.COMMON, now, f.km * 7_919L + 3, f.coins, f.xp)
                else -> dao.grant(Entry(ref, now, f.coins, f.xp))
            }
        }
        finds.size
    }

    /** A ward of the streak under [ref], or [coins] of gold when the walker carries all there is room for. */
    private suspend fun giveWard(ref: String, at: Long, coins: Int, xp: Int) {
        val full = settings.now().shields >= Shop.MAX_SHIELDS
        if (db.dao().grant(Entry(ref, at, if (full) coins else 0, xp)) == -1L || full) return
        settings.update { it.copy(shields = (it.shields + 1).coerceAtMost(Shop.MAX_SHIELDS)) }
    }

    /** A relic of [rarity] under [ref], one not yet owned if there is any, shown like a chest's. */
    private suspend fun giveRelic(ref: String, rarity: Rarity, at: Long, seed: Long, coins: Int, xp: Int) {
        val dao = db.dao()
        if (dao.grant(Entry(ref, at, 0, 0)) == -1L) return
        val fix = _live.value.fix
        val (relic, dup) = pickRelic(rarity, ownedRelics, seed, Relics.openOn(today(), fix?.lat ?: 0.0))
        val find = Find(
            key = ref, at = at, rarity = rarity.ordinal, relic = relic.id, duplicate = dup,
            coins = coins + if (dup) Relics.dupeCoins(relic) else 0, xp = xp, lat = fix?.lat ?: 0.0, lon = fix?.lon ?: 0.0,
        )
        if (dao.insertFind(find) == -1L) return
        found(relic.id)
        grantSets(at)
    }

    private fun found(relic: String) {
        ownedRelics += relic
        relicCopies[relic] = (relicCopies[relic] ?: 0) + 1
    }

    /** A completed relic set pays out once, and once more for each star its every relic reaches. */
    private suspend fun grantSets(at: Long) {
        for (set in Relics.completeSets(ownedRelics)) {
            val (coins, xp) = Relics.setReward(set)
            db.dao().grant(Entry("set:$set", at, coins, xp))
            for (star in 1..Relics.setStars(set, relicCopies)) {
                val (c, x) = Relics.starReward(set, star)
                db.dao().grant(Entry(Relics.starRef(set, star), at, c, x))
            }
        }
    }

    /** A land charted to a quarter raises its banner; the first banner of each charge pays. */
    private suspend fun raiseArms(sector: Long, at: Long) {
        val arm = Arms.of(sector)
        if (raisedArms.add(arm)) db.dao().grant(Entry(Arms.ref(arm), at, Arms.COINS, Arms.XP))
    }

    /** Debug builds: walk to a point at a stroll, without leaving the chair. */
    fun simulateTo(lat: Double, lon: Double) {
        scope.launch {
            val from = _live.value.fix ?: return@launch
            val d = Grid.distance(from.lat, from.lon, lat, lon)
            val steps = max(1, (d / 8).toInt())
            simulatingUntil = System.currentTimeMillis() + steps * 60L + 60_000
            for (i in 1..steps) {
                val t = i.toDouble() / steps
                submit(Fix(from.lat + (lat - from.lat) * t, from.lon + (lon - from.lon) * t, 5f, System.currentTimeMillis(), simulated = true))
                kotlinx.coroutines.delay(60)
            }
        }
    }

    private suspend fun shards(): Int {
        val dao = db.dao()
        return Shards.of(dao.finds(), dao.ledger())
    }

    /** Makes one of recipe [id] in the workshop, for shards and gold. */
    suspend fun craft(id: String): Bought = withContext(worker) {
        val r = Workshop.recipe(id)
        if ((settings.now().bag[id] ?: 0) >= Workshop.MAX) return@withContext Bought.BUSY
        val (shards, gold) = Workshop.cost(r, Caches.week(today()))
        if (shards() < shards) return@withContext Bought.NO_SHARDS
        if (coins() < gold) return@withContext Bought.NO_GOLD
        val now = System.currentTimeMillis()
        db.dao().grant(Entry(Workshop.craftRef(id, now, shards), now, -gold, 0))
        settings.update { it.copy(bag = it.bag + (id to (it.bag[id] ?: 0) + 1)) }
        Bought.OK
    }

    /** Takes one [id] out of the bag, noting it in the ledger for the deeds. */
    private suspend fun spend(id: String, at: Long): Boolean {
        if ((settings.now().bag[id] ?: 0) <= 0) return false
        settings.update { it.copy(bag = it.bag + (id to ((it.bag[id] ?: 0) - 1).coerceAtLeast(0))) }
        db.dao().grant(Entry(Workshop.useRef(id, at), at))
        return true
    }

    /** The land the walker stands in, by a fix good enough to aim a star or set a stone by; null without one. */
    fun landHere(): Long? = _live.value.fix?.takeIf { it.time > 0 && it.accuracy <= ALTAR_ACCURACY }?.let { Grid.sector(Grid.cell(it.lat, it.lon)) }

    /**
     * A falling star: the mist lifts all around ([lat], [lon]) (#81), a point the walker chose in the land they
     * stand in (#132), and the ground counts for the day.
     */
    suspend fun useStar(lat: Double, lon: Double): Bought = withContext(worker) {
        val here = landHere() ?: return@withContext Bought.NO_FIX
        if (Grid.sector(Grid.cell(lat, lon)) != here) return@withContext Bought.FAR
        if (Workshop.starsOn(today(), db.dao().ledger(), zone()) >= Workshop.STARS_A_DAY) return@withContext Bought.LIMIT
        val now = System.currentTimeMillis()
        if (!spend("star", now)) return@withContext Bought.BUSY
        val fresh = ArrayList<Long>()
        val touched = HashSet<Long>()
        val newSectors = HashSet<Long>()
        Grid.around(lat, lon, Workshop.STAR_M) { k ->
            val sector = Grid.sector(k)
            val wasNew = fog.count(sector, Grid.SECTOR_Z) == 0
            if (fog.add(k)) {
                fresh += k
                touched += sector
                if (wasNew) newSectors += sector
            }
        }
        if (fresh.isNotEmpty()) {
            db.dao().insertCells(fresh.map { Cell(it, now) })
            editDay(today()) { it.copy(cells = it.cells + fresh.size) }
            fog.changed()
        }
        milestones(touched, now)
        newSectors.forEach { _events.tryEmit(GameEvent.NewSector(it)) }
        _events.tryEmit(GameEvent.StarFell(fresh.size))
        Bought.OK
    }

    /** The seeker's compass: points to a great chest not far off, shown through the mist for the week. */
    suspend fun useCompass(): Bought = withContext(worker) {
        val fix = _live.value.fix?.takeIf { it.time > 0 } ?: return@withContext Bought.NO_FIX
        val week = Caches.week(today())
        val s = settings.now()
        val skip = db.dao().findKeys("c:$week:").toSet() + s.dismissed + listOfNotNull(s.rumor?.key, s.compass?.key)
        val target = Workshop.seek(fix.lat, fix.lon, week, skip) ?: return@withContext Bought.NOTHING
        if (!spend("compass", System.currentTimeMillis())) return@withContext Bought.BUSY
        settings.update { it.copy(compass = target) }
        Bought.OK
    }

    /**
     * The golden key: the next chest opened gives twice its gold and experience. One key turns at a time (#139):
     * a second one turned at once waited for the chest after, and looked like gold spent for nothing.
     */
    suspend fun useKey(): Bought = withContext(worker) {
        if (settings.now().luck > 0) return@withContext Bought.LIMIT
        if (!spend("key", System.currentTimeMillis())) return@withContext Bought.BUSY
        settings.update { it.copy(luck = it.luck + 1) }
        Bought.OK
    }

    /** Turns a golden key in the chest [key] that lies open and not yet taken (#119): it gives twice as much, once. */
    suspend fun keyChest(key: String): Bought = withContext(worker) {
        val dao = db.dao()
        if (!key.startsWith("c:") || (settings.now().bag["key"] ?: 0) <= 0) return@withContext Bought.BUSY
        if (dao.finds().none { it.key == key && !it.seen }) return@withContext Bought.BUSY
        val now = System.currentTimeMillis()
        if (dao.grant(Entry(Workshop.keyedRef(key), now)) == -1L) return@withContext Bought.LIMIT
        if (dao.doubleFind(key) == 0) return@withContext Bought.BUSY
        spend("key", now)
        Bought.OK
    }

    /** Pays for [deeds] (#168), each once; called before they are noted as seen, so none is lost on the way. */
    suspend fun claimDeeds(deeds: List<app.fogwalk.domain.Badge>) = withContext(worker) {
        val now = System.currentTimeMillis()
        for (b in deeds) db.dao().grant(Entry(b.ref, now, b.coins, b.xp))
    }

    /** The gifts of the round levels up to [level] (#165), each once. */
    suspend fun claimLevels(level: Int) = withContext(worker) { giveLevels(level, System.currentTimeMillis()) }

    private suspend fun giveLevels(level: Int, now: Long) {
        for (l in Levels.GIFT_EVERY..level step Levels.GIFT_EVERY) {
            val g = Levels.gift(l) ?: continue
            db.dao().grant(Entry(Levels.giftRef(l, g), now, g.coins, 0))
            if (g.relic) giveRelic(Levels.relicRef(l), Rarity.LEGENDARY, now, l * 7_907L + 5, 0, 0)
        }
    }

    /** Once: a little gold for the deeds, and the gifts of the round levels, from before either gave anything. */
    private suspend fun payOldDeeds() {
        val s = settings.now()
        val badges = app.fogwalk.domain.Badges
        if (badges.OLD_PAID in s.seenBadges) return
        val now = System.currentTimeMillis()
        for (b in badges.all) if (b.id in s.seenBadges) db.dao().grant(Entry(b.ref, now, badges.OLD_COINS, 0))
        giveLevels(s.levelSeen, now)
        settings.update { it.copy(seenBadges = it.seenBadges + badges.OLD_PAID) }
    }

    /** Sets the walker's own [mark] on the map, or changes it; false when there is no room for another. */
    suspend fun putMark(mark: app.fogwalk.domain.Mark): Boolean {
        var ok = false
        settings.update { s ->
            val next = app.fogwalk.domain.Marks.put(s.marks, mark)
            ok = next.any { it.id == mark.id }
            s.copy(marks = next)
        }
        return ok
    }

    fun dropMark(id: Long) {
        scope.launch { settings.update { s -> s.copy(marks = s.marks.filter { it.id != id }) } }
    }

    /** Sets out on an expedition of [tier] from where the walker stands; its camps then move onto paths if they can. */
    suspend fun buyExpedition(tier: Int): Bought = withContext(worker) {
        if (settings.now().expedition != null) return@withContext Bought.BUSY
        val fix = _live.value.fix?.takeIf { it.time > 0 } ?: return@withContext Bought.NO_FIX
        val now = System.currentTimeMillis()
        val x = Expeditions.plan(now, tier, fix.lat, fix.lon, today()) { a, b -> fog.exploredAround(a, b, 300.0) }
        if (!buy("expedition:$tier", Expeditions.tiers[tier].price)) return@withContext Bought.NO_GOLD
        settings.update { it.copy(expedition = x) }
        scope.launch {
            val ways = Paths.near(x.camps, 300) ?: return@launch
            val snapped = x.camps.map { (la, lo) -> Paths.snap(la, lo, ways, 300.0) ?: (la to lo) }
            settings.update { s ->
                val cur = s.expedition
                if (cur?.started != x.started) s
                else s.copy(expedition = cur.copy(camps = snapped.mapIndexed { i, p -> if (i < cur.reached) cur.camps[i] else p }))
            }
        }
        Bought.OK
    }

    fun dropExpedition() {
        scope.launch(worker) { settings.update { it.copy(expedition = null) } }
    }

    /** Reaches the expedition's next camp when the walk passes it; the last camp is the goal and gives its find. */
    private suspend fun expedite(x: Expedition, points: List<Pair<Double, Double>>, f: Fix) {
        val (lat, lon) = x.next ?: return
        val m = points.minOf { (la, lo) -> Grid.distance(la, lo, lat, lon) }
        if (m > Expeditions.REACH_M + min(f.accuracy.toDouble(), 20.0)) return
        val t = Expeditions.tiers[x.tier]
        val i = x.reached
        val dao = db.dao()
        if (i < x.camps.lastIndex) {
            if (dao.grant(Entry(Expeditions.campRef(x, i), f.time, 0, t.campXp)) != -1L) _events.tryEmit(GameEvent.Camp(i + 1, x.camps.size, t.campXp))
            settings.update { s -> s.expedition?.takeIf { it.started == x.started }?.let { s.copy(expedition = it.copy(reached = i + 1)) } ?: s }
            return
        }
        // The goal: a relic of the expedition's quality, its gold and experience shown as a find, and the shards.
        settings.update { s -> if (s.expedition?.started == x.started) s.copy(expedition = null) else s }
        dao.grant(Entry(Expeditions.shardsRef(x), f.time, 0, 0))
        val day = Instant.ofEpochMilli(f.time).atZone(zone()).toLocalDate().toEpochDay()
        val (relic, dup) = pickRelic(t.rarity, ownedRelics, x.started, Relics.openOn(day, lat))
        val find = Find(
            key = Expeditions.goalKey(x), at = f.time, rarity = t.rarity.ordinal, relic = relic.id, duplicate = dup,
            coins = t.coins + if (dup) Relics.dupeCoins(relic) else 0, xp = t.xp, lat = lat, lon = lon,
        )
        if (dao.insertFind(find) != -1L) {
            found(relic.id)
            _events.tryEmit(GameEvent.Opened(find))
            grantSets(f.time)
        }
    }

    /** Takes the gifts of the feast's lights lit and not yet taken (see [app.fogwalk.domain.Holiday]); returns how many. */
    suspend fun claimLights(): Int = withContext(worker) {
        ready.await()
        val dao = db.dao()
        val h = app.fogwalk.domain.Holiday
        val taken = h.taken(dao.ledger())
        val now = System.currentTimeMillis()
        var n = taken.size
        var got = 0
        for (day in h.lit(dao.days(), today())) {
            if (day in taken) continue
            if (dao.grant(h.gift(day, ++n, now)) != -1L) got++
        }
        got
    }

    /**
     * The New Year's Eve gift, once the eve's walk was long enough: gold and experience, the garland trail and the
     * fireworks burst, put on at once, and a legendary relic shown like a chest's, bursting in fireworks.
     */
    suspend fun claimNight(): Boolean = withContext(worker) {
        ready.await()
        val dao = db.dao()
        val h = app.fogwalk.domain.Holiday
        if (!h.nightReady(dao.days(), dao.ledger(), today())) return@withContext false
        val now = System.currentTimeMillis()
        // The ledger row only marks the night as taken: the gold and XP ride on the relic's find, so its chest shows them.
        if (dao.grant(Entry(h.NIGHT_REF, now, 0, 0)) == -1L) return@withContext false
        settings.update {
            it.copy(
                owned = it.owned + h.GARLAND + h.FIREWORKS,
                looks = it.looks + ("trail" to h.GARLAND.substringAfter(':')) + ("burst" to h.FIREWORKS.substringAfter(':')),
            )
        }
        giveRelic("ny:relic", Rarity.LEGENDARY, now, 2027L, h.NIGHT_COINS, h.NIGHT_XP)
        true
    }

    /** Opens what can be bought: a fog style, a boost or a shield. False when sparks run short. */
    suspend fun buy(item: String, price: Int): Boolean = withContext(worker) {
        val dao = db.dao()
        if (coins() < price) return@withContext false
        val now = System.currentTimeMillis()
        dao.grant(Entry("buy:$item:$now", now, -price, 0))
        true
    }

    companion object {
        /** Radius of ground revealed around each point of a walk. */
        const val REVEAL_M = 40.0
        /** Faster than this (m/s, about 30 km/h) is a vehicle. */
        const val MAX_SPEED = 8.5
        const val FILL_STEP = 8.0
        /** No day plausibly holds more steps; anything above is a glitch in some health app. */
        const val MAX_DAY_STEPS = 70_000L
        /** Worst accuracy, m, that may still place the day's shrine. */
        const val BEACON_ACCURACY = 1000f
        const val NEAR_M = 150.0
        /** Worst accuracy, m, an altar may be set with. */
        const val ALTAR_ACCURACY = 40f
    }
}
