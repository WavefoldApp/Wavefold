package app.wavefold.player.data

import app.wavefold.player.data.model.Song
import java.util.Locale

/**
 * Album identity and track credits are different. Prefer the declared
 * ALBUMARTIST tag; a featured track's artist string is not an album credit.
 * When tags are missing, use a consistent primary credit across the release.
 */
internal object LocalAlbumCredit {
    private fun clean(value:String?):String? = value?.trim()?.takeUnless {
        it.isBlank() || it.equals("<unknown>",true) || it.equals("Unknown Artist",true)
    }
    private fun key(value:String) = LocalAdvisoryMatch.key(value)
    fun lead(song:Song):String? = clean(song.artists.firstOrNull()?.name)
        ?: clean(song.artist)?.let { credit ->
            LocalTrackCredits.displayNames(song.title,credit,albumArtist=song.localAlbumArtist).firstOrNull()
        }

    data class Credit(val display:String, val declared:Boolean, val owners:List<String> = listOf(display)) {
        fun owns(name:String):Boolean = owners.any { LocalTrackCredits.displayKey(it)==LocalTrackCredits.displayKey(name) }
    }
    private fun winner(values:List<String>):String? {
        if(values.isEmpty()) return null
        val counts=values.groupingBy(::key).eachCount()
        val best=counts.maxByOrNull { it.value } ?: return null
        if(best.value*2 <= values.size) return null
        return values.firstOrNull { key(it)==best.key }
    }
    fun resolve(songs:List<Song>):Credit? {
        val tagged=songs.mapNotNull { clean(it.localAlbumArtist) }
        if(tagged.isNotEmpty()) return winner(tagged)?.let { byline ->
            val names=songs.flatMap { row -> LocalTrackCredits.independentNames(row.title,row.artist,row.localAlbumArtist,row.artists.map { it.name }) }
            val known=names.map(LocalTrackCredits::displayKey).toSet()
            // Only track identities actually named by ALBUMARTIST may
            // corroborate a split; never promote a guest to album co-owner.
            val albumKey=LocalTrackCredits.displayKey(byline)
            val components=LocalTrackCredits.artistList(byline).flatMap { it.split(Regex("(?i)\\s+(?:&|and|x|×|with)\\s+")) }
                .map(LocalTrackCredits::displayKey).toSet()
            val structured=songs.flatMap { row -> row.artists.map { it.name } }.distinctBy(LocalTrackCredits::displayKey)
                .filter { LocalTrackCredits.displayKey(it) == albumKey || LocalTrackCredits.displayKey(it) in components }
            Credit(byline,true,LocalTrackCredits.displayNames("",byline,known,byline,structured))
        }
        return winner(songs.mapNotNull(::lead))?.let { Credit(it,false) }
    }
}
