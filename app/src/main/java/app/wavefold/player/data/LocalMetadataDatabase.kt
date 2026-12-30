package app.wavefold.player.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Device-only metadata index. The catalogue and tag caches are independent
 * of playback, playlists, history and accounts. No media bytes are stored.
 * Legacy preferences are imported once, without discarding rollback data.
 */
internal class LocalMetadataDatabase private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "wavefold_local_index.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE cache (namespace TEXT NOT NULL, hash TEXT NOT NULL, value TEXT NOT NULL, PRIMARY KEY(namespace,hash)) WITHOUT ROWID")
        db.execSQL("CREATE TABLE state (name TEXT PRIMARY KEY, value TEXT NOT NULL) WITHOUT ROWID")
        db.execSQL("""CREATE TABLE tracks (
            generation TEXT NOT NULL, pos INTEGER NOT NULL, uri TEXT NOT NULL,
            video_id TEXT NOT NULL, title TEXT NOT NULL, artist TEXT NOT NULL,
            album TEXT, artwork TEXT, duration TEXT, path TEXT, release_id TEXT,
            added INTEGER, modified INTEGER, track_no INTEGER, disc_no INTEGER,
            release_date TEXT, release_type TEXT, search_title TEXT NOT NULL,
            search_artist TEXT NOT NULL, search_album TEXT NOT NULL,
            PRIMARY KEY(generation,pos), UNIQUE(generation,uri)
        ) WITHOUT ROWID""".trimIndent())
        db.execSQL("CREATE INDEX tracks_title ON tracks(generation,search_title,pos)")
        db.execSQL("CREATE INDEX tracks_artist ON tracks(generation,search_artist,pos)")
        db.execSQL("CREATE INDEX tracks_album ON tracks(generation,search_album,pos)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun state(name: String): String? = readableDatabase.rawQuery(
        "SELECT value FROM state WHERE name=?", arrayOf(name)
    ).use { if (it.moveToFirst()) it.getString(0) else null }

    fun setState(db: SQLiteDatabase, name: String, value: String) {
        db.execSQL("INSERT OR REPLACE INTO state(name,value) VALUES(?,?)", arrayOf(name,value))
    }

    private val migrated = HashSet<String>()

    @Synchronized
    fun migratePreferences(context: Context, namespace: String, names: List<String>) {
        val marker = "migrated:$namespace"
        if (namespace in migrated) return
        if (state(marker) != null) { migrated.add(namespace); return }
        val db = writableDatabase
        db.beginTransaction()
        try {
            val insert = db.compileStatement("INSERT OR IGNORE INTO cache(namespace,hash,value) VALUES(?,?,?)")
            insert.use {
                for (name in names) {
                    val previous = context.applicationContext.getSharedPreferences(name,Context.MODE_PRIVATE).all
                    for ((hash,value) in previous) if (value is String && hash.length == 64) {
                        it.bindString(1,namespace)
                        it.bindString(2,hash)
                        it.bindString(3,value)
                        it.executeInsert()
                    }
                }
            }
            setState(db,marker,"1")
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        migrated.add(namespace)
    }

    fun get(namespace: String, hash: String): String? = readableDatabase.rawQuery(
        "SELECT value FROM cache WHERE namespace=? AND hash=?", arrayOf(namespace,hash)
    ).use { if (it.moveToFirst()) it.getString(0) else null }

    /** Bounded parameter lists, no full cache-table materialization. */
    fun getMany(namespace: String, hashes: List<String>): Map<String, String> {
        val values = HashMap<String, String>()
        for (chunk in hashes.distinct().chunked(256)) {
            if (chunk.isEmpty()) continue
            val slots = chunk.joinToString(",") { "?" }
            readableDatabase.rawQuery("SELECT hash,value FROM cache WHERE namespace=? AND hash IN ($slots)",
                (listOf(namespace) + chunk).toTypedArray()).use { cursor ->
                while (cursor.moveToNext()) values[cursor.getString(0)] = cursor.getString(1)
            }
        }
        return values
    }

    fun remove(namespace: String, hash: String) {
        writableDatabase.delete("cache","namespace=? AND hash=?",arrayOf(namespace,hash))
    }

    fun put(namespace: String, values: Map<String,String>) {
        if (values.isEmpty()) return
        val db = writableDatabase
        db.beginTransactionNonExclusive()
        try {
            db.compileStatement("INSERT OR REPLACE INTO cache(namespace,hash,value) VALUES(?,?,?)").use { statement ->
                values.forEach { (hash,value) ->
                    statement.bindString(1,namespace)
                    statement.bindString(2,hash)
                    statement.bindString(3,value)
                    statement.executeInsert()
                }
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    companion object {
        @Volatile private var instance: LocalMetadataDatabase? = null
        fun of(context: Context): LocalMetadataDatabase = instance ?: synchronized(this) {
            instance ?: LocalMetadataDatabase(context).also {
                it.setWriteAheadLoggingEnabled(true)
                instance = it
            }
        }
    }
}
