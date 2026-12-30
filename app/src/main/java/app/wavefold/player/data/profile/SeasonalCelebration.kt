package app.wavefold.player.data.profile

import java.time.LocalDate
import java.time.Month

/** Local civil dates; no network, account or persistent changes to user theme. */
internal enum class SeasonalCelebration {
    CHRISTMAS, NEW_YEAR, EASTER, HALLOWEEN;

    companion object {
        fun recapYear(day: LocalDate): Int? =
            day.year.takeIf { day.month == Month.DECEMBER && day.dayOfMonth >= 8 }

        // Gregorian computus. Easter is movable; no fixed annual lookup table.
        fun easter(year: Int): LocalDate {
            val a = year % 19
            val b = year / 100; val c = year % 100
            val d = b / 4; val e = b % 4
            val f = (b + 8) / 25; val g = (b - f + 1) / 3
            val h = (19*a + b - d - g + 15) % 30
            val i = c / 4; val k = c % 4
            val l = (32 + 2*e + 2*i - h - k) % 7
            val m = (a + 11*h + 22*l) / 451
            val n = h + l - 7*m + 114
            return LocalDate.of(year, n/31, n%31+1)
        }
        fun on(day: LocalDate): SeasonalCelebration? = when {
            day.month == Month.DECEMBER && day.dayOfMonth == 31 ||
                day.month == Month.JANUARY && day.dayOfMonth == 1 -> NEW_YEAR
            day.month == Month.DECEMBER && day.dayOfMonth in 24..25 -> CHRISTMAS
            day.month == Month.OCTOBER && day.dayOfMonth == 31 -> HALLOWEEN
            day == easter(day.year) -> EASTER
            else -> null
        }
        fun nextChange(day: LocalDate): LocalDate {
            val now = on(day)
            return generateSequence(day.plusDays(1)) { it.plusDays(1) }.first { on(it) != now }
        }
    }
}
