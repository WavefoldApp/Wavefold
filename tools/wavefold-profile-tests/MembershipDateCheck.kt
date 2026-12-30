package app.wavefold.player.ui.screens

import java.time.YearMonth
import java.util.Locale

fun main() {
    val month = YearMonth.of(2026, 12)
    check(formatMembershipMonth(month, Locale.forLanguageTag("pt-BR"), "MMMM y") == "dezembro de 2026")
    check(formatMembershipMonth(month, Locale.ENGLISH, "MMMM y") == "December 2026")
    check(formatMembershipMonth(month, Locale.FRENCH, "MMMM y") == "décembre 2026")
    check(formatMembershipMonth(month, Locale.JAPANESE, "y年M月") == "2026年12月")
    check(formatMembershipMonth(month, Locale.forLanguageTag("ru"), "LLLL y 'г.'").contains("декабрь"))
    val locales = listOf("ar","de","en","es","fa","fr","he","hi","id","it","ja","ko","nl","pl","pt-BR","ru","sv","th","tr","uk","vi","zh","zh-Hant","zh-HK","zh-TW")
    for (tag in locales) {
        val text = formatMembershipMonth(month, Locale.forLanguageTag(tag), "LLLL uuuu")
        check(text.isNotBlank() && !text.contains("/26"))
        check(formatMembershipMonth(month, Locale.forLanguageTag(tag), "[invalid").isNotBlank())
    }
    println("PASS: localized full month/year, Brazilian Portuguese, Japanese order, standalone Russian month, 25 locale fallbacks")
}
