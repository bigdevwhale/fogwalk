package app.fogwalk.explore

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat

/**
 * One GPS subscription shared by the map screen and the walk service. Plain LocationManager, so it
 * works on phones without Google services. Positions go straight to the [Explorer].
 */
class LocationFeed(private val context: Context, private val explorer: Explorer, private val onActive: (Boolean) -> Unit = {}) {
    private val lm = context.getSystemService(LocationManager::class.java)
    private var users = 0
    // Every callback spelled out: before Android 11 the provider ones have no default body, and they are
    // called once a provider switched off at subscription is turned on.
    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) = deliver(location)
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) {}
    }

    fun permitted(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Main thread only. */
    fun acquire() {
        users++
        if (users == 1) {
            start()
            onActive(true)
        }
    }

    fun release() {
        if (users == 0) return
        users--
        if (users == 0) {
            lm.removeUpdates(listener)
            onActive(false)
        }
    }

    /** Called after the permission is granted while someone already holds the feed. */
    fun restart() {
        if (users == 0) return
        lm.removeUpdates(listener)
        start()
    }

    private fun start() {
        // Screenshot builds stand still on the demo street instead of following the phone.
        if (app.fogwalk.BuildConfig.DEMO) {
            val (lat, lon) = app.fogwalk.data.DemoSeed.here
            if (lat != 0.0) explorer.submit(Fix(lat, lon, 6f, System.currentTimeMillis(), bearing = 40f, simulated = true))
            return
        }
        if (!permitted()) return
        try {
            // Providers switched off count too: subscribed now, they start reporting the moment location is turned
            // on, without a restart of the app.
            val providers = lm.getProviders(false)
            if (LocationManager.GPS_PROVIDER in providers) {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, listener, Looper.getMainLooper())
            }
            // Network positions arrive at once indoors; they only place the dot until satellites answer.
            if (LocationManager.NETWORK_PROVIDER in providers) {
                lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 5000L, 0f, listener, Looper.getMainLooper())
            }
            val known = lm.getProviders(true).mapNotNull { lm.getLastKnownLocation(it) }
            val fresh = known.filter { age(it) < FRESH_MS }.minByOrNull { it.accuracy }
            if (fresh != null) {
                deliver(fresh)
            } else {
                // Woken indoors where neither satellites nor towers answer yet: last night's place still sets the
                // day's shrines and the dot, so the day can be planned from bed. Shown only, never walked on.
                known.filter { age(it) < PLACE_MS }.minByOrNull { age(it) }?.let { l ->
                    explorer.submit(Fix(l.latitude, l.longitude, if (l.hasAccuracy()) l.accuracy else 50f, System.currentTimeMillis(), gps = false))
                }
            }
        } catch (_: SecurityException) {
        } catch (_: IllegalArgumentException) {
        }
    }

    /**
     * How long ago the phone heard [l], by its own monotonic clock. The fix's own [Location.time] is the
     * receiver's satellite clock, which some chips get wrong by months or years: a walk once landed in
     * March 2028 and every later step was written into it.
     */
    private fun age(l: Location): Long = ((SystemClock.elapsedRealtimeNanos() - l.elapsedRealtimeNanos) / 1_000_000).coerceAtLeast(0)

    private fun deliver(l: Location) {
        explorer.submit(
            Fix(
                lat = l.latitude,
                lon = l.longitude,
                accuracy = if (l.hasAccuracy()) l.accuracy else 50f,
                time = System.currentTimeMillis() - age(l),
                bearing = if (l.hasBearing()) l.bearing else null,
                gps = l.provider == LocationManager.GPS_PROVIDER,
                speed = if (l.hasSpeed()) l.speed else null,
            )
        )
    }

    private companion object {
        /** A last known position this young is as good as a new one. */
        const val FRESH_MS = 10 * 60_000L
        /** One this young still places the day: a night's sleep, not a flight. */
        const val PLACE_MS = 12 * 3600_000L
    }
}
