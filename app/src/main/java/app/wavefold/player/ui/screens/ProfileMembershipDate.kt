package app.wavefold.player.ui.screens

import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle
import java.util.Locale

/** Display the existing recorded month, without inventing a day. */
internal fun formatMembershipMonth(month: YearMonth, locale: Locale, localizedPattern: String): String {
    val fallback = if (locale.language == "pt") "MMMM 'de' uuuu" else "LLLL uuuu"
    val pattern = if (locale.language == "pt") fallback else localizedPattern
    fun format(value: String) = month.format(
        DateTimeFormatter.ofPattern(value, locale).withDecimalStyle(DecimalStyle.of(locale)),
    )
    return runCatching { format(pattern) }.getOrElse { format(fallback) }
}
