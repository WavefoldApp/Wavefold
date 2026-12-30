package app.wavefold.player.ui.screens

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import app.wavefold.player.R
import app.wavefold.player.data.listentogether.InviteCardIdentity
import app.wavefold.player.data.listentogether.PrivateInviteAdmission
import app.wavefold.player.data.listentogether.PrivateInviteQr
import app.wavefold.player.data.listentogether.PrivateInviteFormat
import app.wavefold.player.data.listentogether.HostedPartyInvite
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Explicit image sharing only. Labels are visible on the PNG, never embedded in the QR. */
internal suspend fun sharePrivateInviteImage(
    context: Context,
    invite: PrivateInviteAdmission.Invite,
    roomName: String,
    identity: InviteCardIdentity,
): Boolean = shareInvitePayloadImage(context,PrivateInviteFormat.qrPayload(invite),roomName,identity)

internal suspend fun shareHostedInviteImage(
    context: Context,
    invite: HostedPartyInvite,
    roomName: String,
    identity: InviteCardIdentity,
): Boolean = shareInvitePayloadImage(context,invite.asLink(),roomName,identity)

private suspend fun shareInvitePayloadImage(
    context: Context, payload: String, roomName: String, identity: InviteCardIdentity,
): Boolean {
    val file = withContext(Dispatchers.IO) {
        runCatching {
            val qr = PrivateInviteQr.encodePayload(payload)
            val width = 576
            val height = if (identity.photo != null || identity.name != null) 780 else 670
            val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(image)
            canvas.drawColor(Color.WHITE)
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                typeface = Typeface.create("sans-serif", Typeface.BOLD)
                textSize = 36f
                textAlign = Paint.Align.CENTER
            }
            val title = TextUtils.ellipsize(roomName, paint, 520f, TextUtils.TruncateAt.END).toString()
            canvas.drawText(title, width / 2f, 66f, paint)
            var top = 100
            identity.photo?.let { data ->
                BitmapFactory.decodeByteArray(data, 0, data.size)?.let { photo ->
                    canvas.drawBitmap(photo, null, RectF(256f, top.toFloat(), 320f, top + 64f), Paint(Paint.ANTI_ALIAS_FLAG))
                    photo.recycle()
                    top += 74
                }
            }
            identity.name?.let { value ->
                paint.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                paint.textSize = 22f
                canvas.drawText(TextUtils.ellipsize(value, paint, 500f, TextUtils.TruncateAt.END).toString(),
                    width / 2f, top + 22f, paint)
                top += 34
            }
            val matrix = Bitmap.createBitmap(qr.argb, qr.side, qr.side, Bitmap.Config.ARGB_8888)
            // Keep exact pixel modules; do not blur the QR.
            canvas.drawBitmap(matrix, (width - qr.side) / 2f, top.toFloat(), null)
            matrix.recycle()
            paint.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            paint.textSize = 22f
            paint.color = Color.DKGRAY
            canvas.drawText("Wavefold", width / 2f, height - 46f, paint)
            val dir = File(context.cacheDir, "shared/private-invites").apply { mkdirs() }
            // Remove only expired images this feature created; no other files.
            val cut = System.currentTimeMillis() - 5 * 60 * 1000
            dir.listFiles()?.filter { it.name.startsWith("invite-") && it.extension == "png" && it.lastModified() < cut }
                ?.forEach { it.delete() }
            val target = File(dir, "invite-${UUID.randomUUID()}.png")
            try {
                target.outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                target
            } finally { image.recycle() }
        }.getOrNull()
    } ?: return false
    return withContext(Dispatchers.Main.immediate) {
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newUri(context.contentResolver, "Wavefold", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(share, context.getString(R.string.private_invite_share_image)))
            true
        }.getOrDefault(false)
    }
}
