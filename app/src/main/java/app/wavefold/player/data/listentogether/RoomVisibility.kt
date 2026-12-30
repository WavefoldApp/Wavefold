package app.wavefold.player.data.listentogether

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import java.io.File

/** This preference is separate from both the account and the legacy party service. */
internal data class RoomVisibility(
    val photo: Boolean = false,
    val name: Boolean = false,
    val profile: Boolean = false,
) {
    fun save(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("show_photo", photo)
            .putBoolean("show_name", name)
            .putBoolean("show_profile", profile)
            .apply()
    }

    companion object {
        private const val PREFS = "wavefold_private_room_visibility"
        fun load(context: Context): RoomVisibility {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            return RoomVisibility(
                photo = prefs.getBoolean("show_photo", false),
                name = prefs.getBoolean("show_name", false),
                profile = prefs.getBoolean("show_profile", false),
            )
        }
    }
}

/** Not a server DTO: this can only be serialized inside the encrypted room envelope. */
internal class LocalRoomIdentity(val name: String, val photo: ByteArray?, val canOpenProfile: Boolean)

/** Run on IO. Never read a profile photo if the participant has not opted in. */
internal fun prepareRoomIdentity(context: Context, nickname: String, visibility: RoomVisibility): LocalRoomIdentity {
    val prefs = context.getSharedPreferences("local_user_profile", Context.MODE_PRIVATE)
    return selectRoomIdentity(
        nickname, visibility, readName = { prefs.getString("name", null) },
        readPhoto = {
            prefs.getString("photo", null)?.let { saved ->
                runCatching {
                    val base = context.noBackupFilesDir.canonicalFile
                    val file = File(base, saved).canonicalFile
                    if (file.parentFile != base || !file.name.startsWith("profile-image-") ||
                        !file.name.endsWith(".img") || !file.isFile || file.length() !in 1..(16L * 1024 * 1024)
                    ) null else encodeRoomAvatar(file)
                }.getOrNull()
            }
        },
    )
}

internal fun selectRoomIdentity(
    nickname: String,
    visibility: RoomVisibility,
    readName: () -> String?,
    readPhoto: () -> ByteArray?,
): LocalRoomIdentity {
    val name = (if (visibility.name) readName().orEmpty() else "")
        .trim().ifBlank { nickname.trim() }.take(50).ifBlank { "Wavefold" }
    return LocalRoomIdentity(name, if (visibility.photo) readPhoto() else null, visibility.profile)
}

private fun encodeRoomAvatar(file: File): ByteArray? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0 ||
        bounds.outWidth.toLong() * bounds.outHeight > 64_000_000L
    ) return null
    var sample = 1
    while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 128 ||
        maxOf(bounds.outWidth, bounds.outHeight) / sample > 1024
    ) sample *= 2
    val original = BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply {
        inSampleSize = sample
    }) ?: return null
    val side = minOf(original.width, original.height)
    val square = Bitmap.createBitmap(original, (original.width - side) / 2, (original.height - side) / 2, side, side)
    val small = Bitmap.createScaledBitmap(square, 128, 128, true)
    return try {
        // A fresh encode from pixels includes no source file name, GPS or EXIF.
        val out = ByteArrayOutputStream()
        if (small.compress(Bitmap.CompressFormat.JPEG, 72, out) && out.size() <= 16 * 1024) {
            out.toByteArray()
        } else null
    } finally {
        if (square !== original && square !== small) square.recycle()
        if (small !== original) small.recycle()
        original.recycle()
    }
}

internal data class PrivateRoomDraft(val title:String,val songRequests:Boolean,val guestControls:Boolean)
internal data class InviteCardIdentity(val name:String?,val photo:ByteArray?)
