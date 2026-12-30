package app.wavefold.player.data.profile

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt

/** A local calendar milestone, independent of optional annual celebrations.
 * A legacy profile with only a month never claims a milestone early. */
internal data class MembershipAge(val years: Int, val months: Int, val days: Int?)

internal data class MembershipBadge(val count: Int, val annual: Boolean, val colors: List<Long>, val age: MembershipAge, val progress: Float, val daysUntilNext: Int) {
    val nextCount get() = if (annual) count + 1 else if (count == 11) 1 else count + 1
    val nextAnnual get() = annual || count == 11
    fun unlocked(count: Int, annual: Boolean) = if (annual) this.annual && count <= this.count else this.annual || count <= this.count
    companion object {
        private val monthly = listOf(0xFF918E91L, 0xFF9C848AL, 0xFFA67B82L, 0xFFB0717BL, 0xFFBB6774L, 0xFFC65E6CL, 0xFFD05465L, 0xFFDA4A5EL, 0xFFE54057L, 0xFFF0374FL, 0xFFFA2D48L)
        private val annualColors = listOf(
            listOf(0xFFFF8998L, 0xFFFA2D48L, 0xFFA61A3AL),
            listOf(0xFFFFBA80L, 0xFFF47B26L, 0xFFD34B13L),
            listOf(0xFFFFE9A1L, 0xFFD8AB37L, 0xFFB6871BL),
            listOf(0xFFC2F6B0L, 0xFF50B66AL, 0xFF0D8051L),
            listOf(0xFFA0F4EFL, 0xFF2AAEA8L, 0xFF087D91L),
            listOf(0xFF88B9FFL, 0xFF3966DEL, 0xFF1D3CA1L),
            listOf(0xFFE6C8FFL, 0xFFB17CE2L, 0xFF9170D5L),
            listOf(0xFFFFB8E4L, 0xFFDE62B6L, 0xFFA64091L),
            listOf(0xFFFFB5D9L, 0xFFB88BEBL, 0xFF67C9E5L),
            listOf(0xFFFF888BL, 0xFFFFC967L, 0xFFDCF478L, 0xFF6DE6C0L, 0xFF61C4F8L, 0xFFB28AF2L, 0xFFF391D2L)
        )

        private fun hsl(hue: Double, saturation: Double, lightness: Double): Long {
            val h = ((hue % 360) + 360) % 360
            val c = (1 - abs(2 * lightness - 1)) * saturation
            val x = c * (1 - abs((h / 60) % 2 - 1))
            val m = lightness - c / 2
            val rgb = when (h.toInt() / 60) {
                0 -> listOf(c,x,0.0); 1 -> listOf(x,c,0.0); 2 -> listOf(0.0,c,x)
                3 -> listOf(0.0,x,c); 4 -> listOf(x,0.0,c); else -> listOf(c,0.0,x)
            }
            return rgb.fold(0xffL) { a, b -> (a shl 8) or ((b+m)*255).roundToInt().coerceIn(0,255).toLong() }
        }
        fun name(count: Int, annual: Boolean): String? = if (annual) listOf(
            "Ruby", "Topaz", "Citrine", "Emerald", "Turquoise", "Sapphire", "Amethyst", "Rose Quartz", "Opal", "Prism"
        ).getOrNull(count - 1) ?: "Prism ${count}" else null
        fun palette(count: Int, annual: Boolean): List<Long> {
            if (!annual) return listOf(if (count == 0) 0xFF73767CL else monthly[count.coerceIn(1,11)-1])
            return annualColors.getOrNull(count - 1) ?: run {
                val hue = (count.toDouble() * 137.50776405003785) % 360
                val contrast = listOf(37.0, 91.0, 139.0, 181.0, 233.0)[count % 5]
                val intensity = listOf(.56, .70, .84)[count % 3]
                val luminosity = listOf(.53, .60, .68, .74)[count % 4]
                listOf(hsl(hue,intensity,.81), hsl(hue+contrast,intensity,luminosity), hsl(hue-contrast*.62,.72,.68))
            }
        }
        fun at(origin: MembershipOrigin?, today: LocalDate): MembershipBadge? {
            val start = origin?.date ?: origin?.month?.atEndOfMonth() ?: return null
            if (today < start) {
                // A legacy month-only profile may already exist before that month ends.
                // Show the starter but never unlock its first month earlier than the conservative date.
                if (origin?.date == null && origin?.month == YearMonth.from(today)) {
                    return MembershipBadge(0, false, palette(0,false), MembershipAge(0,0,null), 0f,
                        ChronoUnit.DAYS.between(today,start.plusMonths(1)).toInt())
                }
                return null
            }
            val months = (today.year - start.year) * 12 + today.monthValue - start.monthValue
            val completeMonths = months - if (today < start.plusMonths(months.toLong())) 1 else 0
            val completeYears = completeMonths / 12
            val age = MembershipAge(completeYears, completeMonths % 12,
                if (origin?.date != null) ChronoUnit.DAYS.between(start.plusMonths(completeMonths.toLong()), today).toInt() else null)
            val annual = completeYears >= 1
            val count = if (annual) completeYears else completeMonths
            val current = start.plusMonths(if (annual) completeYears.toLong()*12 else completeMonths.toLong())
            val next = start.plusMonths(if (annual) (completeYears.toLong()+1)*12 else completeMonths.toLong()+1)
            val elapsed = ChronoUnit.DAYS.between(current, today)
            val span = ChronoUnit.DAYS.between(current, next).coerceAtLeast(1)
            val progress = (elapsed.toFloat()/span.toFloat()).coerceIn(0f,1f)
            return MembershipBadge(count, annual, palette(count,annual), age, progress,
                ChronoUnit.DAYS.between(today,next).toInt().coerceAtLeast(0))
        }
    }
}
