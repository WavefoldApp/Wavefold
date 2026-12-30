package app.wavefold.player.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import androidx.core.graphics.PathParser
import app.wavefold.player.data.FolderColors
import java.io.File
import java.util.UUID

/** Shared art for picker and cached shelf image; no work per animation frame. */
internal object FolderColorArtwork {
    private val folderPath = PathParser.createPathFromPathData("M25,39Q25,33 31,33H53L60,41H97Q103,41 103,47V91Q103,97 97,97H31Q25,97 25,91Z")!!
    private val accentPath = PathParser.createPathFromPathData("M-10,90C30,35 75,29 138,-15V16C86,54 31,58 -10,121Z")!!
    private fun opaque(rgb: Int) = rgb or 0xFF000000.toInt()
    private fun ink(rgb: Int): Int {
        fun component(v: Int): Double {
            val x = v / 255.0
            return if (x <= 0.04045) x / 12.92 else Math.pow((x + 0.055) / 1.055, 2.4)
        }
        val luminosity = 0.2126*component(rgb shr 16 and 255) + 0.7152*component(rgb shr 8 and 255) + 0.0722*component(rgb and 255)
        return if (luminosity > 0.40) 0xFF242730.toInt() else 0xFFF6F7FA.toInt()
    }
    fun draw(canvas: Canvas, size: Float, spec: FolderColors) {
        canvas.save()
        canvas.scale(size / 128f, size / 128f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val (x0, y0, x1, y1) = when (spec.direction) {
            "horizontal" -> listOf(0f, 64f, 128f, 64f)
            "vertical" -> listOf(64f, 0f, 64f, 128f)
            "reverse" -> listOf(128f, 0f, 0f, 128f)
            else -> listOf(0f, 0f, 128f, 128f)
        }
        if (spec.gradient) paint.shader = LinearGradient(x0, y0, x1, y1, opaque(spec.start), opaque(spec.end), Shader.TileMode.CLAMP)
        else paint.color = opaque(spec.start)
        canvas.drawRect(0f, 0f, 128f, 128f, paint)
        paint.shader = null
        paint.color = 0x12FFFFFF
        canvas.drawPath(accentPath, paint)
        // Contrast follows the middle of the swatch. Keep the old dark gradients white.
        val mid = (((spec.start shr 16 and 255) + (spec.end shr 16 and 255))/2 shl 16) or
            (((spec.start shr 8 and 255) + (spec.end shr 8 and 255))/2 shl 8) or
            (((spec.start and 255) + (spec.end and 255))/2)
        paint.color = ink(mid)
        if (spec.gradient && spec !in FolderColors.legacy.values) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f
            val lightInk = paint.color == 0xFFF6F7FA.toInt()
            paint.color = if (lightInk) 0x66000000 else 0x66FFFFFF
            canvas.drawPath(folderPath, paint)
            paint.style = Paint.Style.FILL
            paint.color = ink(mid)
        }
        canvas.drawPath(folderPath, paint)
        canvas.restore()
    }
    @Synchronized
    fun url(context: Context, spec: FolderColors): String? = runCatching {
        val directory = File(context.cacheDir, "wavefold-folder-art-v2")
        check(directory.isDirectory || directory.mkdirs())
        val file = File(directory, spec.token().replace(':', '-') + ".png")
        if (!file.isFile || file.length() == 0L) {
            val temp = File(directory, "tmp-${UUID.randomUUID()}.png")
            val bitmap = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
            try {
                draw(Canvas(bitmap), 256f, spec)
                check(temp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) })
                check(temp.renameTo(file))
            } finally { bitmap.recycle(); temp.delete() }
        }
        file.setLastModified(System.currentTimeMillis())
        // A disposable, bounded cache. Existing folders regenerate on demand.
        directory.listFiles()?.filter { it.isFile && !it.name.startsWith("tmp-") }
            ?.sortedByDescending { it.lastModified() }?.drop(128)?.forEach { it.delete() }
        Uri.fromFile(file).toString()
    }.getOrNull()
}
