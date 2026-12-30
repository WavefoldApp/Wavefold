package app.wavefold.player.data.listentogether

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.PlanarYUVLuminanceSource
import java.nio.ByteBuffer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/** Local QR decoding. Pixel data never leaves the device. */
internal object PrivateInviteQr {
    internal class Pixels(val side: Int, val argb: IntArray)

    // Solid modules and a full four-module quiet zone, independent of dark theme.
    fun encode(invite: PrivateInviteAdmission.Invite): Pixels = encodePayload(PrivateInviteFormat.qrPayload(invite))

    fun encodePayload(payload: String): Pixels {
        require(payload.length <= 256)
        val matrix = QRCodeWriter().encode(payload,
            BarcodeFormat.QR_CODE, 384, 384, mapOf(
                EncodeHintType.MARGIN to 4, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            ))
        val side = matrix.width
        return Pixels(side, IntArray(side * side) { i -> if (matrix[i % side, i / side]) 0xff000000.toInt() else -1 })
    }

    /** Copy only luminance from Android's strided camera plane; never retain a frame. */
    fun decodeCameraPlane(width: Int, height: Int, rowStride: Int, pixelStride: Int, source: ByteBuffer): PrivateInviteAdmission.Invite? =
        decodeCameraPayload(width,height,rowStride,pixelStride,source)?.let(PrivateInviteFormat::parse)

    fun decodeCameraPayload(width: Int, height: Int, rowStride: Int, pixelStride: Int, source: ByteBuffer): String? {
        if (width !in 1..2048 || height !in 1..2048 || rowStride <= 0 || pixelStride <= 0) return null
        val last = (height - 1L) * rowStride + (width - 1L) * pixelStride
        if (last >= source.remaining()) return null
        val origin = source.position()
        val y = ByteArray(width * height)
        for (row in 0 until height) {
            val offset = origin + row * rowStride
            for (col in 0 until width) y[row * width + col] = source.get(offset + col * pixelStride)
        }
        val image = PlanarYUVLuminanceSource(y, width, height, 0, 0, width, height, false)
        val content = runCatching {
            QRCodeReader().decode(BinaryBitmap(HybridBinarizer(image)), mapOf(DecodeHintType.TRY_HARDER to true)).text
        }.getOrNull() ?: return null
        return content.takeIf { it.length <= 256 }
    }

    fun decode(width: Int, height: Int, pixels: IntArray): PrivateInviteAdmission.Invite? {
        if (width !in 1..2048 || height !in 1..2048 || pixels.size != width * height) return null
        val content = runCatching {
            QRCodeReader().decode(
                BinaryBitmap(HybridBinarizer(RGBLuminanceSource(width, height, pixels))),
                mapOf(DecodeHintType.TRY_HARDER to true),
            ).text
        }.getOrNull() ?: return null
        return PrivateInviteFormat.parse(content)
    }
}
