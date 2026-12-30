package app.wavefold.player.playback

import android.content.SharedPreferences
import app.wavefold.player.data.model.ArtistRef
import app.wavefold.player.data.model.PlaybackSourceType
import app.wavefold.player.data.model.Song

fun main() {
    val prefs = FakeSharedPreferences()
    val progress=FakeSharedPreferences()
    // Legacy snapshots before the journal retain their exact saved playhead.
    prefs.edit().putString("queue","""{"tracks":[{"id":"legacy-a","title":"A","artist":"X"},{"id":"legacy-b","title":"B","artist":"X"}]}""")
        .putInt("index",1).putLong("position",32123L).commit()
    LastPlayed.initForTesting(prefs,testProgress=progress)
    check(LastPlayed.load()?.let{it.songs[it.index].videoId=="legacy-b" && it.positionMs==32123L}==true)
    // An explicit opt-out wipes prior content.
    prefs.edit().putString("queue", "old").putInt("index", 0).commit()
    LastPlayed.initForTesting(prefs, enabled = false,testProgress=progress)
    check(prefs.all.isEmpty())
    val songs = List(100) {
        Song(
            videoId = "song-$it", title = "Track $it", artist = "Artists",
            thumbnailUrl = null, artists = listOf(ArtistRef("Feature", "artist-id")),
            albumId = "album-id", queueEntryId = "entry-$it", trackNumber = it + 1,
            localAlbumPageId="local-release-id",localAlbumArtist="Album artist",
            localReleaseDate="2026",discNumber=2,localDateModifiedSeconds=123L,
        )
    }
    LastPlayed.saveQueue(songs, 50, 50_123L)
    check(LastPlayed.load() == null && prefs.all.isEmpty())
    // First launch and upgrades default to enabled.
    LastPlayed.initForTesting(prefs,testProgress=progress)
    LastPlayed.saveQueue(songs, 50, 50_123L)
    val stored = checkNotNull(LastPlayed.load())
    check(stored.songs.size == 75)
    check(stored.index == 25)
    check(stored.positionMs == 50_123L)
    check(stored.songs[stored.index].queueEntryId == "entry-50")
    check(stored.songs[stored.index].artists.single().browseId == "artist-id")
    check(stored.songs[stored.index].albumId == "album-id")
    check(stored.songs[stored.index].localAlbumPageId=="local-release-id")
    check(stored.songs[stored.index].localAlbumArtist=="Album artist")
    check(stored.songs[stored.index].discNumber==2)
    check(stored.songs[stored.index].localDateModifiedSeconds==123L)
    LastPlayed.initForTesting(prefs,testProgress=progress)
    check(LastPlayed.load()?.positionMs == 50_123L) // retained at upgrade/cold start
    check(LastPlayed.savePlaybackState(25,73_123L,"song-50","entry-50",immediately=true))
    check(LastPlayed.load()?.positionMs == 73_123L)
    val baseWrites=prefs.applyCount
    repeat(1000) { i ->
        check(LastPlayed.savePlaybackState(25,80_000L+i,"song-50","entry-50"))
    }
    check(prefs.applyCount==baseWrites) // no rewrite of the 75-track JSON
    check(progress.all.size<=5)
    // A stale index or duplicate occurrence after reorder is not accepted.
    check(!LastPlayed.savePlaybackState(25,999_999L,"song-50","other-occurrence"))
    check(!LastPlayed.savePlaybackState(26,999_999L,"song-50","entry-50"))
    check(LastPlayed.load()?.positionMs==80_999L)
    // Replacing the queue atomically resets old position, even if the old
    // journal survived a process death after the new base was committed.
    LastPlayed.saveQueueImmediately(songs.take(2).reversed(), 1, 0L)
    LastPlayed.initForTesting(prefs,testProgress=progress)
    check(LastPlayed.load()?.let{it.songs[it.index].videoId=="song-0"&&it.positionMs==0L}==true)
    // New token + bad entry/index must fall back to the base, not seek wrong file.
    val record=prefs.getString("queue_record",null)
    progress.edit().putString("progress_record",record).putInt("progress_index",0)
        .putString("progress_media","song-0").putString("progress_entry","entry-0")
        .putLong("progress_position",999_999L).commit()
    check(LastPlayed.load()?.let{it.songs[it.index].videoId=="song-0"&&it.positionMs==0L}==true)
    check(LastPlayed.savePlaybackState(1,44_001L,"song-0","entry-0",immediately=true))
    LastPlayed.initForTesting(prefs,testProgress=progress)
    check(LastPlayed.load()?.positionMs==44_001L)
    // Repeated identical queue commits should not touch the base JSON.
    val repeatedWrites=prefs.applyCount
    LastPlayed.saveQueue(songs.take(2).reversed(),1,45_002L)
    check(prefs.applyCount==repeatedWrites)
    // Million logical tracks represented lazily: at most a 76-row physical snapshot is read.
    var physicalReads=0
    val million=object:AbstractList<Song>() {
        override val size=1_000_000
        override fun get(index:Int):Song { physicalReads++;return songs[index%100].copy(queueEntryId="million-$index") }
    }
    LastPlayed.saveQueue(million,500_000,55_123L)
    val boundedMillion=checkNotNull(LastPlayed.load())
    check(physicalReads<=76&&boundedMillion.songs.size==76)
    check(boundedMillion.songs[boundedMillion.index].queueEntryId=="million-500000")
    check(boundedMillion.positionMs==55_123L)
    LastPlayed.setEnabled(false)
    LastPlayed.saveQueueImmediately(songs, 10, 984L)
    LastPlayed.savePlaybackState(11,2L,"song-11","entry-11")
    check(LastPlayed.load() == null && prefs.all.isEmpty() && progress.all.isEmpty())
    LastPlayed.setEnabled(true)
    check(LastPlayed.load() == null)

    // Missing/revoked tracks cannot move the saved playhead to another song.
    val duplicates = listOf(songs[0], songs[1], songs[0].copy(queueEntryId = "duplicate"), songs[2])
    val exact = checkNotNull(QueueResumePlan.select(duplicates, 2, 24_421L) {
        it.queueEntryId != "entry-1"
    })
    check(exact.index == 1 && exact.songs[exact.index].queueEntryId == "duplicate" && exact.positionMs == 24_421L)
    val next = checkNotNull(QueueResumePlan.select(duplicates, 1, 24_421L) {
        it.queueEntryId != "entry-1"
    })
    check(next.index == 1 && next.songs[next.index].queueEntryId == "duplicate" && next.positionMs == 0L)
    val prior = checkNotNull(QueueResumePlan.select(duplicates, 3, 24_421L) { it.queueEntryId != "entry-2" })
    check(prior.index == 2 && prior.positionMs == 0L)
    check(QueueResumePlan.select(duplicates, 3, 24_421L) { false } == null)
    check(QueueResumePlan.select(duplicates, 5, 24_421L) { true } == null)

    // Existing logical store cannot resurrect stale state after opting out.
    val logicalPrefs = FakeSharedPreferences()
    BoundedContextPersistence.initForTesting(logicalPrefs)
    val canonical = songs.take(2).map { it.copy(queueEntryId = null) }
    val source = QueueSource("Album", PlaybackSourceType.BROWSE, "album-id")
    val window = QueueWindow(2).startAt(0, shuffle = false)
    val context = ContextSnapshot("ctx", "BROWSE:album-id", "album-id", canonical, 1L, null,
        ContinuationState.EXHAUSTED)
    val state = BoundedContextPersistence.State(context, source, window.snapshot(),
        listOf(BoundedContextPersistence.Entry(songs[0], 0, 0L)), 0, 21_123L)
    BoundedContextPersistence.saveImmediately(state)
    check(BoundedContextPersistence.load()?.positionMs == 21_123L)
    BoundedContextPersistence.setEnabled(false)
    BoundedContextPersistence.save(state)
    BoundedContextPersistence.saveImmediately(state)
    BoundedContextPersistence.savePlaybackState("entry-0", 40_000)
    check(logicalPrefs.all.isEmpty() && BoundedContextPersistence.load() == null)
    BoundedContextPersistence.setEnabled(true)
    check(BoundedContextPersistence.load() == null)
    check(QueueResumePlan.MAX_LOGICAL_TRACKS < 10_000)
    println("QueueResumeCheck: legacy snapshot, 1M bounded to 76, revision/entry crash recovery, separate small journal (1000 progress updates), paused durability, reordering, unavailable rows, album metadata, opt-out and stale logical safety passed")
}

private class FakeSharedPreferences : SharedPreferences {
    private val data = mutableMapOf<String, Any?>()
    var applyCount=0
    var commitCount=0

    override fun getAll(): Map<String, *> = HashMap(data)
    override fun getString(key: String?, defValue: String?): String? = data[key] as? String ?: defValue
    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String?, defValues: Set<String>?): Set<String>? = data[key] as? Set<String> ?: defValues
    override fun getInt(key: String?, defValue: Int): Int = (data[key] as? Number)?.toInt() ?: defValue
    override fun getLong(key: String?, defValue: Long): Long = (data[key] as? Number)?.toLong() ?: defValue
    override fun getFloat(key: String?, defValue: Float): Float = (data[key] as? Number)?.toFloat() ?: defValue
    override fun getBoolean(key: String?, defValue: Boolean): Boolean = data[key] as? Boolean ?: defValue
    override fun contains(key: String?): Boolean = data.containsKey(key)
    override fun edit(): SharedPreferences.Editor = Editor(this)
    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}

    private class Editor(private val prefs: FakeSharedPreferences) : SharedPreferences.Editor {
        private val pending = mutableMapOf<String, Any?>()
        private val removed = mutableSetOf<String>()
        private var clearAll = false

        override fun putString(key: String?, value: String?): SharedPreferences.Editor {
            if (key != null) pending[key] = value
            return this
        }
        override fun putStringSet(key: String?, values: Set<String>?): SharedPreferences.Editor {
            if (key != null) pending[key] = values
            return this
        }
        override fun putInt(key: String?, value: Int): SharedPreferences.Editor { if (key != null) pending[key] = value; return this }
        override fun putLong(key: String?, value: Long): SharedPreferences.Editor { if (key != null) pending[key] = value; return this }
        override fun putFloat(key: String?, value: Float): SharedPreferences.Editor { if (key != null) pending[key] = value; return this }
        override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor { if (key != null) pending[key] = value; return this }
        override fun remove(key: String?): SharedPreferences.Editor { if (key != null) removed += key; return this }
        override fun clear(): SharedPreferences.Editor { clearAll = true; return this }
        override fun commit(): Boolean { prefs.commitCount++;apply(); return true }
        override fun apply() {
            prefs.applyCount++
            if (clearAll) prefs.data.clear()
            removed.forEach(prefs.data::remove)
            pending.forEach { (key, value) ->
                if (value == null) prefs.data.remove(key) else prefs.data[key] = value
            }
        }
    }
}
