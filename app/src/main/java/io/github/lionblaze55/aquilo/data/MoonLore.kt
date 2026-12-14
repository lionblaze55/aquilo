/*
 * Moon lore for the "Moon lover" setting: what each phase is good for with a small ritual, the
 * traditional name of this month's full moon (with Harvest, Hunter's, Blue and Supermoons), the
 * sign the moon is in, the next festival on the Wheel of the Year, and each moon's
 * correspondences.
 *
 * Everything here is folk tradition and fun, written without gods or deities. All the text sits
 * in the tables below (search HAND-TUNING) so it can be rewritten freely; the functions only pick
 * the right entry for a date and place.
 */
package io.github.lionblaze55.aquilo.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Moon lover content: phase meanings, the traditional moon names, zodiac signs and the Wheel of
 * the Year, plus the small calculations that pick which applies to a night. The text tables are
 * marked HAND-TUNING and are meant to be edited.
 */
object MoonLore {

    // =========================================================================================
    // HAND-TUNING: the eight phases. Order matches Astronomy.phaseName().
    // =========================================================================================
    data class PhaseLore(val keywords: String, val energy: String, val ritual: String)

    val PHASES = listOf(
        PhaseLore(
            "Beginnings · intentions · quiet",
            "A blank page. The sky is dark and everything is possible, so this is the time to decide what you want to grow this cycle.",
            "Write three intentions on a slip of paper, light a candle while you read them aloud, and tuck the paper somewhere you'll see it until the full moon.",
        ),
        PhaseLore(
            "Seeds · first steps · hope",
            "The first sliver returns. Small, brave starts work best now: plant the seed rather than the whole garden.",
            "Take one tiny action toward an intention today. Carry a pebble, seed or ribbon in your pocket as a reminder of what you're growing.",
        ),
        PhaseLore(
            "Action · courage · decisions",
            "Half lit and climbing. Things push back a little, and that's the point: it's a moon for commitment and clearing obstacles.",
            "Name the one thing in your way and write a single next step beside it. Sweep or tidy one corner to make room for movement.",
        ),
        PhaseLore(
            "Refine · patience · polish",
            "Almost full. Energy is building, so adjust rather than restart: edit, practise, tend.",
            "Reread your intentions and change one word so it fits who you are now. Brew a tea with something you love and drink it slowly.",
        ),
        PhaseLore(
            "Peak · celebration · release",
            "The brightest night. Emotions run high and everything is illuminated: celebrate what's come true and let go of what hasn't.",
            "Set a jar of water, crystals or your journal on a windowsill to charge in the moonlight overnight. Write a gratitude list and say it to the moon.",
        ),
        PhaseLore(
            "Gratitude · sharing · wisdom",
            "The light begins to fade. Share what you've gathered and notice what you've learned.",
            "Cook or bake something to share. Journal three lessons from this cycle, then use your moon water on houseplants.",
        ),
        PhaseLore(
            "Letting go · forgiveness · clearing",
            "Half dark and falling. A good moon for endings: habits, clutter and grudges.",
            "Write what you're ready to release, then tear the paper up and bin it (or burn it safely in a fireproof dish). Clear out one drawer.",
        ),
        PhaseLore(
            "Rest · reflection · dreams",
            "The last thin crescent before the dark. Slow down, rest and listen inward before the next cycle begins.",
            "Have an early night with a salt bath or warm socks and a book. Keep a notebook by the bed to catch your dreams.",
        ),
    )

    /** Index into [PHASES] for a moon phase (0 = new … 1). */
    fun phaseIndex(phase: Double): Int = when {
        phase < 0.02 || phase > 0.98 -> 0
        phase < 0.23 -> 1
        phase < 0.27 -> 2
        phase < 0.48 -> 3
        phase < 0.52 -> 4
        phase < 0.73 -> 5
        phase < 0.77 -> 6
        else -> 7
    }

    // =========================================================================================
    // HAND-TUNING: the full moon of each month (northern hemisphere; flipped by 6 months south of
    // the equator, as many people in the southern hemisphere do).
    // =========================================================================================
    data class MonthMoon(
        val name: String,
        val also: String,
        val theme: String,
        val crystal: String,
        val herb: String,
        val colour: String,
    )

    val MONTH_MOONS = listOf(
        MonthMoon("Wolf Moon", "Ice Moon", "Protection, resilience and inner fire through the coldest stretch.", "Garnet", "Thyme", "White and silver"),
        MonthMoon("Snow Moon", "Hunger Moon", "Purification, planning and keeping hope alive under the snow.", "Amethyst", "Rosemary", "Pale blue"),
        MonthMoon("Worm Moon", "Sap Moon", "Awakening, renewal and the first stirrings of spring.", "Aquamarine", "Mint", "Spring green"),
        MonthMoon("Pink Moon", "Sprouting Grass Moon", "Growth, fertility of ideas and fresh starts.", "Rose quartz", "Basil", "Pink"),
        MonthMoon("Flower Moon", "Milk Moon", "Abundance, love and things in full bloom.", "Emerald", "Rose", "Rose and green"),
        MonthMoon("Strawberry Moon", "Honey Moon", "Sweetness, gratitude and long light evenings.", "Moonstone", "Lavender", "Red and gold"),
        MonthMoon("Buck Moon", "Thunder Moon", "Strength, ambition and summer storms.", "Ruby", "Chamomile", "Orange"),
        MonthMoon("Sturgeon Moon", "Grain Moon", "First harvest, abundance and sharing.", "Peridot", "Sunflower", "Yellow"),
        MonthMoon("Corn Moon", "Barley Moon", "Gathering in, balance and preparing for the dark half.", "Sapphire", "Sage", "Brown and gold"),
        MonthMoon("Hunter's Moon", "Blood Moon", "Remembering, intuition and the thinning veil.", "Obsidian", "Mugwort", "Black and deep red"),
        MonthMoon("Beaver Moon", "Frost Moon", "Preparation, gratitude and getting cosy.", "Topaz", "Cinnamon", "Amber"),
        MonthMoon("Cold Moon", "Long Night Moon", "Rest, reflection and the return of the light.", "Clear quartz", "Pine", "Evergreen and white"),
    )

    /** The full moon nearest the autumn equinox. */
    val HARVEST = MonthMoon("Harvest Moon", "Corn Moon", "Gratitude for what you've gathered, balance and generosity.", "Citrine", "Apple", "Orange and gold")

    /** The full moon after the Harvest Moon. */
    val HUNTERS = MonthMoon("Hunter's Moon", "Blood Moon", "Remembering, intuition and the thinning veil.", "Obsidian", "Mugwort", "Black and deep red")

    /** Which named moon a night belongs to, and what's special about that full moon. */
    data class MoonName(
        /** The moon to show for this night. */
        val moon: MonthMoon,
        /** When this moon is (or was) full, epoch seconds. */
        val fullAt: Long,
        /** Second full moon in one calendar month. */
        val blue: Boolean,
        /** Full moon close to Earth (bigger and brighter). */
        val supermoon: Boolean,
        /** Full moon far from Earth. */
        val micromoon: Boolean,
    )

    /**
     * The traditional name for the moon on [ms] at latitude [lat]. A moon is named by its full
     * moon: while waxing it's the coming full moon, while waning the one just past.
     */
    fun moonName(ms: Long, lat: Double, zone: ZoneId): MoonName {
        val sec = ms / 1000
        val phase = Astronomy.moonIllumination(ms).phase
        val fullAt = if (phase < 0.5) Astronomy.nextPhase(sec, 0.5) else Astronomy.previousPhase(sec, 0.5)
        val date = Instant.ofEpochSecond(fullAt).atZone(zone).toLocalDate()
        val south = lat < 0
        val monthIndex = ((date.monthValue - 1) + (if (south) 6 else 0)) % 12

        // Harvest and Hunter's moons follow the autumn equinox rather than the calendar.
        val equinox = if (south) LocalDate.of(date.year, 3, 20) else LocalDate.of(date.year, 9, 22)
        val equinoxSec = equinox.atStartOfDay(zone).toEpochSecond()
        val harvestAt = nearestFull(equinoxSec)
        val moon = when {
            kotlin.math.abs(fullAt - harvestAt) < 86_400 -> HARVEST
            kotlin.math.abs(fullAt - Astronomy.nextPhase(harvestAt + 86_400, 0.5)) < 86_400 -> HUNTERS
            else -> MONTH_MOONS[monthIndex]
        }
        val prevFull = Astronomy.previousPhase(fullAt - 86_400, 0.5)
        val prevDate = Instant.ofEpochSecond(prevFull).atZone(zone).toLocalDate()
        val blue = prevDate.year == date.year && prevDate.month == date.month
        val dist = Astronomy.moonDistanceKm(fullAt * 1000)
        return MoonName(moon, fullAt, blue, supermoon = dist < 362_000, micromoon = dist > 404_000)
    }

    /** The full moon closest to [sec] (before or after), epoch seconds. */
    private fun nearestFull(sec: Long): Long {
        val before = Astronomy.previousPhase(sec, 0.5)
        val after = Astronomy.nextPhase(sec, 0.5)
        return if (sec - before < after - sec) before else after
    }

    // =========================================================================================
    // HAND-TUNING: zodiac signs (tropical), with a one-line mood for the moon in each.
    // =========================================================================================
    data class Sign(val name: String, val symbol: String, val mood: String)

    val SIGNS = listOf(
        Sign("Aries", "♈", "bold, impatient, ready to start things"),
        Sign("Taurus", "♉", "slow, sensual, cosy and grounded"),
        Sign("Gemini", "♊", "chatty, curious and restless"),
        Sign("Cancer", "♋", "tender, homey and nostalgic"),
        Sign("Leo", "♌", "warm, playful and a little dramatic"),
        Sign("Virgo", "♍", "tidy, practical and helpful"),
        Sign("Libra", "♎", "social, balanced and romantic"),
        Sign("Scorpio", "♏", "intense, private and magnetic"),
        Sign("Sagittarius", "♐", "adventurous, honest and optimistic"),
        Sign("Capricorn", "♑", "focused, ambitious and steady"),
        Sign("Aquarius", "♒", "inventive, independent and a bit odd"),
        Sign("Pisces", "♓", "dreamy, intuitive and soft"),
    )

    /** The zodiac sign the moon is in at [ms] (tropical, from its ecliptic longitude). */
    fun moonSign(ms: Long): Sign = SIGNS[(Astronomy.moonEclipticLongitude(ms) / 30.0).toInt().coerceIn(0, 11)]

    // =========================================================================================
    // HAND-TUNING: the Wheel of the Year. Dates are the usual fixed dates (solstices and
    // equinoxes vary by a day or so); the southern hemisphere uses the opposite season.
    // =========================================================================================
    data class Sabbat(val name: String, val season: String, val about: String, val ideas: String)

    /** A sabbat's date, with the festival it marks in each hemisphere (they're six months apart). */
    private data class WheelDate(val month: Int, val day: Int, val north: Sabbat, val south: Sabbat)

    private val SAMHAIN = Sabbat("Samhain", "Autumn's end", "The last harvest and the start of the dark half of the year. A night for remembering and for cosy candlelight.", "Carve a lantern, light a candle for someone you miss, eat apples and soul cakes.")
    private val YULE = Sabbat("Yule", "Winter solstice", "The longest night, when the light begins to come back.", "Bring in evergreens, light every candle you own, stay up to watch the sunrise.")
    private val IMBOLC = Sabbat("Imbolc", "First stirrings of spring", "The first signs of spring under the frost.", "Spring-clean, light a candle in each window, plant seeds indoors.")
    private val OSTARA = Sabbat("Ostara", "Spring equinox", "Day and night in balance, and growth taking over.", "Dye eggs, plant something, take a walk looking for new green shoots.")
    private val BELTANE = Sabbat("Beltane", "Height of spring", "Blossom, fire and joy as summer begins.", "Make a flower crown, have a bonfire or a candle-lit dinner outside, dance.")
    private val LITHA = Sabbat("Litha", "Summer solstice", "The longest day and the sun at its strongest.", "Watch the sunrise, make sun tea, gather herbs and flowers to dry.")
    private val LAMMAS = Sabbat("Lammas", "First harvest", "The first grain is cut: a time for bread and gratitude.", "Bake bread, share a meal, make a small corn or wheat decoration.")
    private val MABON = Sabbat("Mabon", "Autumn equinox", "Day and night in balance again; the second harvest.", "Pick apples, make a gratitude list, decorate with leaves and gourds.")

    private val WHEEL = listOf(
        WheelDate(2, 1, IMBOLC, LAMMAS),
        WheelDate(3, 20, OSTARA, MABON),
        WheelDate(5, 1, BELTANE, SAMHAIN),
        WheelDate(6, 21, LITHA, YULE),
        WheelDate(8, 1, LAMMAS, IMBOLC),
        WheelDate(9, 22, MABON, OSTARA),
        WheelDate(10, 31, SAMHAIN, BELTANE),
        WheelDate(12, 21, YULE, LITHA),
    )

    /** The next festival on the Wheel of the Year on or after [today], and how many days away it is. */
    fun nextSabbat(today: LocalDate, lat: Double): Triple<Sabbat, LocalDate, Long> {
        val south = lat < 0
        val candidates = (0..1).flatMap { y -> WHEEL.map { w -> w to LocalDate.of(today.year + y, w.month, w.day) } }
        val (w, date) = candidates.filter { !it.second.isBefore(today) }.minBy { it.second }
        return Triple(if (south) w.south else w.north, date, ChronoUnit.DAYS.between(today, date))
    }
}
