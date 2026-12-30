package app.wavefold.player.data.profile

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.Instant

private fun d(s: String) = LocalDate.parse(s)
private fun m(s: String) = YearMonth.parse(s)
fun main() {
    val origin = MembershipOrigin(m("2025-12"), d("2025-12-31"))
    check(origin.anniversaryYear(d("2026-12-30")) == null)
    check(origin.anniversaryYear(d("2026-12-31")) == 1)
    check(origin.anniversaryYear(d("2027-01-01")) == null)
    check(origin.anniversaryYear(d("2028-12-31")) == 3)
    val leap = MembershipOrigin(m("2024-02"), d("2024-02-29"))
    check(leap.anniversaryYear(d("2025-02-27")) == null)
    check(leap.anniversaryYear(d("2025-02-28")) == 1)
    check(leap.anniversaryYear(d("2028-02-29")) == 4)
    check(leap.anniversaryYear(d("2028-02-28")) == null)
    val legacy = resolveMembershipOrigin(m("2025-04"), null, d("2026-12-25"), m("2025-04"), d("2026-12-25"))
    check(legacy?.date == null && legacy?.anniversaryYear(d("2026-04-30")) == null)
    val matching = resolveMembershipOrigin(m("2025-04"), null, d("2025-04-09"), null, d("2026-12-25"))
    check(matching?.date == d("2025-04-09"))
    val restored = resolveMembershipOrigin(m("2025-04"), d("2025-04-09"), d("2026-12-25"), null, d("2026-12-25"))
    check(restored?.date == d("2025-04-09"))
    check(resolveMembershipOrigin(null, null, d("2026-12-25"), m("2025-12"), d("2026-12-25"))?.date == null)
    check(resolveMembershipOrigin(null, null, d("2026-12-25"), null, d("2026-12-25"))?.date == d("2026-12-25"))
    val timestamp = Instant.parse("2026-12-31T22:00:00Z")
    check(origin.anniversaryYear(timestamp.atZone(ZoneId.of("America/Sao_Paulo")).toLocalDate()) == 1)
    check(origin.anniversaryYear(timestamp.atZone(ZoneId.of("Asia/Tokyo")).toLocalDate()) == null)
    val seed = "0123456789abcdef0123456789abcdef"
    val seed2 = "abcdef0123456789abcdef0123456789"
    val edition=checkNotNull(PersonalAnniversaryEdition.forYear(seed,1))
    val pending = AnniversaryProgress(dayYear = 1,identitySeed=seed)
    check(pending.pendingYear == 1 && pending.reward == edition)
    check(pending.dismiss(1).pendingYear == null)
    check(pending.dismiss(1).copy(dayYear = 2).pendingYear == 2)
    check(pending.allowCelebrations(false).allowCelebrations(true).pendingYear == null)
    val active = pending.copy(themeYear = 1)
    check(active.activeTheme == edition && active.copy(dayYear = null).activeTheme == null)
    check((1..12).map { PersonalAnniversaryEdition.forYear(seed,it)?.launcherVariant }.toSet().size == 12)
    check((1..200).map { PersonalAnniversaryEdition.forYear(seed,it)?.signature }.toSet().size == 200)
    check(edition != PersonalAnniversaryEdition.forYear(seed2,1))
    check(edition == PersonalAnniversaryEdition.forYear(seed,1))
    check(PersonalAnniversaryEdition.forYear(seed,13)!=null)
    check(PersonalAnniversaryEdition.forYear(null,1)==null)
    check(PersonalAnniversaryEdition.forYear(seed,0)==null)
    check((1..10000).map { i -> PersonalAnniversaryEdition.forYear(i.toString(16).padStart(32,'0'),1)?.signature }.toSet().size==10000)
    check((edition.accent ushr 24)==255L)
    check(pending.copy(dayYear=null).reward==null)
    // Locale is a presentation choice, never used to parse the stored ISO day.
    val previous = java.util.Locale.getDefault()
    try {
        for (locale in listOf(java.util.Locale.JAPAN, java.util.Locale.US, java.util.Locale.forLanguageTag("pt-BR"))) {
            java.util.Locale.setDefault(locale)
            check(origin.anniversaryYear(LocalDate.parse("2026-12-31")) == 1)
        }
    } finally { java.util.Locale.setDefault(previous) }
    check(resolveMembershipOrigin(m("2025-04"), d("2025-04-09"), null, null, d("2025-04-01"))?.date == d("2025-04-09"))
    val backup = mapOf("member_since_month" to "2025-04", "member_since_date" to "2025-04-09", "anniversary_seen_years" to "1,2", "anniversary_enabled" to "false")
    AnniversaryBackup.validate(backup)
    val old = mapOf("member_since_month" to "2025-04", "anniversary_seen_years" to "1")
    check(AnniversaryBackup.merge(backup, old, false) == backup)
    check(AnniversaryBackup.merge(backup, emptyMap(), false) == backup)
    check(AnniversaryBackup.merge(backup, old, true) == old)
    check(runCatching { AnniversaryBackup.validate(backup + ("member_since_date" to "2025-05-09")) }.isFailure)
    check(runCatching { AnniversaryBackup.validate(backup + ("anniversary_seen_years" to "bad")) }.isFailure)
    check(AnniversaryBackup.merge(backup, mapOf("member_since_month" to "2025-05"), false)["member_since_date"] == null)
    val personalBackup=backup+(PersonalAnniversaryEdition.SEED_KEY to seed)
    AnniversaryBackup.validate(personalBackup)
    check(AnniversaryBackup.merge(personalBackup,old,false)[PersonalAnniversaryEdition.SEED_KEY]==seed)
    check(AnniversaryBackup.merge(personalBackup,personalBackup+(PersonalAnniversaryEdition.SEED_KEY to seed2),false)[PersonalAnniversaryEdition.SEED_KEY]==seed2)
    check(runCatching{AnniversaryBackup.validate(personalBackup+(PersonalAnniversaryEdition.SEED_KEY to "bad"))}.isFailure)
    println("Personalized anniversary: 10,000 profiles, 200 years and date/backup checks passed")
}
