package app.wavefold.player.data.profile

import java.time.LocalDate
import java.time.YearMonth
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.math.roundToInt

internal data class MembershipOrigin(val month: YearMonth, val date: LocalDate?) {
    init { require(date == null || YearMonth.from(date) == month) }

    /** Feb 29 is observed on Feb 28 in non-leap years, never before one civil year. */
    fun anniversaryYear(today: LocalDate): Int? {
        val origin = date ?: return null
        val years = today.year - origin.year
        return years.takeIf { it > 0 && origin.plusYears(it.toLong()) == today }
    }
}

internal fun resolveMembershipOrigin(
    savedMonth: YearMonth?, savedDate: LocalDate?, installedDate: LocalDate?,
    oldestListeningMonth: YearMonth?, today: LocalDate,
): MembershipOrigin? {
    // A previously persisted creation date cannot be rewritten just because
    // the device clock or timezone was moved backwards.
    val validSavedDate = savedDate
    val validSavedMonth = savedMonth
    val installed = installedDate?.takeUnless { it > today }
    // For a migrated profile the stored month is authoritative. Android's
    // first-install timestamp can establish a day only in that same month.
    if (validSavedMonth != null) return MembershipOrigin(
        validSavedMonth,
        validSavedDate?.takeIf { YearMonth.from(it) == validSavedMonth }
            ?: installed?.takeIf { YearMonth.from(it) == validSavedMonth },
    )
    if (validSavedDate != null) return MembershipOrigin(YearMonth.from(validSavedDate), validSavedDate)
    val history = oldestListeningMonth?.takeUnless { it > YearMonth.from(today) }
    val month = listOfNotNull(installed?.let(YearMonth::from), history).minOrNull() ?: return null
    return MembershipOrigin(month, installed?.takeIf { YearMonth.from(it) == month })
}

/** A deterministic edition keyed by an independent random profile seed and
 * membership year. The local-only seed survives backup but never leaves the
 * profile in network traffic. Full artwork is generated; Android launcher
 * aliases themselves are a finite, predeclared bank. */
internal data class PersonalAnniversaryEdition(
    val accent:Long,val secondary:Long,val background:Long,val signature:List<Int>,
    val launcherVariant:Int,
) {
    companion object {
        const val SEED_KEY="anniversary_identity_seed"
        private val seedPattern=Regex("[0-9a-f]{32}")
        fun validSeed(value:String?)=value!=null && seedPattern.matches(value)
        private fun color(h:Double,s:Double,l:Double):Long {
            val c=(1-abs(2*l-1))*s
            val x=c*(1-abs((h/60)%2-1))
            val m=l-c/2
            val rgb=when(h.toInt()/60){0->listOf(c,x,0.0);1->listOf(x,c,0.0);2->listOf(0.0,c,x);3->listOf(0.0,x,c);4->listOf(x,0.0,c);else->listOf(c,0.0,x)}
            return rgb.fold(0xffL){acc,v->(acc shl 8) or ((v+m)*255).roundToInt().coerceIn(0,255).toLong()}
        }
        fun forYear(seed:String?,year:Int):PersonalAnniversaryEdition? {
            if(!validSeed(seed) || year<=0)return null
            val hash=MessageDigest.getInstance("SHA-256")
            val profile=hash.digest(("wavefold-anniversary-v2/profile/"+seed).encodeToByteArray()).map{it.toInt() and 255}
            val digest=hash.digest(("wavefold-anniversary-v2/edition/"+seed+"/"+year).encodeToByteArray()).map{it.toInt() and 255}
            val hue=(profile[0]*360.0/256+(year-1)*137.50776405003785)%360
            val saturation=.46+digest[0]/255.0*.24
            val accent=color(hue,saturation,.60+digest[1]/255.0*.09)
            val secondary=color((hue+32+digest[2]/255.0*72)%360,.64,.73)
            val bg=color((hue+8)%360,.46,.22)
            val stride=listOf(1,5,7,11)[profile[2]%4]
            val alias=1+((profile[1]%12+((year.toLong()-1)*stride)%12)%12).toInt()
            return PersonalAnniversaryEdition(accent,secondary,bg,digest,alias)
        }
    }
}

internal data class AnniversaryProgress(
    val dayYear: Int? = null,
    val seenYears: Set<Int> = emptySet(),
    val celebrations: Boolean = true,
    val themeYear: Int? = null,
    val identitySeed: String? = null,
) {
    val reward get() = dayYear?.let { PersonalAnniversaryEdition.forYear(identitySeed,it) }
    val pendingYear: Int? get() = dayYear?.takeIf { celebrations && it !in seenYears }
    val activeTheme: PersonalAnniversaryEdition? get() = themeYear?.takeIf { it == dayYear }?.let { PersonalAnniversaryEdition.forYear(identitySeed,it) }
    fun dismiss(year: Int): AnniversaryProgress =
        if (year == dayYear) copy(seenYears = seenYears + year) else this
    fun allowCelebrations(enabled: Boolean): AnniversaryProgress = copy(
        celebrations = enabled, seenYears = if (!enabled && dayYear != null) seenYears + dayYear else seenYears
    )
}

internal object AnniversaryBackup {
    const val MONTH = "member_since_month"
    const val DATE = "member_since_date"
    const val SEEN = "anniversary_seen_years"
    const val ENABLED = "anniversary_enabled"
    val SEED = PersonalAnniversaryEdition.SEED_KEY
    val keys = setOf(MONTH, DATE, SEEN, ENABLED, SEED)

    fun validate(values: Map<String, String>) {
        val month = values[MONTH]?.let { YearMonth.parse(it) }
        values[DATE]?.let { require(it.length == 10 && month != null && YearMonth.from(LocalDate.parse(it)) == month) }
        values[SEEN]?.let { require(it.length <= 800 && (it.isEmpty() || it.split(',').all { token ->
            token.toIntOrNull()?.let { y -> y in 1..200 && y.toString() == token } == true
        })) }
        require(values[SEED] == null || PersonalAnniversaryEdition.validSeed(values[SEED]))
        require(values[ENABLED] == null || values[ENABLED] in setOf("true", "false"))
    }

    fun merge(existing: Map<String, String>, values: Map<String, String>, rollback: Boolean): Map<String, String> {
        val restored = values.filterKeys { it in keys }
        if (rollback) return restored
        if (restored[MONTH] == null) return existing
        val sameOrigin = existing[MONTH] != null && existing[MONTH] == restored[MONTH] &&
            (existing[SEED] == null || restored[SEED] == null || existing[SEED] == restored[SEED]) &&
            (existing[DATE] == null || restored[DATE] == null || existing[DATE] == restored[DATE])
        if (!sameOrigin) return restored
        val write = restored.toMutableMap()
        if (write[DATE] == null) existing[DATE]?.let { write[DATE] = it }
        if (write[SEED] == null) existing[SEED]?.let { write[SEED] = it }
        val seen = (existing[SEEN].orEmpty().split(',') + write[SEEN].orEmpty().split(','))
            .mapNotNull { it.toIntOrNull() }.toSortedSet()
        write[SEEN] = seen.joinToString(",")
        if (write[ENABLED] == null) existing[ENABLED]?.let { write[ENABLED] = it }
        return write
    }
}
