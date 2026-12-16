package app.fogwalk.ui.quests

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import app.fogwalk.ui.GameIcon
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Flare
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.fogwalk.R
import app.fogwalk.container
import app.fogwalk.data.Entry
import app.fogwalk.data.Units
import app.fogwalk.domain.Goal
import app.fogwalk.domain.Quest
import app.fogwalk.domain.Streaks
import app.fogwalk.ui.GameData
import app.fogwalk.ui.Go
import app.fogwalk.ui.MapFocus
import app.fogwalk.ui.Tab
import app.fogwalk.ui.components.Bar
import app.fogwalk.ui.components.SectionTitle
import app.fogwalk.ui.components.UCard
import app.fogwalk.ui.content
import app.fogwalk.ui.distanceOf
import app.fogwalk.ui.formatDistance
import app.fogwalk.ui.locale
import app.fogwalk.ui.map.CoinIcon
import app.fogwalk.ui.theme.U
import app.fogwalk.ui.theme.UType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.TextStyle

@Composable
fun QuestsTab(data: GameData, go: Go, focus: MutableStateFlow<MapFocus?>) {
    val context = LocalContext.current
    val imperial = data.settings.units == Units.IMPERIAL
    val now = LocalDateTime.now(data.zone)
    val left = java.time.Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay())
    // 0: today's errands, 1: the week's, 2: on the road (the companion, the Great Road and the satchel).
    var board by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0) }
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 24.dp),
    ) {
        // The notice board: what is asked of the walker, when it changes, and the streak at a glance.
        app.fogwalk.ui.components.Banner(R.drawable.banner_quests, Modifier.padding(top = 8.dp)) {
            val cream = Color(0xFFFFF6E0)
            Column(Modifier.align(Alignment.CenterStart).padding(start = 18.dp, end = 110.dp)) {
                Text(stringResource(R.string.quests_board).uppercase(), style = UType.Eyebrow.copy(color = cream.copy(alpha = 0.9f)))
                Text(stringResource(R.string.tab_quests), style = UType.Title.copy(color = cream))
                Spacer(Modifier.height(2.dp))
                Text(stringResource(R.string.quests_reset, left.toHours().toInt(), (left.toMinutes() % 60).toInt()), style = UType.Small.copy(color = cream.copy(alpha = 0.9f), fontSize = 13.sp))
            }
            Row(
                Modifier.align(Alignment.TopEnd).padding(10.dp).clip(CircleShape).background(U.c.surface.copy(alpha = 0.92f)).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GameIcon(Icons.Rounded.LocalFireDepartment, null, Modifier.size(18.dp), tint = if (data.streak.todayDone) U.c.flame else U.c.faint)
                Spacer(Modifier.width(4.dp))
                Text(data.streak.current.toString(), style = UType.Strong.copy(color = U.c.flame))
            }
        }
        Spacer(Modifier.height(10.dp))
        // Today's errands, the week's, or the road: one board at a time.
        Row(Modifier.clip(CircleShape).background(U.c.surface2).padding(3.dp)) {
            val dots = listOf(
                data.quests.any { data.claimable(it) },
                data.claimable(data.weekly) || data.oathKept,
                data.giftReady || data.satchel.isNotEmpty(),
            )
            listOf(R.string.quests_today, R.string.quests_week, R.string.on_the_road).forEachIndexed { w, label ->
                Row(
                    Modifier.clip(CircleShape).background(if (board == w) U.c.accent else Color.Transparent).clickable { board = w }.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(label), style = UType.Strong.copy(fontSize = 14.sp, color = if (board == w) Color.White else U.c.muted))
                    if (dots[w] && board != w) {
                        Spacer(Modifier.width(6.dp))
                        Box(Modifier.size(7.dp).clip(CircleShape).background(U.c.flame))
                    }
                }
            }
        }

        if (board == 2) {
            // What every walk counts toward, new ground or old.
            Spacer(Modifier.height(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                RoadCard(data, go)
                SatchelCard(data)
                PalCard(data, go)
            }
            return@Column
        }

        if (board == 1) {
            data.event?.let { EventCard(it, data.today) }
            SectionTitle(stringResource(R.string.quests_week_quest))
            QuestCard(data.weekly, data, imperial, weekly = true)
            SectionTitle(stringResource(R.string.oath_title))
            OathCard(data, imperial)
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.caches_refill), style = UType.Muted, modifier = Modifier.padding(horizontal = 4.dp))
            return@Column
        }

        if (app.fogwalk.domain.Holiday.shown(data.today)) HolidayCard(data, imperial)
        StreakCard(data)

        SectionTitle(stringResource(R.string.quests_daily))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            data.quests.forEach { q ->
                val shrine = data.settings.shrines.takeIf { it.day == data.today }?.let { sd ->
                    val fix = context.container.explorer.live.value.fix
                    sd.target(fix?.lat, fix?.lon)
                }
                QuestCard(q, data, imperial, onShow = if (q.goal == Goal.BEACON && shrine != null) {
                    {
                        focus.value = MapFocus(shrine.lat, shrine.lon, 16.0)
                        go.tab(Tab.MAP)
                    }
                } else null)
            }
        }
    }
}

/** The week's event: what it bends and how long it lasts. */
@Composable
private fun EventCard(e: app.fogwalk.domain.WeekEvent, today: Long) {
    val (art, title, text) = when (e) {
        app.fogwalk.domain.WeekEvent.CLEAR_SKY -> Triple(R.drawable.ui_sun, R.string.event_clear, R.string.event_clear_text)
        app.fogwalk.domain.WeekEvent.GOLD_RUSH -> Triple(R.drawable.ui_pouch, R.string.event_gold, R.string.event_gold_text)
        app.fogwalk.domain.WeekEvent.STARFALL -> Triple(R.drawable.ui_star, R.string.event_starfall, R.string.event_starfall_text)
        app.fogwalk.domain.WeekEvent.PILGRIMS -> Triple(R.drawable.shrine_gold, R.string.event_pilgrims, R.string.event_pilgrims_text)
        app.fogwalk.domain.WeekEvent.CURIOS -> Triple(R.drawable.ui_cabinet, R.string.event_curios, R.string.event_curios_text)
        app.fogwalk.domain.WeekEvent.CRAFTSMEN -> Triple(R.drawable.relic_hourglass, R.string.event_craftsmen, R.string.event_craftsmen_text)
    }
    val left = app.fogwalk.domain.WeekEvents.daysLeft(today)
    Spacer(Modifier.height(14.dp))
    UCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).clip(CircleShape).background(U.c.goldSoft), contentAlignment = Alignment.Center) {
                app.fogwalk.ui.ArtImage(art, Modifier.size(40.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.event_of_week).uppercase(), style = UType.Eyebrow.copy(color = U.c.gold))
                Text(stringResource(title), style = UType.Strong.copy(fontSize = 17.sp))
                Text(stringResource(text), style = UType.Muted)
                Spacer(Modifier.height(4.dp))
                Text(pluralStringResource(R.plurals.event_left, left, left), style = UType.Small)
            }
        }
    }
}

@Composable
private fun StreakCard(data: GameData) {
    val st = data.streak
    val l = locale()
    Spacer(Modifier.height(18.dp))
    UCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).clip(CircleShape).background(if (st.todayDone) U.c.flameSoft else U.c.surface2), contentAlignment = Alignment.Center) {
                GameIcon(Icons.Rounded.LocalFireDepartment, null, Modifier.size(32.dp), tint = if (st.current > 0) U.c.flame else U.c.faint)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(pluralStringResource(R.plurals.day_streak, st.current, st.current), style = UType.Title.copy(fontSize = 22.sp))
                Text(
                    if (st.todayDone) stringResource(R.string.streak_safe) else stringResource(R.string.streak_need, Streaks.CELLS),
                    style = UType.Muted,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        // The last seven days, today on the right.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            for (i in 6 downTo 0) {
                val d = data.today - i
                val row = data.days.lastOrNull { it.day == d }
                val on = Streaks.active(row)
                val shielded = d in data.settings.shielded
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(34.dp).clip(CircleShape)
                            .background(if (on) U.c.flame else if (shielded) U.c.skySoft else U.c.surface2)
                            .then(if (i == 0) Modifier.border(2.dp, U.c.flame.copy(alpha = 0.5f), CircleShape) else Modifier),
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            on -> GameIcon(Icons.Rounded.Check, null, Modifier.size(18.dp), tint = Color.White)
                            shielded -> GameIcon(Icons.Rounded.Shield, null, Modifier.size(16.dp), tint = U.c.sky)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(LocalDate.ofEpochDay(d).dayOfWeek.getDisplayName(TextStyle.NARROW_STANDALONE, l), style = UType.Small)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            GameIcon(Icons.Rounded.Shield, null, Modifier.size(16.dp), tint = U.c.sky)
            Spacer(Modifier.width(6.dp))
            Text(
                pluralStringResource(R.plurals.shields, data.settings.shields, data.settings.shields) + " · " + stringResource(R.string.best_streak, st.best),
                style = UType.Muted,
            )
        }
    }
}

@Composable
private fun QuestCard(q: Quest, data: GameData, imperial: Boolean, weekly: Boolean = false, onShow: (() -> Unit)? = null) {
    val context = LocalContext.current
    val c = content()
    val progress = data.progress(q)
    val done = progress >= q.target
    val claimed = q.ref in data.claimed
    val (icon, color, soft) = when (q.goal) {
        Goal.CELLS -> Triple(Icons.Rounded.TravelExplore, U.c.accent, U.c.accentSoft)
        Goal.METERS -> Triple(Icons.AutoMirrored.Rounded.DirectionsWalk, U.c.sage, U.c.sageSoft)
        Goal.CACHES -> Triple(Icons.Rounded.Inventory2, U.c.gold, U.c.goldSoft)
        Goal.RARE -> Triple(Icons.Rounded.AutoAwesome, U.c.violet, U.c.violetSoft)
        Goal.BEACON -> Triple(Icons.Rounded.Flare, U.c.flame, U.c.flameSoft)
    }
    UCard(onClick = onShow) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(52.dp).clip(CircleShape).background(soft), contentAlignment = Alignment.Center) {
                GameIcon(icon, null, Modifier.size(34.dp), tint = if (claimed) U.c.faint else color)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(c.quest(q, app.fogwalk.ui.imperialUnits()), style = UType.Strong.copy(fontSize = 15.sp))
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CoinIcon(Modifier.size(12.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("${q.coins}", style = UType.Small.copy(color = U.c.gold))
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.plus_xp, q.xp), style = UType.Small.copy(color = U.c.accent))
                    if (weekly && !done && !claimed) {
                        Spacer(Modifier.width(10.dp))
                        Text(stringResource(R.string.days_left, 7 - Math.floorMod(data.today + 3, 7L).toInt()), style = UType.Small)
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            when {
                claimed -> Box(Modifier.size(36.dp).clip(CircleShape).background(U.c.accentSoft), contentAlignment = Alignment.Center) {
                    GameIcon(Icons.Rounded.Check, stringResource(R.string.done), Modifier.size(20.dp), tint = U.c.accent)
                }
                done -> Text(
                    stringResource(R.string.claim),
                    style = UType.Button.copy(color = U.c.onAccent),
                    modifier = Modifier.clip(CircleShape).background(U.c.accent).clickable {
                        val container = context.container
                        container.scope.launch { container.db.dao().grant(Entry(q.ref, System.currentTimeMillis(), q.coins, q.xp)) }
                    }.padding(horizontal = 16.dp, vertical = 9.dp),
                )
            }
        }
        if (!claimed && q.goal != Goal.BEACON) {
            Spacer(Modifier.height(12.dp))
            Bar(progress.toFloat() / q.target, color = color, track = soft)
            Spacer(Modifier.height(4.dp))
            Text(
                if (q.goal == Goal.METERS) distanceOf(progress.toDouble(), q.target.toDouble(), imperial)
                else "${progress.coerceAtMost(q.target)} / ${q.target}",
                style = UType.Small,
            )
        } else if (!claimed && onShow != null) {
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.show_on_map), style = UType.Small.copy(color = U.c.flame))
        }
    }
}

/**
 * Winter lights (see [app.fogwalk.domain.Holiday]): a light on the tree for every day of December that kept the
 * streak, the gifts of those not taken yet, and New Year's Eve with its walk and its gift.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun HolidayCard(data: GameData, imperial: Boolean) {
    val h = app.fogwalk.domain.Holiday
    val container = LocalContext.current.container
    val lit = h.lit(data.days, data.today).toSet()
    val taken = h.taken(data.ledger)
    val waiting = lit.count { it !in taken }
    val eve = data.days.firstOrNull { it.day == h.NIGHT }?.meters ?: 0.0
    val nightTaken = data.ledger.any { it.ref == h.NIGHT_REF }
    Spacer(Modifier.height(14.dp))
    UCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).clip(CircleShape).background(U.c.skySoft), contentAlignment = Alignment.Center) {
                app.fogwalk.ui.ArtImage(R.drawable.ui_snowflake, Modifier.size(40.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.holiday_eyebrow).uppercase(), style = UType.Eyebrow.copy(color = U.c.gold))
                Text(stringResource(R.string.holiday_title), style = UType.Strong.copy(fontSize = 17.sp))
                Text(
                    stringResource(R.string.holiday_text, h.LIGHT_COINS, h.LIGHT_XP, h.SHARDS_EVERY, h.LIGHT_SHARDS),
                    style = UType.Muted,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        // The tree's lights, a day each: lit in gold, today ringed, days still to come faint.
        androidx.compose.foundation.layout.FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (i in 0 until h.LIGHTS) {
                val day = h.FIRST + i
                val on = day in lit
                Box(
                    Modifier.size(24.dp).clip(CircleShape)
                        .background(if (on) U.c.gold else if (day < data.today) U.c.surface2 else U.c.surface2.copy(alpha = 0.5f))
                        .then(if (day == data.today) Modifier.border(2.dp, U.c.flame, CircleShape) else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    Text((i + 1).toString(), style = UType.Small.copy(fontSize = 10.sp, color = if (on) Color.White else U.c.faint))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.holiday_lit, lit.size, h.LIGHTS), style = UType.Small)
        if (waiting > 0) {
            Spacer(Modifier.height(10.dp))
            app.fogwalk.ui.components.PrimaryButton(
                pluralStringResource(R.plurals.holiday_take, waiting, waiting),
                { container.scope.launch { container.explorer.claimLights() } },
                Modifier.fillMaxWidth(), color = U.c.gold, icon = Icons.Rounded.AutoAwesome,
            )
        }
        // New Year's Eve.
        Spacer(Modifier.height(14.dp))
        Text(stringResource(R.string.holiday_night), style = UType.Strong)
        Spacer(Modifier.height(2.dp))
        val need = app.fogwalk.ui.nightDistance(imperial)
        when {
            nightTaken -> Text(stringResource(R.string.holiday_night_taken), style = UType.Muted)
            data.today < h.NIGHT -> {
                val left = (h.NIGHT - data.today).toInt()
                Text(stringResource(R.string.holiday_night_text, need, h.NIGHT_COINS, h.NIGHT_XP), style = UType.Muted)
                Spacer(Modifier.height(4.dp))
                Text(pluralStringResource(R.plurals.holiday_night_in, left, left), style = UType.Strong, color = U.c.flame)
            }
            data.today == h.NIGHT || eve >= h.NIGHT_M -> {
                Text(stringResource(R.string.holiday_night_text, need, h.NIGHT_COINS, h.NIGHT_XP), style = UType.Muted)
                Spacer(Modifier.height(6.dp))
                Bar((eve / h.NIGHT_M).toFloat().coerceIn(0f, 1f), Modifier.fillMaxWidth().height(6.dp))
                Spacer(Modifier.height(4.dp))
                Text(formatDistance(LocalContext.current, eve, imperial, down = true) + " / " + need, style = UType.Small)
                if (eve >= h.NIGHT_M) {
                    Spacer(Modifier.height(10.dp))
                    app.fogwalk.ui.components.PrimaryButton(
                        stringResource(R.string.holiday_night_take),
                        { container.scope.launch { container.explorer.claimNight() } },
                        Modifier.fillMaxWidth(), color = U.c.flame, icon = Icons.Rounded.AutoAwesome,
                    )
                }
            }
            else -> Text(stringResource(R.string.holiday_night_missed, need), style = UType.Muted)
        }
    }
}
