package app.fogwalk.domain

/**
 * The walker's own marks on the map (#128, #104): a place to go to, or one worth coming back to, with a few words.
 * They change nothing in the game. [id] is the moment the mark was set; [color] is an index into the map's colours.
 */
data class Mark(val id: Long, val lat: Double, val lon: Double, val color: Int = 0, val words: String = "") {
    /** The words come last, so whatever is written in them stays whole. */
    fun encode() = "$id|$lat|$lon|$color|$words"

    companion object {
        fun decode(s: String): Mark? {
            val p = s.split("|", limit = 5)
            if (p.size != 5) return null
            return Mark(
                p[0].toLongOrNull() ?: return null, p[1].toDoubleOrNull() ?: return null, p[2].toDoubleOrNull() ?: return null,
                p[3].toIntOrNull() ?: 0, p[4],
            )
        }
    }
}

object Marks {
    const val MAX = 200
    const val WORDS_MAX = 80
    const val COLORS = 5

    /** [mark] set among [marks], or changed if it is there already; the list as it was once there are [MAX]. */
    fun put(marks: List<Mark>, mark: Mark): List<Mark> = when {
        marks.any { it.id == mark.id } -> marks.map { if (it.id == mark.id) mark else it }
        marks.size >= MAX -> marks
        else -> marks + mark
    }

    fun decode(set: Set<String>): List<Mark> = set.mapNotNull { Mark.decode(it) }.sortedBy { it.id }
}
