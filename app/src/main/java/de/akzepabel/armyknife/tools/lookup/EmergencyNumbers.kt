package de.akzepabel.armyknife.tools.lookup

import androidx.annotation.StringRes
import de.akzepabel.armyknife.R

/**
 * Emergency and help numbers, checked in October 2026: the poison centres against the BfR's list
 * (Stand 22 July 2026), Austria against oesterreich.gv.at. Tapping one only opens the dialer.
 */
data class HelpLine(@param:StringRes val what: Int, val number: String, @param:StringRes val note: Int? = null)

data class HelpGroup(@param:StringRes val title: Int, val lines: List<HelpLine>)

/** Germany beyond 110 and 112, each number checked with its operator in October 2026. */
val GermanHelpGroups = listOf(
    HelpGroup(R.string.emergency_group_sea, listOf(HelpLine(R.string.emergency_sea, "0421 53687 0", R.string.emergency_sea_note))),
    HelpGroup(
        R.string.emergency_group_medical,
        listOf(HelpLine(R.string.emergency_doctor, "116 117"), HelpLine(R.string.emergency_pharmacy, "22 8 33", R.string.emergency_pharmacy_note)),
    ),
    HelpGroup(R.string.emergency_group_road, listOf(HelpLine(R.string.emergency_breakdown, "22 22 22", R.string.emergency_breakdown_note))),
    HelpGroup(R.string.emergency_group_block, listOf(HelpLine(R.string.emergency_block, "116 116"))),
    HelpGroup(
        R.string.emergency_group_help,
        listOf(
            HelpLine(R.string.emergency_counselling, "0800 111 0 111", R.string.emergency_counselling_note),
            HelpLine(R.string.emergency_women, "116 016"),
            HelpLine(R.string.emergency_abuse, "0800 22 55 530"),
            HelpLine(R.string.emergency_victims, "116 006", R.string.emergency_victims_note),
            HelpLine(R.string.emergency_pregnant, "0800 40 40 020", R.string.emergency_pregnant_note),
            HelpLine(R.string.emergency_children, "116 111", R.string.emergency_children_note),
            HelpLine(R.string.emergency_parents, "0800 111 0 550", R.string.emergency_parents_note),
        ),
    ),
)

val GermanHelpLines = GermanHelpGroups.flatMap { it.lines }

/** For Germans abroad: the ADAC's breakdown line from outside Germany. */
const val BreakdownFromAbroad = "+49 89 22 22 22"

/** The seven poison information centres and the states each one serves. */
data class PoisonCentre(val city: String, val number: String, val states: List<String>)

val PoisonCentres = listOf(
    PoisonCentre("Berlin", "030 19240", listOf("Berlin", "Brandenburg")),
    PoisonCentre("Bonn", "0228 19240", listOf("Nordrhein-Westfalen")),
    PoisonCentre("Erfurt", "0361 730730", listOf("Mecklenburg-Vorpommern", "Sachsen", "Sachsen-Anhalt", "Thüringen")),
    PoisonCentre("Freiburg", "0761 19240", listOf("Baden-Württemberg")),
    PoisonCentre("Göttingen", "0551 19240", listOf("Bremen", "Hamburg", "Niedersachsen", "Schleswig-Holstein")),
    PoisonCentre("Mainz", "06131 19240", listOf("Hessen", "Rheinland-Pfalz", "Saarland")),
    PoisonCentre("München", "089 19240", listOf("Bayern")),
)

val GermanStates = PoisonCentres.flatMap { it.states }.sorted()

fun poisonCentreFor(state: String) = PoisonCentres.firstOrNull { state in it.states }

/**
 * What to say on the phone, in our own words (data/lookup/build_call_guides.py): the list for 112 after
 * the DRK handbook's questions, and the one for the Giftnotruf after the Mainz poison centre's flyer.
 */
data class CallGuide(val title: String, val items: List<Pair<String, String>>)

class CallGuides(val emergency: CallGuide?, val poison: CallGuide?, val mainzName: String?) {
    companion object {
        fun parse(lines: Sequence<String>): CallGuides {
            val rows = lines.filter { it.isNotBlank() }.map { (it.split('\t') + List(4) { "" }).take(4) }.toList()
            fun guide(group: String): CallGuide? {
                val title = rows.firstOrNull { it[0] == group && it[1] == "title" }?.get(2) ?: return null
                return CallGuide(title, rows.filter { it[0] == group && it[1] == "item" }.map { it[2] to it[3] })
            }
            return CallGuides(guide("112"), guide("poison"), rows.firstOrNull { it[0] == "mainz_name" }?.get(2))
        }

        @Volatile private var cached: CallGuides? = null

        fun load(context: android.content.Context): CallGuides = cached ?: synchronized(this) {
            cached ?: context.assets.open("lookup/call_guides.tsv").bufferedReader().useLines(::parse).also { cached = it }
        }
    }
}

enum class Service(@param:StringRes val label: Int) {
    POLICE(R.string.emergency_police),
    FIRE(R.string.emergency_fire),
    AMBULANCE(R.string.emergency_ambulance),
}

/** Extra numbers worth knowing, by kind, so their labels can be translated. */
enum class ExtraKind(val key: String, @param:StringRes val label: Int) {
    MOUNTAIN("mountain", R.string.emergency_extra_mountain),
    SEA("sea", R.string.emergency_extra_sea),
    TOURIST("tourist", R.string.emergency_extra_tourist),
    DOCTOR("doctor", R.string.emergency_extra_doctor),
    POISON("poison", R.string.emergency_extra_poison),
    GAS("gas", R.string.emergency_extra_gas),
}

/**
 * A country's emergency numbers, from Wikipedia's list checked against libphonenumber's emergency
 * numbers (see data/lookup). Each service lists its numbers, the most specific first.
 */
data class CountryEmergency(
    val iso: String,
    val police: List<String>,
    val ambulance: List<String>,
    val fire: List<String>,
    val extras: List<Pair<ExtraKind, String>>,
) {
    private val general = listOf("112", "911", "999").firstOrNull { n -> listOf(police, ambulance, fire).any { n in it } }

    /** The number to call for [s]: its own if it has one, else the general one. */
    fun primary(s: Service): String? = when (s) {
        Service.POLICE -> police
        Service.FIRE -> fire
        Service.AMBULANCE -> ambulance
    }.let { list -> list.firstOrNull { it != general } ?: list.firstOrNull() }

    /** One button per number, with the services it reaches. */
    val buttons: List<Pair<String, List<Service>>>
        get() = Service.entries.mapNotNull { s -> primary(s)?.let { it to s } }
            .groupBy({ it.first }, { it.second }).toList()

    /** The general number when it isn't already one of the buttons ("112 works too"). */
    val alsoGeneral: String? get() = general?.takeIf { g -> buttons.none { it.first == g } }

    companion object {
        fun parse(lines: Sequence<String>): Map<String, CountryEmergency> = lines.filter { it.isNotBlank() }.map { line ->
            val f = line.split('\t') + List(5) { "" }
            fun nums(s: String) = s.split(' ').filter { it.isNotEmpty() }
            val extras = f[4].split(';').mapNotNull { e ->
                val (k, n) = e.split('=').takeIf { it.size == 2 } ?: return@mapNotNull null
                ExtraKind.entries.firstOrNull { it.key == k }?.let { it to n }
            }
            CountryEmergency(f[0], nums(f[1]), nums(f[2]), nums(f[3]), extras)
        }.associateBy { it.iso }

        @Volatile private var cached: Map<String, CountryEmergency>? = null

        fun all(context: android.content.Context): Map<String, CountryEmergency> = cached ?: synchronized(this) {
            cached ?: context.assets.open("lookup/emergency.tsv").bufferedReader().useLines(::parse).also { cached = it }
        }
    }
}

/** Where the phone is: the mobile network's country, else the SIM's (null without either). Offline, no permission. */
fun currentCountry(context: android.content.Context): String? {
    val tm = context.getSystemService(android.telephony.TelephonyManager::class.java)
    return listOfNotNull(runCatching { tm?.networkCountryIso }.getOrNull(), runCatching { tm?.simCountryIso }.getOrNull())
        .firstOrNull { it.length == 2 }?.uppercase()
}

/** For the dialer: digits only. */
fun dialable(number: String) = number.filter { it.isDigit() || it == '+' }
