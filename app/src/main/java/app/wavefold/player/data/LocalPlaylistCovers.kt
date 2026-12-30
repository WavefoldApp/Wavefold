package app.wavefold.player.data

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.IOException

/** Copies picked artwork into app storage. Stored metadata may only name files we created. */
internal object LocalPlaylistCovers {
    private const val MAX_BYTES = 16L * 1024 * 1024
    private const val MAX_PIXELS = 40_000_000L
    private const val ORPHAN_GRACE_MS = 24L * 60 * 60 * 1000
    private val ownedName = Regex("cover-[a-f0-9-]{36}\\.img")

    private fun directory(context: Context, scope: String): File =
        File(context.noBackupFilesDir, "playlist-covers-v1/$scope")

    fun safeFileName(value: String?): String? = value?.takeIf(ownedName::matches)

    fun url(context: Context, scope: String, name: String?): String? =
        safeFileName(name)?.let { File(directory(context, scope), it) }
            ?.takeIf { it.isFile }?.let { Uri.fromFile(it).toString() }

    @Throws(IOException::class, SecurityException::class)
    fun copy(context: Context, scope: String, uri: Uri): String {
        val directory = directory(context, scope)
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Could not create cover directory")
        val file = File(directory, "cover-${java.util.UUID.randomUUID()}.img")
        if (!file.createNewFile()) throw IOException("Could not create cover file")
        var complete = false
        try {
            val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Empty cover input")
            input.use { source ->
                file.outputStream().buffered().use { sink ->
                    val buffer = ByteArray(32 * 1024)
                    var count = 0L
                    while (true) {
                        val read = source.read(buffer)
                        if (read == -1) break
                        count += read
                        if (count > MAX_BYTES) throw IOException("Cover is too large")
                        sink.write(buffer, 0, read)
                    }
                }
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0 ||
                bounds.outWidth.toLong() * bounds.outHeight > MAX_PIXELS
            ) throw IOException("Invalid cover image")
            complete = true
            return file.name
        } finally {
            if (!complete) file.delete()
        }
    }

    /** Generate the annual artwork locally; no file picker or external artwork. */
    fun recap(context: Context, year: Int): String {
        val dir = directory(context, OFFLINE)
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("Could not create cover directory")
        val file = File(dir, "cover-${java.util.UUID.randomUUID()}.img")
        val bitmap = recapBitmap(context, year)
        var complete = false
        try {
            complete = file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            if (!complete) throw IOException("Couldn't encode recap artwork")
            return file.name
        } finally {
            bitmap.recycle()
            if (!complete) file.delete()
        }
    }

    /** Same artwork on the closing page and in the saved collection. */
    fun recapBitmap(context: Context, year: Int): android.graphics.Bitmap {
        val bitmap = android.graphics.Bitmap.createBitmap(512, 512, android.graphics.Bitmap.Config.ARGB_8888)
        try {
            val canvas = android.graphics.Canvas(bitmap)
            val edition = app.wavefold.player.data.stats.RecapEditionArtwork.forYear(year)
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            paint.shader = android.graphics.LinearGradient(
                0f, 0f, 512f, 512f, intArrayOf(edition.dark, edition.light, edition.mid), null,
                android.graphics.Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, 512f, 512f, paint)
            paint.shader = null
            paint.color = edition.accent
            paint.alpha = 78
            paint.strokeWidth = 1.8f
            paint.style = android.graphics.Paint.Style.STROKE
            repeat(12) { strand ->
                val path = android.graphics.Path()
                repeat(65) { step ->
                    val x = step / 64f
                    val y = edition.contour(x, strand)
                    if (step == 0) path.moveTo(x * 512f, y * 512f) else path.lineTo(x * 512f, y * 512f)
                }
                canvas.drawPath(path, paint)
            }
            paint.style = android.graphics.Paint.Style.FILL
            paint.color = android.graphics.Color.WHITE
            paint.alpha = 255
            context.getDrawable(app.wavefold.player.R.drawable.ic_logo)?.mutate()?.apply {
                setTint(android.graphics.Color.WHITE)
                setBounds(30, 30, 85, 66)
                draw(canvas)
            }
            paint.textAlign = android.graphics.Paint.Align.LEFT
            paint.typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
            paint.textSize = 58f
            canvas.drawText("Recap", 30f, 370f, paint)
            paint.textSize = 100f
            canvas.drawText(year.toString(), 25f, 468f, paint)
            return bitmap
        } catch (error: Exception) {
            bitmap.recycle()
            throw error
        }
    }

    fun discard(context: Context, scope: String, name: String) {
        safeFileName(name)?.let { File(directory(context, scope), it).delete() }
    }

    /**
     * Only clear stale, unreferenced artwork after loading persisted metadata.
     * The grace period protects any selection still being committed.
     */
    fun sweep(context: Context, scope: String, keep: Set<String>) {
        val cutoff = System.currentTimeMillis() - ORPHAN_GRACE_MS
        directory(context, scope).listFiles()?.forEach { file ->
            if (file.isFile && safeFileName(file.name) != null && file.name !in keep &&
                file.lastModified() in 1L until cutoff
            ) file.delete()
        }
    }

    const val OFFLINE = "offline"
    const val IMPORTED = "imported"
}
