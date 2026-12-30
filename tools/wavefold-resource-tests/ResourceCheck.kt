package app.wavefold.player

import app.wavefold.player.data.profile.SeasonalCelebration
import java.time.LocalDate
import app.wavefold.player.data.EmbeddedCoverCache
import java.io.File
import kotlin.concurrent.thread

fun main() {
    val mib = 1024L * 1024
    for (ram in listOf(2,3,4,6,8,12)) {
        for (heap in listOf(64,128,192,256,512,1024)) {
            val budget = DeviceResourceBudget.forDevice(false, ram * 1024L * mib, heap)
            check(budget.artworkBytes <= heap * mib / 5)
            if (ram <= 4 || heap <= 128) {
                check(budget.constrained && budget.tagWorkers == 2 && budget.artworkBytes <= 32*mib)
            } else {
                check(!budget.constrained && budget.tagWorkers == 3 && budget.artworkBytes <= 80*mib)
            }
        }
    }
    check(DeviceResourceBudget.forDevice(true, 8L*1024*mib, 512).constrained)
    check(DeviceResourceBudget.forDevice(false,0,128).constrained)
    for (year in 2026..2035) {
        for (day in 8..31) {
            val date = LocalDate.of(year,12,day)
            check(SeasonalCelebration.recapYear(date) == year)
            val season = SeasonalCelebration.on(date)
            check(season == when(day) {
                24,25 -> SeasonalCelebration.CHRISTMAS
                31 -> SeasonalCelebration.NEW_YEAR
                else -> null
            })
        }
        check(SeasonalCelebration.nextChange(LocalDate.of(year,12,26)) == LocalDate.of(year,12,31))
        check(SeasonalCelebration.on(LocalDate.of(year+1,1,1)) == SeasonalCelebration.NEW_YEAR)
        check(SeasonalCelebration.on(LocalDate.of(year+1,1,2)) == null)
        check(SeasonalCelebration.on(SeasonalCelebration.easter(year)) == SeasonalCelebration.EASTER)
        check(SeasonalCelebration.on(LocalDate.of(year,10,31)) == SeasonalCelebration.HALLOWEEN)
    }
    val dir = java.nio.file.Files.createTempDirectory("wf-art").toFile()
    try {
        val a = ByteArray(4096) { (it % 15).toByte() }
        val b = a.clone().apply { this[0] = 37 }
        val fileA = checkNotNull(EmbeddedCoverCache.store(dir, a))
        check(EmbeddedCoverCache.store(dir, a) == fileA)
        val fileB = checkNotNull(EmbeddedCoverCache.store(dir, b))
        check(fileA != fileB && fileA.readBytes().contentEquals(a) && fileB.readBytes().contentEquals(b))
        val c = ByteArray(65536) { (it % 19).toByte() }
        val files = java.util.Collections.synchronizedList(mutableListOf<File>())
        val workers = (1..8).map { thread { files += checkNotNull(EmbeddedCoverCache.store(dir,c)) } }
        workers.forEach(Thread::join)
        check(files.size == 8 && files.toSet().size == 1 && files[0].readBytes().contentEquals(c))
        check(dir.listFiles()!!.size == 3 && EmbeddedCoverCache.store(dir,null) == null)
        check(EmbeddedCoverCache.store(fileA,c) == null)
    } finally { dir.deleteRecursively() }
    println("PASS: shared identical artwork, equal-size edits, concurrent atomic writes")
    println("PASS: 38 resource profiles; 10 years of Recap/holiday scheduling; original Recap window unchanged")
}
