package app.fogwalk.domain

/**
 * What gold buys for good beside the companions and the fog styles, for those whose gear is done (#109): the
 * trail a walk leaves, the stone monuments are cut from, a frame around the level
 * and how a chest bursts open. Looks only, nothing in the game goes faster for them.
 */
object Looks {
    /** A kind of look; [prefix] keys it in the owned set and in the chosen ones, [default] is had by all. */
    enum class Kind(val prefix: String, val default: String) {
        TRAIL("trail", "ink"),
        STONE("stone", "stone"),
        FRAME("frame", "plain"),
        BURST("burst", "confetti"),
    }

    /** [gift]: not sold, only given (the New Year's Eve looks, see [Holiday]). */
    data class Look(val kind: Kind, val id: String, val price: Int, val gift: Boolean = false) {
        val key get() = "${kind.prefix}:$id"
    }

    val all: List<Look> = listOf(
        Look(Kind.TRAIL, "ink", 0),
        Look(Kind.TRAIL, "gold", 300),
        Look(Kind.TRAIL, "ember", 450),
        Look(Kind.TRAIL, "frost", 450),
        Look(Kind.TRAIL, "fireflies", 700),
        Look(Kind.TRAIL, "paws", 900),
        Look(Kind.TRAIL, "garland", 0, gift = true),
        Look(Kind.STONE, "stone", 0),
        Look(Kind.STONE, "marble", 800),
        Look(Kind.STONE, "bronze", 1200),
        Look(Kind.STONE, "jade", 1500),
        Look(Kind.STONE, "obsidian", 2000),
        Look(Kind.STONE, "gold", 3000),
        Look(Kind.FRAME, "plain", 0),
        Look(Kind.FRAME, "silver", 300),
        Look(Kind.FRAME, "emerald", 500),
        Look(Kind.FRAME, "ruby", 700),
        Look(Kind.FRAME, "aurora", 1200),
        Look(Kind.BURST, "confetti", 0),
        Look(Kind.BURST, "coins", 400),
        Look(Kind.BURST, "petals", 500),
        Look(Kind.BURST, "snow", 500),
        Look(Kind.BURST, "stars", 700),
        Look(Kind.BURST, "embers", 700),
        Look(Kind.BURST, "fireworks", 0, gift = true),
    )

    fun of(kind: Kind): List<Look> = all.filter { it.kind == kind }

    fun owns(look: Look, owned: Set<String>) = (look.price == 0 && !look.gift) || look.key in owned

    /** Bought looks, the free ones aside, for the deeds. */
    fun bought(owned: Set<String>): Int = all.count { it.price > 0 && it.key in owned }

    /** [chosen] of [kind], or its default when nothing else is chosen. */
    fun chosen(chosen: Map<String, String>, kind: Kind): String = chosen[kind.prefix] ?: kind.default

    fun encode(chosen: Map<String, String>): Set<String> = chosen.map { (k, v) -> "$k:$v" }.toSet()

    fun decode(set: Set<String>): Map<String, String> =
        set.mapNotNull { e -> e.split(":").takeIf { it.size == 2 }?.let { (k, v) -> k to v } }.toMap()
}
