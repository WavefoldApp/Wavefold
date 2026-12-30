package app.wavefold.player.data

import java.util.Locale

private val whatsappDirectories = setOf(
    "com.whatsapp", "com.whatsapp.w4b", "whatsapp", "whatsapp business",
    "whatsapp audio", "whatsapp voice notes", "whatsapp documents",
    "whatsapp business audio", "whatsapp business voice notes",
)

// A filename/title is not an origin signal. Check directory segments only,
// including RELATIVE_PATH when the scanner does not provide an absolute path.
internal fun isWhatsAppDirectory(absoluteFile: String?, relativeDirectory: String?): Boolean {
    fun matches(value: String): Boolean =
        value.contains("whatsapp", ignoreCase = true) &&
            value.splitToSequence('/', '\\').any {
                it.trim().lowercase(Locale.ROOT) in whatsappDirectories
            }
    if (relativeDirectory?.let(::matches) == true) return true
    if (absoluteFile?.contains("whatsapp", ignoreCase = true) != true) return false
    val end = maxOf(absoluteFile.lastIndexOf('/'), absoluteFile.lastIndexOf('\\'))
    return end >= 0 && matches(absoluteFile.substring(0, end))
}
