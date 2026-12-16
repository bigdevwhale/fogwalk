package app.fogwalk.content

import app.fogwalk.domain.Badge
import app.fogwalk.domain.Goal
import app.fogwalk.domain.Quest
import app.fogwalk.domain.Rarity

object ContentEn : Content {
    override fun rarity(r: Rarity) = when (r) {
        Rarity.COMMON -> "Common"
        Rarity.RARE -> "Rare"
        Rarity.EPIC -> "Epic"
        Rarity.LEGENDARY -> "Legendary"
    }

    override fun relicOf(r: Rarity) = when (r) {
        Rarity.COMMON -> "a common relic"
        Rarity.RARE -> "a rare relic"
        Rarity.EPIC -> "an epic relic"
        Rarity.LEGENDARY -> "a legendary relic"
    }

    private val relics = mapOf(
        "compass" to ("Brass Compass" to "Its needle wavers toward places you have never been."),
        "boots" to ("Worn Boots" to "Someone walked a thousand streets in these. Now it's your turn."),
        "lantern" to ("Tin Lantern" to "Lit once, it never quite goes out."),
        "staff" to ("Walking Staff" to "Carved with the initials of every owner. There's room for yours."),
        "flask" to ("Water Flask" to "Always cool, however long the road."),
        "rope" to ("Coil of Rope" to "Forty feet of good hemp and a knot no one can untie."),
        "torn_map" to ("Torn Map" to "Half a city. The other half is out there somewhere."),
        "sea_chart" to ("Sea Chart" to "Coastlines drawn by a sailor who never saw them."),
        "star_chart" to ("Star Chart" to "Constellations that only appear above unexplored streets."),
        "city_plan" to ("City Plan" to "Every alley marked, every name misspelled."),
        "treasure_map" to ("Treasure Map" to "The X keeps moving. Probably on purpose."),
        "nowhere_map" to ("Map of Nowhere" to "Blank paper that slowly fills as you walk."),
        "watch" to ("Pocket Watch" to "Runs fast when you rest and slow when you wander."),
        "spyglass" to ("Spyglass" to "Look through it and the fog thins a little."),
        "music_box" to ("Music Box" to "Plays a tune from the street where it was found."),
        "hourglass" to ("Hourglass" to "The sand falls upward on long walks."),
        "quill" to ("Cartographer's Quill" to "It draws the roads before you reach them."),
        "snow_globe" to ("Snow Globe" to "A tiny town inside. The lights are on."),
        "moonstone" to ("Moonstone" to "Glows faintly when the moon is up and you are out."),
        "amber" to ("Amber Drop" to "A tiny map is trapped inside, older than any city."),
        "pearl" to ("River Pearl" to "Found where a river once ran under the street."),
        "fossil" to ("Fossil Shell" to "This was the seabed. Now it's your neighbourhood."),
        "geode" to ("Geode" to "Plain outside, a whole cave of crystals within."),
        "meteorite" to ("Meteorite Shard" to "Fell from the sky to be found by a walker."),
        "dragon_scale" to ("Dragon Scale" to "Warm to the touch. Don't ask where the dragon is."),
        "phoenix_feather" to ("Phoenix Feather" to "Burns without heat and never turns to ash."),
        "mermaid_comb" to ("Mermaid's Comb" to "Smells of salt, though the sea is far away."),
        "griffin_claw" to ("Griffin Claw" to "Points north, as all good griffins do."),
        "unicorn_hair" to ("Unicorn Hair" to "A single silver strand that hums in the wind."),
        "kraken_ink" to ("Kraken Ink" to "Write a street's name in it and you'll never forget the way."),
        "tram_ticket" to ("Old Tram Ticket" to "Punched for a line that was taken up long ago. The tram still stops for it."),
        "sealed_letter" to ("Sealed Letter" to "Addressed to a street that no map remembers."),
        "door_knocker" to ("Lion Door Knocker" to "Knock twice and a door you passed every day opens a little wider."),
        "weathervane" to ("Rooster Weathervane" to "Turns toward wherever the mist is thinnest."),
        "cobblestone" to ("First Cobblestone" to "Laid when the town was young. It remembers every footstep."),
        "gargoyle" to ("Rooftop Gargoyle" to "Watched the square for three hundred years and finally came down to see it."),
        "mist_vial" to ("Bottled Mist" to "A breath of the fog, corked. It swirls when you are close to something new."),
        "fog_horn" to ("Fog Horn" to "One long note, and the mist steps back to listen."),
        "mist_moth" to ("Silver Moth" to "Flies only in the fog, and always toward a light you have not seen yet."),
        "mist_veil" to ("Veil of Mist" to "Light as breath. Wear it and the fog takes you for one of its own."),
        "footprint_stone" to ("Stone of the First Step" to "Bears a footprint the size of yours. No one remembers whose."),
        "mist_heart" to ("Heart of the Mist" to "The fog was waiting for someone to find this. It beats when you walk."),
        "comet_tail" to ("Comet Tail" to "A wisp of light caught on the way past Earth."),
        "star_seed" to ("Star Seed" to "Plant it in the dark and something will grow."),
        "sun_coin" to ("Sun Coin" to "Minted at noon on the longest day of the year."),
        "moon_key" to ("Moon Key" to "Opens a door that only exists after midnight."),
        "aurora_ribbon" to ("Aurora Ribbon" to "Green and violet, it moves on its own."),
        "void_pearl" to ("Void Pearl" to "Holds the dark between the stars. The rarest thing a walker finds."),
        "frost_bell" to ("Frost Bell" to "Rings only when it is cold enough to see your breath."),
        "icicle_wand" to ("Icicle Wand" to "Never melts in the hand that found it."),
        "yule_candle" to ("Yule Candle" to "Burns the whole long night and is whole again by morning."),
        "sleigh_bell" to ("Sleigh Bell" to "Somewhere far off, a sleigh answers."),
        "frost_rose" to ("Frost Rose" to "Blooms on window panes, but this one came loose."),
        "winter_crown" to ("Crown of Midwinter" to "Worn by whoever walks the longest night to its end."),
        "first_bud" to ("First Bud" to "The first green of the year, tucked into a pocket."),
        "nest_egg" to ("Nest Egg" to "Speckled blue and still warm."),
        "rain_flute" to ("Rain Flute" to "Play it and the puddles hum along."),
        "thaw_stone" to ("Thaw Stone" to "Ice gives way wherever it is set down."),
        "cuckoo_clock" to ("Cuckoo Clock" to "Calls the hour of the first warm day, and is never wrong."),
        "dryad_seed" to ("Dryad's Seed" to "A whole wood sleeps in it, waiting for spring."),
        "sunhat" to ("Straw Sunhat" to "Always a little shade, wherever the road runs."),
        "firefly_jar" to ("Jar of Fireflies" to "Let them out at dusk; they always come back."),
        "shell_horn" to ("Shell Horn" to "Blow it in the city and hear the sea."),
        "honey_jar" to ("Wild Honey" to "Gathered from every flower on your summer walks."),
        "midsummer_fern" to ("Midsummer Fern" to "Flowers once a year, on the shortest night."),
        "solstice_mirror" to ("Solstice Mirror" to "Holds the light of the longest day and gives it back in winter."),
        "maple_leaf" to ("Crimson Leaf" to "Pressed between the pages of an old atlas."),
        "acorn" to ("Golden Acorn" to "An oak would grow from it, if gold could grow."),
        "harvest_sickle" to ("Harvest Sickle" to "Cuts the mist like wheat."),
        "lantern_gourd" to ("Lantern Gourd" to "A grin carved by no one, lit by nothing."),
        "crane_feather" to ("Crane Feather" to "Dropped by the last flock heading south."),
        "hearth_ember" to ("Hearth Ember" to "A coal from the first fire of autumn. It keeps every walker warm."),
        "mittens" to ("Patterned Mittens" to "Knitted by a grandmother you never met. They warm the hands and the road."),
        "tea_glass" to ("Tea in a Silver Holder" to "Never cools, however long the walk. It smells of a long-distance train."),
        "wolf_fang" to ("Wolf Fang" to "Given by the pack leader to one who did not fear the January night."),
        "wooden_sled" to ("Wooden Sled" to "It pulls itself uphill. Downhill too, of course."),
        "silver_wolf" to ("Silver Wolf" to "Howls at the moon whenever an unwalked street is near."),
        "wolf_moon" to ("The Wolf Moon" to "The first full moon of the year. By its light the mist is seen right through."),
        "valenki" to ("Felt Valenki" to "Neither snowdrift nor slush nor a long road troubles the feet in these."),
        "bagel_string" to ("String of Bagels" to "From the fair. There is always one more bagel than you have eaten."),
        "straw_doll" to ("Straw Doll" to "Burnt to see winter off. This one was spared, and waits for spring with you."),
        "carousel_horse" to ("Carousel Horse" to "Stepped off the fairground carousel and now gallops round your block."),
        "blizzard_jar" to ("Blizzard in a Jar" to "A February storm under the lid. Open it only if you are bored."),
        "sun_wheel" to ("Sun Wheel" to "Rolled downhill to call the sun back. The sun always comes."),
        "paper_boat" to ("Paper Boat" to "Sails the first stream of spring toward places you have never been."),
        "mimosa" to ("Sprig of Mimosa" to "A fluffy sun in your pocket. It smells of March even in November."),
        "starling_house" to ("Starling House" to "Nailed together for the day the starlings return. The tenants are on their way."),
        "thaw_drop" to ("Drop of the Thaw" to "The first drip from the roof, caught in flight. It rings like spring."),
        "lark_whistle" to ("Lark Whistle" to "Whistle on it and the larks bring spring on their wings."),
        "equinox_scales" to ("Equinox Scales" to "Day on one pan, night on the other, and the two in perfect balance."),
        "rubber_boots" to ("Rubber Boots" to "Made for puddles. The deeper the puddle, the merrier the step."),
        "umbrella" to ("Red Umbrella" to "Opens by itself a moment before the rain."),
        "painted_egg" to ("Painted Egg" to "Its pattern changes every year, and is always about a road."),
        "tin_rocket" to ("Tin Rocket" to "Clockwork, with portholes. It remembers when people first flew to the stars."),
        "jester_mask" to ("Jester's Mask" to "On the first of April everyone believes it. Even the mist."),
        "rainbow_prism" to ("Rainbow Prism" to "Catches the April light and splits it into seven roads."),
        "may_beetle" to ("May Beetle" to "Hums like a tiny tractor. It comes back every May."),
        "dandelion" to ("Dandelion Clock" to "Blow, and the seeds fly off down streets you have yet to see."),
        "lily_of_valley" to ("Lily of the Valley" to "It rings very softly. Only those on foot can hear it."),
        "nightingale_feather" to ("Nightingale Feather" to "Dropped on a May night when the nightingale sang until dawn."),
        "blossom_fan" to ("Cherry Blossom Fan" to "Wave it and petals drift down the street."),
        "lucky_lilac" to ("Lucky Lilac" to "A flower with five petals. Find one, and a wish comes true."),
        "strawberry_basket" to ("Basket of Wild Strawberries" to "Picked at the edge of a wood no map shows."),
        "bridge_rivet" to ("Drawbridge Rivet" to "Saw every white night. Without it, the bridge never closed again."),
        "scarlet_sail" to ("Ship with Scarlet Sails" to "Sails in for those who know how to wait."),
        "sundial" to ("Sundial" to "In June they do not stop even at night."),
        "glass_swan" to ("Glass Swan" to "Blown by a master on a white night. It glows while the sun will not set."),
        "dawn_locket" to ("Locket of Two Dawns" to "Dusk and daybreak met inside it, and stayed."),
        "kite" to ("Paper Kite" to "Rises above the mist and shows the way."),
        "linden_blossom" to ("Linden Blossom" to "Smells of a July evening and honey. It soothes tired feet."),
        "storm_glass" to ("Storm Glass" to "Its crystals know of a storm a day before it comes."),
        "dragonfly_brooch" to ("Dragonfly Brooch" to "Its enamel wings tremble near water."),
        "thunder_stone" to ("Thunderstone" to "They say these fall from the sky with the lightning. This one still sparks."),
        "ball_lightning" to ("Ball Lightning" to "Tame, though not entirely. It lights the way in the darkest storm."),
        "sunflower" to ("Sunflower" to "Turns to follow the sun, and on a grey day it follows you."),
        "fishing_float" to ("Fishing Float" to "Bobs under whenever something interesting is biting nearby."),
        "water_lily" to ("Water Lily" to "Opens only on still water, and for quiet people."),
        "perseid_shard" to ("Perseid Shard" to "August's shower of stars dropped it right on the pavement."),
        "youth_apple" to ("Apple of Youth" to "Take a bite and your legs are twenty again. For a while."),
        "wish_star" to ("Wishing Star" to "Caught in a net on an August night. Its wish is still unmade."),
        "rowan_beads" to ("Rowan-Berry Beads" to "Strung on the first day of September. They keep bad roads away."),
        "chestnut" to ("Horse Chestnut" to "Glossy as a new shoe. You want to keep it in your pocket."),
        "gossamer" to ("Gossamer Thread" to "Drifts on the wind and catches only on the happy."),
        "school_globe" to ("School Globe" to "It has every country, and one that is found nowhere else."),
        "golden_spider" to ("Golden Spider" to "Weaves its web from the last warm rays."),
        "summer_spindle" to ("Spindle of the Late Summer" to "Summer is wound on it. Draw out a thread and a warm day returns."),
        "porcini" to ("Porcini" to "Found where no one was looking. Like all the best things."),
        "thermos" to ("Old Thermos" to "Hot tea for any walk, even the longest."),
        "owl_feather" to ("Owl Feather" to "It falls without a sound. Your steps grow quieter with it."),
        "hunting_horn" to ("Hunting Horn" to "Sounds in the October wood, and echoes answer from unexplored streets."),
        "will_o_wisp" to ("Will-o'-the-Wisp" to "Caught in a lantern. It pulls toward where the mist is thickest."),
        "leshy_crown" to ("The Leshy's Crown" to "The master of the wood gave it to one who never once got lost."),
        "woolly_scarf" to ("Striped Scarf" to "Exactly one walk long. A little longer every time."),
        "bird_feeder" to ("Bird Feeder" to "Hung out on Titmouse Day. You have had feathered friends ever since."),
        "ice_skate" to ("Old Ice Skate" to "Remembers the first ice on the pond, and who fell first."),
        "titmouse" to ("Little Titmouse" to "Painted wood. It whistles when the snow begins."),
        "frozen_leaf" to ("Leaf in Ice" to "The last leaf of autumn, caught by the first frost."),
        "first_snowflake" to ("The First Snowflake" to "Fell before all the others and never melted."),
        "tangerine" to ("Tangerine" to "Smells of the holidays before it is even peeled."),
        "glass_bauble" to ("Glass Bauble" to "It reflects a tree that is not there yet."),
        "nutcracker" to ("Nutcracker" to "Stands guard until New Year. And a little after."),
        "gingerbread_house" to ("Gingerbread House" to "Its windows are lit though no one lives inside. Or does someone?"),
        "midnight_clock" to ("Midnight Clock" to "Its hands stopped a minute to midnight. They wait for you to make a wish."),
        "tree_star" to ("Tree-Top Star" to "Shines over every tree at once. And over your town as well."),
    )

    override fun relicName(id: String) = relics[id]?.first ?: id
    override fun relicLore(id: String) = relics[id]?.second ?: ""

    override fun setName(set: String) = when (set) {
        "winter" -> "Midwinter Hoard"
        "spring" -> "Gifts of the Thaw"
        "summer" -> "Midsummer Treasures"
        "autumn" -> "Harvest Relics"
        "wayfarer" -> "Wayfarer's Pack"
        "maps" -> "Maps of Old"
        "curios" -> "Wizard's Curios"
        "stones" -> "Gems of the Deep"
        "myths" -> "Beasts of Legend"
        "town" -> "Old Town Finds"
        "mist" -> "Gifts of the Mist"
        "stars" -> "Gifts of the Heavens"
        "jan" -> "The Wolf Moon"
        "feb" -> "The Snow Moon"
        "mar" -> "The Thaw Moon"
        "apr" -> "The Pink Moon"
        "may" -> "The Flower Moon"
        "jun" -> "The Strawberry Moon"
        "jul" -> "The Thunder Moon"
        "aug" -> "The Starfall Moon"
        "sep" -> "The Harvest Moon"
        "oct" -> "The Hunter's Moon"
        "nov" -> "The Frost Moon"
        "dec" -> "The Cold Moon"
        else -> "Gifts of the Heavens"
    }

    override fun setTitle(set: String) = when (set) {
        "winter" -> "Frostwalker"
        "spring" -> "Herald of Spring"
        "summer" -> "Child of the Sun"
        "autumn" -> "Harvest Keeper"
        "wayfarer" -> "Seasoned Wayfarer"
        "maps" -> "Keeper of Maps"
        "curios" -> "Apprentice of Wonders"
        "stones" -> "Delver of the Deep"
        "myths" -> "Dragonfriend"
        "town" -> "Keeper of the Old Town"
        "mist" -> "Mistwalker"
        "stars" -> "Child of the Stars"
        "jan" -> "Wolf-Moon Walker"
        "feb" -> "Reveller of the Snow Moon"
        "mar" -> "Spring-Caller"
        "apr" -> "April's Jester"
        "may" -> "Friend of Nightingales"
        "jun" -> "Keeper of the White Nights"
        "jul" -> "Storm-Tamer"
        "aug" -> "Wish-Catcher"
        "sep" -> "Spinner of Summer"
        "oct" -> "Friend of the Leshy"
        "nov" -> "Greeter of the First Snow"
        "dec" -> "Keeper of Midnight"
        else -> "Child of the Stars"
    }

    override fun seasonName(set: String) = when (set) {
        "winter" -> "Winter"
        "spring" -> "Spring"
        "summer" -> "Summer"
        else -> "Autumn"
    }

    private val arms = listOf(
        "Tower", "Anchor", "Oak", "Ship", "Key", "Star", "Crescent", "Sun", "Rose", "Leaf", "Flame", "Gem",
        "Wolf", "Bell", "Spring", "Thunderbolt", "Mountain", "Hearth", "Bee", "Pinewood", "Cloud", "Snowflake", "Wave", "Lantern",
    )

    override fun armName(arm: Int) = arms[arm.coerceIn(0, arms.size - 1)]

    private val ranks = listOf("Wanderer", "Squire", "Ranger", "Pathfinder", "Cartographer", "Knight-Errant", "Lorekeeper", "Legend of the Realm")
    override fun rank(index: Int) = ranks[index.coerceIn(0, ranks.size - 1)]

    private val adjectives = listOf(
        "Whispering", "Silent", "Golden", "Hidden", "Misty", "Amber", "Sleeping", "Windy",
        "Crooked", "Lantern", "Silver", "Elder", "Mossy", "Copper", "Quiet", "Wandering",
        "Velvet", "Moonlit", "Echoing", "Forgotten", "Northern", "Distant", "Starry", "Sunlit",
    )
    private val nouns = listOf(
        "Hollow", "Grove", "Reach", "Heights", "Gate", "Market", "Harbour", "Bend",
        "Meadow", "Crossing", "Garden", "Ridge", "Keep", "Hills", "Court", "Steps",
        "Fields", "Corner", "Wharf", "Square", "Lanes", "Terrace", "Woods", "Vale",
    )

    override fun sectorName(sector: Long): String {
        val (a, n) = Content.sectorWords(sector, adjectives.size, nouns.size)
        return "${adjectives[a]} ${nouns[n]}"
    }

    /** Deed titles by group, one per tier. */
    private val titles = mapOf(
        "km" to listOf("First Steps", "Stretching the Legs", "Morning Stroll", "Ten-League Boots", "Long Road", "Half a Hundred", "Centurion of the Road", "Two Hundred Miles of Song", "Pilgrim", "Five Hundred Leagues", "Tireless", "The Thousand", "Wanderer of Ages", "Two Thousand Roads", "Crosser of Kingdoms", "Walker Between Worlds"),
        "area" to listOf("A Clearing", "Patch of Light", "The Village Green", "Quarter Charted", "Half a League", "The Square League", "Two Leagues of Land", "Barony", "County", "Duchy", "March", "Principality", "Kingdom", "Empire"),
        "cells" to listOf("Hundred Steps", "Five Hundred Stones", "Thousand Tiles", "Mapmaker's Apprentice", "Mapmaker's Journeyman", "Ten Thousand Squares", "Master of the Grid", "Half a Myriad More", "One Hundred Thousand", "Weaver of the World"),
        "cache" to listOf("Lucky Find", "Treasure Hunter", "Pocketful of Loot", "Chest Cracker", "Hoarder", "Hundred Locks", "Vault Breaker", "Dragon's Envy", "Lord of Plunder", "Hoard of Legend"),
        "rare" to listOf("Glimmer of Blue", "Collector of Rarities", "Rare Breed", "Hundred Wonders"),
        "epic" to listOf("Touched by Magic", "Spellbound", "Arcane Hoard"),
        "legend" to listOf("Legendary Luck", "Fortune's Favourite", "Chosen by Fate"),
        "relic" to listOf("Curiosity Shelf", "Cabinet of Wonders", "Museum Wing", "Hall of Relics", "Royal Collection", "Keeper of Treasures", "Six Sets' Worth", "Seven Sets' Worth", "Eight Sets' Worth", "Nine Sets' Worth", "Ten Sets' Worth", "Eleven Sets' Worth", "Twelve Sets' Worth", "Fourteen Sets' Worth", "Sixteen Sets' Worth", "Eighteen Sets' Worth", "Twenty Sets' Worth", "Twenty-Two Sets' Worth", "Every Last Relic"),
        "set" to listOf("Complete Set", "Pair of Sets", "Three Sets Whole", "Four Sets Whole", "Five Sets Whole", "Six Sets Whole", "Seven Sets Whole", "Eight Sets Whole", "Nine Sets Whole", "Ten Sets Whole", "Eleven Sets Whole", "Twelve Sets Whole", "Fourteen Sets Whole", "Sixteen Sets Whole", "Eighteen Sets Whole", "Twenty Sets Whole", "Twenty-Two Sets Whole", "All Twenty-Four Sets"),
        "season" to listOf("A Season Gathered", "Two Seasons", "Three Seasons", "The Turning Year"),
        "month" to listOf("A Month Gathered", "Three Months", "Half a Year", "The Twelve Months"),
        "stars" to listOf("First Glimmer", "Starlit Shelf", "Constellation", "Night Sky", "Hundred Stars", "Milky Way", "Two Hundred Stars", "Firmament"),
        "radiant" to listOf("Radiant Relic", "Three Radiant", "Ten Radiant", "Treasury of Light", "Every Relic Radiant"),
        "sector" to listOf("Beyond the Gate", "Three Lands", "Five Lands", "Ten Lands", "Twenty Lands", "Thirty Lands", "Fifty Lands", "Seventy-Five Lands", "Hundred Lands", "Two Hundred Lands"),
        "charted" to listOf("Charted Land", "Three Charted", "Five Charted", "Ten Charted", "Twenty-Five Charted", "Fifty Charted", "Hundred Charted"),
        "arms" to listOf("First Banner", "Three Banners", "Six Banners", "Twelve Banners", "Eighteen Banners", "Herald of the Realm"),
        "half" to listOf("Lord of a Land", "Lord of Three", "Lord of Ten"),
        "streak" to listOf("Kindled", "A Week of Roads", "Fortnight Faithful", "Moon's Turn", "Two Moons", "Hundred Dawns", "Unbroken", "A Year and a Day"),
        "beacon" to listOf("First Shrine", "Pilgrim's Path", "Ten Shrines", "Shrine Seeker", "Keeper of Flames", "Hundred Altars", "High Priest of Paths"),
        "quest" to listOf("First Quest", "Errand Runner", "Adventurer", "Questing Knight", "Hero of the Realm", "Saga", "Epic Cycle"),
        "weekly" to listOf("Great Quest", "Five Great Quests", "Ten Great Quests", "Champion of Weeks", "A Year of Great Quests"),
        "days" to listOf("Seven Days Out", "A Month on the Road", "Two Moons Out", "Hundred Days", "Two Hundred Days", "A Year of Roads"),
        "bigday" to listOf("Busy Day", "Big Day Out", "Day of Wonders", "Day of Legend"),
        "longday" to listOf("Five-League Day", "Ten-Kilometre Day", "Fifteen Strong", "Twenty Strong", "Thirty Strong", "Marathon of the Realm"),
        "night" to listOf("Night Owl", "Moonwalker", "Shadow of the Streets"),
        "dawn" to listOf("Early Bird", "Herald of Dawn", "Sunrise Warden"),
        "level" to listOf("Level Five", "Level Ten", "Level Fifteen", "Level Twenty", "Level Twenty-Five", "Level Thirty", "Level Forty", "Level Fifty"),
        "walks" to listOf("First Journey", "Ten Journeys", "Fifty Journeys", "Hundred Journeys", "Two Hundred Fifty Journeys", "Five Hundred Journeys"),
        "gold" to listOf("Coin Purse", "Heavy Purse", "Dragon's Gold"),
        "style" to listOf("Weather Witch", "Mistcaller", "Master of Mists"),
        "pal" to listOf("Not Alone on the Road", "Good Company", "Friend of the Whole Wood"),
        "monument" to listOf("I Was Here", "Stones to Remember", "Lord of the Lands", "Chronicle in Stone"),
        "tower" to listOf("Obelisk", "Column", "Tower to the Clouds"),
        "pilgrim" to listOf("First Pilgrimage", "A Familiar Path", "Faithful Pilgrim", "A Hundred Roads to the Stone"),
        "expedition" to listOf("First Expedition", "Far Camps", "Conqueror of Distances", "No Blank Spots Left"),
        "craft" to listOf("Apprentice", "Skilled Hands", "Master of the Workshop", "Golden Hands"),
        "look" to listOf("Something New", "Dandy of the Roads", "Pride of the Kingdom", "The Whole Wardrobe"),
        "oath" to listOf("Word Kept", "Oathbound", "True to the Word", "Voice of Iron"),
        "treasure" to listOf("X Marks the Spot", "Treasure Seeker", "Digger of Hoards", "Lord of Lost Maps"),
        "race" to listOf("Faster Than Yesterday", "Shadow Chaser", "Outrunner", "Swifter Than Memory"),
        "gear" to listOf("Kitted Out", "Well Equipped", "Seasoned Outfitter", "Fully Arrayed"),
    )

    override fun badgeTitle(id: String): String {
        val group = id.substringBeforeLast('_')
        val tier = id.substringAfterLast('_').toIntOrNull()?.minus(1) ?: 0
        return titles[group]?.getOrNull(tier) ?: id
    }

    override fun groupName(group: String) = when (group) {
        "km" -> "Roads walked"
        "area" -> "Land charted"
        "cells" -> "Cells revealed"
        "cache" -> "Chests opened"
        "rare" -> "Rare chests"
        "epic" -> "Epic chests"
        "legend" -> "Legendary chests"
        "relic" -> "Relics"
        "set" -> "Relic sets"
        "season" -> "Seasonal sets"
        "month" -> "Sets of the months"
        "stars" -> "Relic stars"
        "radiant" -> "Radiant relics"
        "arms" -> "Arms of the lands"
        "sector" -> "Lands visited"
        "charted" -> "Lands charted"
        "half" -> "Lands ruled"
        "streak" -> "Streaks"
        "beacon" -> "Shrines"
        "quest" -> "Quests"
        "weekly" -> "Great quests"
        "days" -> "Days on the road"
        "bigday" -> "Great days"
        "longday" -> "Long days"
        "night" -> "Night journeys"
        "dawn" -> "Dawn journeys"
        "level" -> "Levels"
        "walks" -> "Journeys"
        "gold" -> "Gold"
        "oath" -> "Oaths kept"
        "treasure" -> "Treasures dug up"
        "race" -> "Shadows outrun"
        "gear" -> "Gear"
        "expedition" -> "Expeditions"
        "craft" -> "Workshop"
        "look" -> "Finery"
        "pal" -> "Companions"
        "monument" -> "Monuments"
        "tower" -> "Monument height"
        "pilgrim" -> "Pilgrimages"
        else -> "Mists"
    }

    override fun badgeText(b: Badge, imperial: Imperial?): String {
        val g = b.goal.toLong()
        val n = String.format(java.util.Locale.US, "%,d", g)
        return when (b.group) {
            "km" -> "Walk ${imperial?.far?.invoke(b.goal * 1000) ?: "$n km"} in total"
            "area" -> "Chart ${imperial?.area?.invoke(b.goal * 1_000_000) ?: (Content.km2(b.goal) + " km²")} of the realm"
            "cells" -> "Reveal $n cells"
            "cache" -> if (g == 1L) "Open your first chest" else "Open $n chests"
            "rare" -> if (g == 1L) "Open a rare chest" else "Open $n rare chests or better"
            "epic" -> if (g == 1L) "Open an epic chest" else "Open $n epic chests or better"
            "legend" -> if (g == 1L) "Open a legendary chest" else "Open $n legendary chests"
            "relic" -> if (g == app.fogwalk.domain.Relics.all.size.toLong()) "Collect every relic" else "Collect $n different relics"
            "set" -> if (g == 1L) "Complete a relic set" else "Complete $n relic sets"
            "season" -> if (g == 1L) "Complete a seasonal set" else "Complete $n seasonal sets"
            "month" -> if (g == 1L) "Complete a month's set" else "Complete $n months' sets"
            "stars" -> "Gather $n stars on your relics"
            "radiant" -> if (g == 1L) "Raise a relic to five stars" else "Raise $n relics to five stars"
            "arms" -> if (g == 1L) "Raise a land's banner" else "Raise banners of $n different arms"
            "sector" -> if (g == 1L) "Set foot in a land" else "Set foot in $n lands"
            "charted" -> if (g == 1L) "Chart a quarter of a land" else "Chart a quarter of $n lands"
            "half" -> if (g == 1L) "Chart half of a land" else "Chart half of $n lands"
            "streak" -> "Journey $n days in a row"
            "beacon" -> if (g == 1L) "Reach a shrine of the day" else "Reach $n shrines"
            "quest" -> if (g == 1L) "Complete a quest" else "Complete $n quests"
            "weekly" -> if (g == 1L) "Complete a great quest of the week" else "Complete $n great quests"
            "days" -> "Be on the road on $n different days"
            "bigday" -> "Reveal $n cells in one day"
            "longday" -> "Walk ${imperial?.far?.invoke(b.goal * 1000) ?: "$n km"} in one day"
            "night" -> "Reveal $n cells after 22:00"
            "dawn" -> "Reveal $n cells before 7:00"
            "level" -> "Reach level $n"
            "walks" -> if (g == 1L) "Finish your first journey" else "Make $n journeys"
            "gold" -> "Earn $n gold in all"
            "style" -> "Own $n mists"
            "monument" -> if (g == 1L) "Raise a monument" else "Raise monuments in $n lands"
            "tower" -> "Raise a monument to level $n"
            "pilgrim" -> if (g == 1L) "Walk to your own monument" else "Make $n pilgrimages to your monuments"
            "pal" -> if (g == 1L) "Find your first companion" else if (g == 6L) "Gather every companion" else "Gather $n companions"
            "oath" -> if (g == 1L) "Keep an oath" else "Keep $n oaths"
            "treasure" -> if (g == 1L) "Dig up a treasure from a map" else "Dig up $n treasures"
            "race" -> if (g == 1L) "Outrun your shadow" else "Outrun your shadow $n times"
            "gear" -> if (g == 1L) "Improve a piece of gear" else "Improve your gear $n times"
            "expedition" -> if (g == 1L) "Bring an expedition to its goal" else "Bring $n expeditions to their goal"
            "craft" -> if (g == 1L) "Make something in the workshop" else "Make $n things in the workshop"
            "look" -> if (g == 1L) "Buy your first finery" else "Buy $n pieces of finery"
            else -> ""
        }
    }

    override fun styleName(id: String) = when (id) {
        "parchment" -> "Old Parchment"
        "snow" -> "Winter's Breath"
        "midnight" -> "Starlit Night"
        "ember" -> "Dragon's Ash"
        "aurora" -> "Elven Lights"
        else -> "Silver Mist"
    }

    override fun styleText(id: String) = when (id) {
        "parchment" -> "A map from a wizard's tower"
        "snow" -> "Frost over the unknown lands"
        "midnight" -> "Deep night and scattered stars"
        "ember" -> "Smouldering ash of a dragon's flight"
        "aurora" -> "Elven lights over the city"
        else -> "The grey mist of the borderlands"
    }

    override fun quest(q: Quest, imperial: Imperial?): String = when (q.goal) {
        Goal.CELLS -> "Reveal ${q.target} new cells"
        Goal.METERS -> "Walk ${imperial?.far?.invoke(q.target.toDouble()) ?: (km(q.target) + " km")}"
        Goal.CACHES -> if (q.target == 1) "Open a chest" else "Open ${q.target} chests"
        Goal.RARE -> "Open a rare chest or better"
        Goal.BEACON -> "Reach one of the day's shrines"
    }

    override fun oath(o: app.fogwalk.domain.Oath, imperial: Imperial?): String = when (o.goal) {
        app.fogwalk.domain.OathGoal.METERS -> "Walk ${imperial?.far?.invoke(o.target.toDouble()) ?: (km(o.target) + " km")} by Sunday"
        app.fogwalk.domain.OathGoal.CELLS -> "Reveal ${o.target} new cells by Sunday"
        app.fogwalk.domain.OathGoal.CHESTS -> if (o.target == 1) "Open a chest by Sunday" else "Open ${o.target} chests by Sunday"
        app.fogwalk.domain.OathGoal.SHRINES -> if (o.target == 1) "Reach a shrine by Sunday" else "Reach ${o.target} shrines by Sunday"
    }

    private fun km(m: Int) = if (m % 1000 == 0) "${m / 1000}" else String.format(java.util.Locale.ROOT, "%.1f", m / 1000.0)

    private val nudgesStreak = listOf(
        "A short journey keeps the flame alive. Twenty-five new cells will do.",
        "The mist creeps back over today. Go and push it away.",
        "Somewhere near you is a road no one has charted yet. You, at least.",
        "Your streak waits by the door, cloak on.",
    )
    private val nudgesFresh = listOf(
        "Today's shrine has awakened. Shall we see where?",
        "New chests appear every Monday. Some are close.",
        "A quarter of an hour is enough to chart a corner of the realm.",
        "The mist still hides the lands around you. Let's change that.",
    )

    override fun nudge(day: Long, streak: Boolean): String =
        (if (streak) nudgesStreak else nudgesFresh)[Math.floorMod(day, 4L).toInt()]

    private val mottos = listOf(
        "Every road you walk stays on the map.",
        "The Mist of Forgetting gives way only to one who walks.",
        "Walk somewhere new today.",
        "Chests refill every Monday.",
        "The shrine always wakes where the mist is thickest.",
        "Turn left where you always turn right.",
        "An atlas is a chronicle written with your feet.",
    )

    override fun motto(day: Long) = mottos[Math.floorMod(day, mottos.size.toLong()).toInt()]

    private val stations = listOf(
        "The Guild's Gate" to "The road begins at the Guild's gate, where the Great Atlas lies open on its lectern. Its first road page is blank; your steps begin to ink it.",
        "The Milestone Well" to "An old well by a milestone worn smooth. The Mist took the number off the stone, but the water still remembers which way the road runs.",
        "The Ferryman's Crossing" to "A ferryman waits by a river that has forgotten its name. Tell him where you have walked from, and he carves it on his oar so the river can learn it again.",
        "The Runner's Oak" to "Here a Guild runner once fell asleep under an oak, and the Mist passed him by. Forty-two kilometres: a runner's road, walked step by step.",
        "The Lanternmakers' Village" to "The lanternmakers hang a lantern for every walker who passes. Yours is lit now, and the road behind you is never quite dark again.",
        "The Hundredth Stone" to "A hundred kilometres. The Guild carves the name of everyone who reaches this stone; yours is the newest, and the chisel is still warm.",
        "The Whispering Mill" to "The mill's sails turn with no wind at all. The miller says they grind the Mist into flour, and the bread tastes of roads not yet walked.",
        "The Bridge of Echoes" to "Speak on this bridge and it answers in the voices of every walker who crossed it before. Today one of them is yours.",
        "The Pilgrims' Inn" to "Three hundred kilometres from the gate, the inn keeps a bed and a bowl of soup for anyone who walked here. The innkeeper asks no coin, only a story of the way.",
        "The Amber Pass" to "High in the hills the old road runs through amber rock. Caught in it, like flies, are scraps of maps the Mist tried to swallow and could not.",
        "The Sunken Library" to "A library the Mist pulled under a lake. On calm days you can read the spines through the water, and every one of them is a road.",
        "The Long Valley" to "A valley so long that walkers who enter it in spring come out in autumn. You did it faster; the valley noticed.",
        "The Thousand-Mile Gate" to "A thousand kilometres. The gate opens only for those who walked here, never for those who rode. It has opened for you.",
        "The Starwatch Tower" to "The Guild's astronomers chart the sky so walkers can chart the earth. They have named a small star after the road you walked.",
        "The Shore of the Sea of Fog" to "Here the Mist is a sea, grey to the horizon. Wade in a little way: under your feet the sea floor turns to road.",
        "The Cartographers' Rest" to "Old cartographers who walked the whole Atlas rest here and argue over coastlines. They make room on the bench for you.",
        "The Lighthouse at the World's Edge" to "The road ends at a lighthouse whose fire the Mist fears most. Light it: the last page of the Atlas's road is drawn, and drawn by you.",
    )

    override fun stationName(i: Int) = stations.getOrNull(i)?.first ?: "Beyond the Edge, ${app.fogwalk.domain.Road.at(i)} km"

    override fun stationLore(i: Int) = stations.getOrNull(i)?.second
        ?: "Past the lighthouse the road goes on, and nobody but you has drawn it. Every kilometre here is a page no Atlas has had before."

    private val wayside = mapOf(
        "PURSE" to listOf("A purse dropped by the roadside", "Coins tucked under a milestone", "A tip from a grateful carter", "Coins in a hollow tree"),
        "TALE" to listOf("A traveller's tale by a campfire", "The riddle of an old signpost", "A shepherd's song of the old roads", "A page of the Atlas blown along the road"),
        "STRONGBOX" to listOf("A merchant's lost strongbox", "An offering at a wayside shrine", "A smugglers' cache under a bridge", "A reward for bringing back a runaway goat"),
        "WARD" to listOf("A ward tied to a wayside tree", "A ward from a kind innkeeper", "A ward a pilgrim left for the next walker", "A ward in a bird's nest"),
        "RELIC" to listOf("Something glints in the dust of the road", "A relic in an overturned cart", "A relic washed up by a ford", "A relic in a crow's hoard"),
    )

    override fun waysideFind(kind: app.fogwalk.domain.Wayside.Kind, variant: Int) =
        wayside.getValue(kind.name).let { it[Math.floorMod(variant, it.size)] }
}
