package app.wavefold.player.data.sources.addon

import app.wavefold.player.data.sources.readBounded
import java.io.InputStream
import java.net.URI
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * A local JSON document is an address descriptor, never executable code.
 * The editor displays the extracted address before the user chooses to Test
 * or Save; the live server's manifest remains authoritative.
 */
internal object AddonFileImport {
    const val MAX_BYTES = 256L * 1024
    private const val MAX_URL_LENGTH = 8192
    private val addressKeys = listOf("url", "baseUrl", "manifestUrl")

    sealed interface Outcome {
        data class Address(val url: String) : Outcome
        data object MissingAddress : Outcome
        data object Invalid : Outcome
    }

    fun read(input: InputStream): Outcome {
        val text = runCatching {
            val bytes = readBounded(input, MAX_BYTES)
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes)).toString().removePrefix("\uFEFF")
        }.getOrElse { return Outcome.Invalid }
        return parse(text)
    }

    fun parse(text: String): Outcome {
        if (text.length > MAX_BYTES) return Outcome.Invalid
        val root = runCatching { Json.parseToJsonElement(text) as? JsonObject }
            .getOrNull() ?: return Outcome.Invalid
        // A JS module index is a different protocol. Do not import it as an
        // HTTP addon, even if it happens to have an address field.
        if (root.keys.any { it.startsWith("category:", ignoreCase = true) }) {
            return Outcome.Invalid
        }
        val values = addressKeys.filter { root.containsKey(it) }.map { key ->
            (root[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()
                ?: return Outcome.Invalid
        }
        if (values.isEmpty()) return Outcome.MissingAddress
        // Never select one of several conflicting destinations silently.
        val urls = values.map { value ->
            if (value.length > MAX_URL_LENGTH || value.any { it.isWhitespace() || it.isISOControl() }) {
                return Outcome.Invalid
            }
            if (!value.startsWith("https://", true) && !value.startsWith("http://", true)) {
                return Outcome.Invalid
            }
            val strict = runCatching { URI(value) }.getOrNull() ?: return Outcome.Invalid
            if (strict.rawAuthority.isNullOrBlank() || strict.rawUserInfo != null) return Outcome.Invalid
            val parsed = value.toHttpUrlOrNull() ?: return Outcome.Invalid
            if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty() || parsed.fragment != null) {
                return Outcome.Invalid
            }
            value
        }.distinct()
        return if (urls.size == 1) Outcome.Address(urls.single()) else Outcome.Invalid
    }
}
