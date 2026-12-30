package app.wavefold.player.data.stats

import java.time.LocalDate
import java.time.ZoneId
import java.time.Instant
import kotlin.math.cos

internal enum class WavefoldSeason { SPRING, SUMMER, AUTUMN, WINTER;
    fun opposite(): WavefoldSeason = entries[(ordinal + 2) % 4]
}

internal data class SeasonalMixSelection(val season: WavefoldSeason, val northernSeason: WavefoldSeason)

// Representative-city latitude from the public-domain IANA tzdb zone.tab,
// including known aliases. This is an offline estimate, not GPS positioning.
private val SouthernZones = setOf(
    "Africa/Blantyre", "Africa/Brazzaville", "Africa/Bujumbura", "Africa/Dar_es_Salaam", "Africa/Gaborone",
    "Africa/Harare", "Africa/Johannesburg", "Africa/Kigali", "Africa/Kinshasa", "Africa/Luanda",
    "Africa/Lubumbashi", "Africa/Lusaka", "Africa/Maputo", "Africa/Maseru", "Africa/Mbabane",
    "Africa/Nairobi", "Africa/Windhoek", "America/Araguaina", "America/Argentina/Buenos_Aires",
    "America/Argentina/Catamarca", "America/Argentina/Cordoba", "America/Argentina/Jujuy",
    "America/Argentina/La_Rioja", "America/Argentina/Mendoza", "America/Argentina/Rio_Gallegos",
    "America/Argentina/Salta", "America/Argentina/San_Juan", "America/Argentina/San_Luis",
    "America/Argentina/Tucuman", "America/Argentina/Ushuaia", "America/Asuncion", "America/Bahia",
    "America/Belem", "America/Campo_Grande", "America/Coyhaique", "America/Cuiaba", "America/Eirunepe",
    "America/Fortaleza", "America/Guayaquil", "America/La_Paz", "America/Lima", "America/Maceio",
    "America/Manaus", "America/Montevideo", "America/Noronha", "America/Porto_Acre", "America/Porto_Velho",
    "America/Punta_Arenas", "America/Recife", "America/Rio_Branco", "America/Santarem", "America/Santiago",
    "America/Sao_Paulo", "Antarctica/Casey", "Antarctica/Davis", "Antarctica/DumontDUrville",
    "Antarctica/Macquarie", "Antarctica/Mawson", "Antarctica/McMurdo", "Antarctica/Palmer",
    "Antarctica/Rothera", "Antarctica/Syowa", "Antarctica/Troll", "Antarctica/Vostok", "Asia/Dili",
    "Asia/Jakarta", "Asia/Jayapura", "Asia/Makassar", "Asia/Pontianak", "Atlantic/South_Georgia",
    "Atlantic/St_Helena", "Atlantic/Stanley", "Australia/Adelaide", "Australia/Brisbane",
    "Australia/Broken_Hill", "Australia/Canberra", "Australia/Currie", "Australia/Darwin", "Australia/Eucla",
    "Australia/Hobart", "Australia/Lindeman", "Australia/Lord_Howe", "Australia/Melbourne",
    "Australia/Perth", "Australia/Sydney", "Australia/Yancowinna", "Indian/Antananarivo", "Indian/Chagos",
    "Indian/Christmas", "Indian/Cocos", "Indian/Comoro", "Indian/Kerguelen", "Indian/Mahe",
    "Indian/Mauritius", "Indian/Mayotte", "Indian/Reunion", "Pacific/Apia", "Pacific/Auckland",
    "Pacific/Bougainville", "Pacific/Chatham", "Pacific/Easter", "Pacific/Efate", "Pacific/Fakaofo",
    "Pacific/Fiji", "Pacific/Funafuti", "Pacific/Galapagos", "Pacific/Gambier", "Pacific/Guadalcanal",
    "Pacific/Kanton", "Pacific/Marquesas", "Pacific/Nauru", "Pacific/Niue", "Pacific/Norfolk",
    "Pacific/Noumea", "Pacific/Pago_Pago", "Pacific/Pitcairn", "Pacific/Port_Moresby", "Pacific/Rarotonga",
    "Pacific/Samoa", "Pacific/Tahiti", "Pacific/Tongatapu", "Pacific/Wallis",
)
private val SouthernRegions = setOf(
    "AO", "AQ", "AR", "AS", "AU", "BI", "BO", "BR", "BW", "CC", "CD", "CG", "CK", "CL", "CX", "EC", "FJ",
    "FK", "GA", "GS", "ID", "IO", "KE", "KM", "LS", "MG", "MU", "MW", "MZ", "NA", "NC", "NF", "NR", "NU",
    "NZ", "PE", "PF", "PG", "PN", "PY", "RE", "RW", "SB", "SC", "SH", "SZ", "TF", "TK", "TL", "TO", "TV",
    "TZ", "UG", "UY", "VU", "WF", "WS", "YT", "ZA", "ZM", "ZW",
)

internal fun southernHemisphere(zoneId: String, region: String): Boolean =
    zoneId in SouthernZones || (
        (zoneId.startsWith("Etc/") || !zoneId.contains('/')) &&
            region.uppercase(java.util.Locale.ROOT) in SouthernRegions
        )

/** Approximate astronomical seasonal boundaries, as local civil dates.
 * Mean equinox/solstice in Julian ephemeris days (Meeus, ch. 27), with
 * short periodic solar corrections. No network or location permission.
 * Dates near midnight can differ by a day from the precise ephemeris.
 */
internal class SeasonCalendar(private val zone: ZoneId) {
    private val boundaries = mutableMapOf<Int, List<LocalDate>>()
    private fun dates(year: Int): List<LocalDate> = boundaries.getOrPut(year) {
        if (year !in 1900..2100) return@getOrPut listOf(
            LocalDate.of(year, 3, 20), LocalDate.of(year, 6, 21),
            LocalDate.of(year, 9, 22), LocalDate.of(year, 12, 21),
        )
        val y = (year - 2000) / 1000.0
        val y2 = y*y
        val y3 = y2*y
        val y4 = y3*y
        val means = listOf(
            2451623.80984 + 365242.37404*y + .05169*y2 - .00411*y3 - .00057*y4,
            2451716.56767 + 365241.62603*y + .00325*y2 + .00888*y3 - .00030*y4,
            2451810.21715 + 365242.01767*y - .11575*y2 + .00337*y3 + .00078*y4,
            2451900.05952 + 365242.74049*y - .06223*y2 - .00823*y3 + .00032*y4,
        )
        means.map { jd ->
            val t = (jd - 2451545.0) / 36525.0
            fun cosDegrees(d: Double) = cos(Math.toRadians(d))
            val w = 35999.373*t - 2.47
            // Leading terms are enough for a local-day UI estimate.
            val correction = 485*cosDegrees(324.96 + 1934.136*t) +
                203*cosDegrees(337.23 + 32964.467*t) +
                199*cosDegrees(342.08 + 20.186*t) +
                182*cosDegrees(27.85 + 445267.112*t)
            val corrected = jd + .00001*correction /
                (1 + .0334*cosDegrees(w) + .0007*cosDegrees(2*w))
            Instant.ofEpochSecond(((corrected - 2440587.5)*86400 - 70).toLong())
                .atZone(zone).toLocalDate()
        }
    }

    fun northernSeason(day: LocalDate): WavefoldSeason {
        val (spring, summer, autumn, winter) = dates(day.year)
        return when {
            day < spring || day >= winter -> WavefoldSeason.WINTER
            day < summer -> WavefoldSeason.SPRING
            day < autumn -> WavefoldSeason.SUMMER
            else -> WavefoldSeason.AUTUMN
        }
    }

    fun selection(day: LocalDate, southern: Boolean): SeasonalMixSelection {
        val north = northernSeason(day)
        return SeasonalMixSelection(if (southern) north.opposite() else north, north)
    }
}

internal fun mergeSeasonCounts(a: List<Long>, b: List<Long>): List<Long> =
    if (a.isEmpty() && b.isEmpty()) emptyList()
    else List(WavefoldSeason.entries.size) { index ->
        val x = a.getOrNull(index)?.coerceAtLeast(0) ?: 0L
        x + (b.getOrNull(index)?.coerceAtLeast(0) ?: 0L).coerceAtMost(Long.MAX_VALUE - x)
    }
