package app.wavefold.player.data

fun main() {
    val root="/storage/emulated/0/Music/Artist/"
    for(name in listOf("Song.AAC","Song.adts","Song.ALAC","Song.m4a","Song.mp4")) {
        check(LocalMediaRepository.isEligibleLocalMusic(60_000,name,root+name)) { name }
        check(LocalMediaRepository.isEligibleLocalMusic(0,name,root+name)) { "unknown duration $name" }
        check(!LocalMediaRepository.isEligibleLocalMusic(1_000,name,root+name))
        check(!LocalMediaRepository.isEligibleLocalMusic(60_000,name,"/storage/emulated/0/Notifications/$name"))
    }
    check(!LocalMediaRepository.isEligibleLocalMusic(60_000,"Not music.txt",root+"Not music.txt"))
    println("PASS: actual library import eligibility accepts AAC/ADTS/ALAC/M4A/MP4 and preserves duration/non-music path filtering")
}
