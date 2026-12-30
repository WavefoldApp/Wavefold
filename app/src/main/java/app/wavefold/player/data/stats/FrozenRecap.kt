package app.wavefold.player.data.stats

import app.wavefold.player.data.model.Song
import kotlinx.serialization.Serializable
import java.time.YearMonth

/** Only the fields needed to replay recorded local files or existing catalogue references. */
@Serializable
internal data class FrozenRecapSong(
    val id: String, val title: String, val artist: String, val artwork: String?,
    val artistId: String?, val albumId: String?, val album: String?, val localUri: String?,
) {
    fun song() = Song(videoId = id, title = title, artist = artist, thumbnailUrl = artwork,
        artistId = artistId, albumId = albumId, albumName = album, localUri = localUri)
    companion object {
        fun of(song: Song) = FrozenRecapSong(song.videoId, song.title, song.artist, song.thumbnailUrl,
            song.artistId, song.albumId, song.albumName,
            song.localUri ?: song.videoId.takeIf { it.startsWith("content://") || it.startsWith("file://") })
    }
}
@Serializable
internal data class FrozenRankedSong(val song: FrozenRecapSong, val ms: Long, val plays: Int) {
    fun ranked() = RankedSong(song.song(), ms, plays)
    companion object { fun of(ranked: RankedSong) = FrozenRankedSong(FrozenRecapSong.of(ranked.song), ranked.ms, ranked.plays) }
}
@Serializable
internal data class FrozenMonthTop(val month: String, val song: FrozenRankedSong)

@Serializable
internal data class FrozenRecap(
    val year: Int,
    val totalMs: Long,
    val totalPlays: Int,
    val songs: List<FrozenRankedSong>,
    val artists: List<RankedEntry>,
    val albums: List<RankedEntry>,
    val genres: List<RankedEntry>,
    val hours: List<Long>,
    val busiestDay: String?,
    val busiestDayMs: Long,
    val since: String?,
    val dayMs: Map<String, Long>,
    val monthTops: List<FrozenMonthTop>,
    val busiestDaySong: FrozenRecapSong?,
    val playlist: List<FrozenRecapSong>,
    val schema: Int = 1,
) {
    fun story(): ReplayYearData = ReplayYearData(year, ReplaySummary(
        period = ReplayPeriod.THIS_YEAR, label = year.toString(), totalMs = totalMs, totalPlays = totalPlays,
        songs = songs.map { it.ranked() }, artists = artists, albums = albums, genres = genres,
        hourOfDay = hours, busiestDay = busiestDay, busiestDayMs = busiestDayMs, distinctSongs = songs.size,
        distinctArtists = artists.size, distinctAlbums = albums.size, since = since, dailyListening = dayMs,
    ), dayMs, monthTops.map { ReplayMonthTop(YearMonth.parse(it.month), it.song.ranked()) }, busiestDaySong?.song(), playlist.size)

    fun playlistTracks(): List<Song> = playlist.map { it.song() }

    companion object {
        fun of(data: ReplayYearData, playlist: List<Song>): FrozenRecap {
            val s = data.summary
            return FrozenRecap(data.year, s.totalMs, s.totalPlays, s.songs.map(FrozenRankedSong::of),
                s.artists, s.albums, s.genres, s.hourOfDay, s.busiestDay, s.busiestDayMs, s.since,
                data.dayMs, data.monthTops.map { FrozenMonthTop(it.month.toString(), FrozenRankedSong.of(it.song)) },
                data.busiestDaySong?.let(FrozenRecapSong::of), playlist.map(FrozenRecapSong::of))
        }
    }
}
