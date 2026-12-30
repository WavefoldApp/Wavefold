package app.wavefold.player.data.profile
import java.time.LocalDate
import java.time.YearMonth
fun main() {
    val date=LocalDate.parse("2026-01-31")
    val origin=MembershipOrigin(YearMonth.from(date),date)
    val starter=checkNotNull(MembershipBadge.at(origin,date))
    check(starter.count==0 && !starter.annual && starter.age==MembershipAge(0,0,0))
    check(starter.colors==listOf(0xFF73767CL) && starter.progress==0f && starter.nextCount==1)
    check(starter.unlocked(0,false) && !starter.unlocked(1,false))
    check(MembershipBadge.at(origin,date.plusDays(1))?.count==0)
    check(MembershipBadge.at(origin,date.plusMonths(1).minusDays(1))?.let { it.count==0 && it.daysUntilNext==1 && it.progress>.9f }==true)
    val monthly=(1..11).map {
        val actual=checkNotNull(MembershipBadge.at(origin,date.plusMonths(it.toLong())))
        check(actual.count==it && !actual.annual && actual.colors.size==1);actual.colors
    }
    check(monthly.toSet().size==11)
    check(monthly.last().single()==0xFFFA2D48L)
    check(monthly.zipWithNext().all { (prev,next) ->
        val p=prev.single(); val n=next.single()
        ((n shr 16) and 255L) > ((p shr 16) and 255L) &&
        ((n shr 8) and 255L) < ((p shr 8) and 255L)
    })
    val annual=(1..200).map {
        val actual=checkNotNull(MembershipBadge.at(origin,date.plusYears(it.toLong())))
        check(actual.annual && actual.count==it && actual.colors.size==(if (it==10) 7 else 3))
        check(MembershipBadge.at(origin,date.plusYears(it.toLong()).plusMonths(1))?.colors==actual.colors);actual.colors
    }
    check(annual.toSet().size==200)
    check(annual.first()==listOf(0xFFFF8998L,0xFFFA2D48L,0xFFA61A3AL))
    check(annual.take(10).map { it[1] }==listOf(0xFFFA2D48L,0xFFF47B26L,0xFFD8AB37L,0xFF50B66AL,0xFF2AAEA8L,0xFF3966DEL,0xFFB17CE2L,0xFFDE62B6L,0xFFB88BEBL,0xFFFFC967L))
    check(MembershipBadge.at(origin,LocalDate.parse("2027-03-15"))?.age==MembershipAge(1,1,15))
    check(MembershipBadge.at(origin,LocalDate.parse("2026-02-28"))?.age==MembershipAge(0,1,0))
    check(MembershipBadge.at(origin,date.plusYears(10))?.colors?.size==7)
    val first=checkNotNull(MembershipBadge.at(origin,date.plusMonths(1)))
    check(first.progress==0f && first.nextCount==2 && !first.nextAnnual && first.unlocked(1,false) && !first.unlocked(2,false))
    val nearly=checkNotNull(MembershipBadge.at(origin,date.plusYears(1).minusDays(1)))
    check(nearly.count==11 && nearly.nextAnnual && nearly.nextCount==1 && nearly.daysUntilNext==1 && nearly.progress>.9f)
    val earned=checkNotNull(MembershipBadge.at(origin,date.plusYears(1)))
    check(earned.progress==0f && earned.unlocked(11,false) && earned.unlocked(1,true) && !earned.unlocked(2,true))
    check(MembershipBadge.name(1,true)=="Ruby" && MembershipBadge.name(2,true)=="Topaz")
    val leap=MembershipOrigin(YearMonth.parse("2024-02"),LocalDate.parse("2024-02-29"))
    check(MembershipBadge.at(leap,LocalDate.parse("2025-02-28"))?.annual==true)
    val month=MembershipOrigin(YearMonth.parse("2026-01"),null)
    check(MembershipBadge.at(month,LocalDate.parse("2026-02-27"))?.count==0)
    check(MembershipBadge.at(month,LocalDate.parse("2026-01-02"))?.let {it.count==0 && it.age.days==null && it.progress==0f}==true)
    check(MembershipBadge.at(month,LocalDate.parse("2026-02-28"))?.count==1)
    check(MembershipBadge.at(month,LocalDate.parse("2026-03-15"))?.age?.days==null)
    check(MembershipBadge.at(null,date)==null)
    check(MembershipBadge.at(origin,date.minusDays(1))==null)
    println("PASS: starter, all 11 monthly and 200 annual milestones, no early unlocks, month-end/leap handling, annual gradients unique for 200 years.")
}
