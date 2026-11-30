package app.fogwalk.ui.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import app.fogwalk.R

/** The painted figures of the map: companions (#41), monuments (#50) and altars (#80), decoded once and kept. */
class Sprites(private val context: Context) {
    private val cache = HashMap<String, Bitmap?>()

    operator fun get(name: String): Bitmap? = synchronized(cache) {
        cache.getOrPut(name) { ids[name]?.let { BitmapFactory.decodeResource(context.resources, it) } }
    }

    companion object {
        /** The sprite name of a monument of [tier] cut from [stone]; the hewn stone is the first painting. */
        fun monument(stone: String, tier: Int): String = if (stone == "stone") "monument_$tier" else "monument_${stone}_$tier"

        /** Named in code, so resource shrinking keeps them. */
        val ids = mapOf(
            "companion_hedgehog" to R.drawable.companion_hedgehog,
            "companion_cat" to R.drawable.companion_cat,
            "companion_fox" to R.drawable.companion_fox,
            "companion_owl" to R.drawable.companion_owl,
            "companion_elder" to R.drawable.companion_elder,
            "companion_granny" to R.drawable.companion_granny,
            "monument_1" to R.drawable.monument_1,
            "monument_2" to R.drawable.monument_2,
            "monument_3" to R.drawable.monument_3,
            "monument_4" to R.drawable.monument_4,
            // The same four monuments painted in each stone of the finery room (#109).
            "monument_marble_1" to R.drawable.monument_marble_1,
            "monument_marble_2" to R.drawable.monument_marble_2,
            "monument_marble_3" to R.drawable.monument_marble_3,
            "monument_marble_4" to R.drawable.monument_marble_4,
            "monument_bronze_1" to R.drawable.monument_bronze_1,
            "monument_bronze_2" to R.drawable.monument_bronze_2,
            "monument_bronze_3" to R.drawable.monument_bronze_3,
            "monument_bronze_4" to R.drawable.monument_bronze_4,
            "monument_jade_1" to R.drawable.monument_jade_1,
            "monument_jade_2" to R.drawable.monument_jade_2,
            "monument_jade_3" to R.drawable.monument_jade_3,
            "monument_jade_4" to R.drawable.monument_jade_4,
            "monument_obsidian_1" to R.drawable.monument_obsidian_1,
            "monument_obsidian_2" to R.drawable.monument_obsidian_2,
            "monument_obsidian_3" to R.drawable.monument_obsidian_3,
            "monument_obsidian_4" to R.drawable.monument_obsidian_4,
            "monument_gold_1" to R.drawable.monument_gold_1,
            "monument_gold_2" to R.drawable.monument_gold_2,
            "monument_gold_3" to R.drawable.monument_gold_3,
            "monument_gold_4" to R.drawable.monument_gold_4,
            "flag_camp" to R.drawable.flag_camp,
            "flag_goal" to R.drawable.flag_goal,
            "chest_unknown" to app.fogwalk.ui.Art.chest(null),
            "altar" to app.fogwalk.ui.Art.ALTAR,
        ) + app.fogwalk.domain.Rarity.entries.associate { "chest_${it.ordinal}" to app.fogwalk.ui.Art.chest(it) } +
            app.fogwalk.domain.ShrineKind.entries.associate { "shrine_${it.name}" to app.fogwalk.ui.Art.shrine(it) }
    }
}
