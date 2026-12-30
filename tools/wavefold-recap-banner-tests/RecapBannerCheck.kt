package app.wavefold.player.data.stats
import app.wavefold.player.data.profile.SeasonalCelebration
import java.time.LocalDate

fun main() {
    for(year in 2026..2040) {
        val before=SeasonalCelebration.recapYear(LocalDate.of(year,12,7))
        val first=SeasonalCelebration.recapYear(LocalDate.of(year,12,8))
        val last=SeasonalCelebration.recapYear(LocalDate.of(year,12,31))
        val expired=SeasonalCelebration.recapYear(LocalDate.of(year+1,1,1))
        check(before==null && first==year && last==year && expired==null)
        check(!RecapBannerPolicy.visible(before,false))
        check(RecapBannerPolicy.visible(first,false))
        check(RecapBannerPolicy.visible(last,false))
        check(!RecapBannerPolicy.visible(first,true))
        check(!RecapBannerPolicy.visible(expired,false))
        check(RecapBannerPolicy.markViewed(first,false,true,false)==null)
        check(RecapBannerPolicy.markViewed(first,true,false,false)==null)
        check(RecapBannerPolicy.markViewed(first,true,true,true)==null)
        check(RecapBannerPolicy.markViewed(first,true,true,false)==year)
        check(RecapBannerPolicy.preferenceKey(year)!=RecapBannerPolicy.preferenceKey(year+1))
    }
    println("PASS: 15 annual cycles, date boundaries, per-year seen key, successful view only, no error/loading dismissal")
}
