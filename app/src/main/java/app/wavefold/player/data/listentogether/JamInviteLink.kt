package app.wavefold.player.data.listentogether

import android.content.Intent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

data class ParsedJamInvite(
    val code: String,
    val serverUrl: String? = null,
) {
    // Do not expose an invite capability through diagnostics or interpolation.
    override fun toString(): String = "ParsedJamInvite([redacted])"
}

/** Relays a Wavefold web or scheme invite from [app.wavefold.player.MainActivity] to Compose. */
object JamInviteLink {

    const val ORIGIN = "https://bitchord.kushagrasingh.in"

    private const val EXTRA_CONSUMED = "bitchord.jamInviteConsumed"
    private const val HOST = "bitchord.kushagrasingh.in"
    private const val CUSTOM_SCHEME = "bitchord"
    private const val WAVEFOLD_SCHEME = "wavefold"
    private const val CUSTOM_HOST = "party"

    private val _pending = MutableStateFlow<ParsedJamInvite?>(null)
    val pending: StateFlow<ParsedJamInvite?> = _pending.asStateFlow()

    /** Reads a web invite from a cold launch or a new intent on the existing task. */
    fun consume(intent: Intent?): Boolean {
        if (
            intent == null ||
            intent.action != Intent.ACTION_VIEW ||
            intent.getBooleanExtra(EXTRA_CONSUMED, false)
        ) return false

        val supplied = intent.dataString
        if (!ListenTogether.legacyTransportAllowed) {
            if (!isInviteRoute(supplied)) return false
            // Consume even malformed invitations on disabled routes. Do not
            // keep their payload on the Activity or pass it to the music router.
            intent.data = null
            intent.clipData = null
            intent.putExtra(EXTRA_CONSUMED, true)
            return true
        }
        val invite = parseInvite(supplied) ?: return false
        intent.putExtra(EXTRA_CONSUMED, true)
        _pending.value = invite
        return true
    }

    internal fun isInviteRoute(value: String?): Boolean {
        val uri = runCatching { URI(value ?: return false) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        val host = uri.host?.lowercase() ?: return false
        return when (scheme) {
            CUSTOM_SCHEME, WAVEFOLD_SCHEME -> host == CUSTOM_HOST
            "http", "https" -> host == HOST &&
                (uri.path.orEmpty() == "/invite" || uri.path.orEmpty().startsWith("/invite/"))
            else -> false
        }
    }

    fun handled() {
        _pending.value = null
    }

    /** Returns the normalized party code only for the public invite URL shape. */
    fun parse(value: String?): String? = parseInvite(value)?.code

    /**
     * Parses an incoming invite:
     * 1. bitchord://party/<CODE>?server=<SERVER>
     * 2. https://bitchord.kushagrasingh.in/invite/<CODE>?server=<SERVER>
     */
    fun parseInvite(value: String?): ParsedJamInvite? {
        val uri = runCatching { URI(value ?: return null) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        val host = uri.host?.lowercase() ?: return null
        if (uri.userInfo != null) return null
        val query = uri.rawQuery
        val server = extractQueryParam(query, "server")?.let { sanitizeServerUrl(it) }

        // 1. Custom scheme: bitchord://party/<CODE> or bitchord://party?code=<CODE>
        if ((scheme == CUSTOM_SCHEME || scheme == WAVEFOLD_SCHEME) && host == CUSTOM_HOST) {
            val pathPart = uri.path.orEmpty().trim('/').takeIf { it.isNotBlank() }
            val candidate = pathPart ?: extractQueryParam(query, "code") ?: return null
            val code = cleanCode(candidate) ?: return null
            return ParsedJamInvite(code = code, serverUrl = server)
        }

        // 2. Official web domain: https://bitchord.kushagrasingh.in/invite/<CODE>
        if (scheme == "https" && host == HOST) {
            val match = INVITE_PATH.matchEntire(uri.path.orEmpty()) ?: return null
            val code = match.groupValues[1].uppercase()
            return ParsedJamInvite(code = code, serverUrl = server)
        }

        return null
    }

    fun url(code: String, customServer: String? = null): String {
        val base = customServer?.trim()?.trimEnd('/')
        return if (!base.isNullOrBlank() && !base.equals(ORIGIN, ignoreCase = true)) {
            "$base/invite/${code.uppercase()}"
        } else {
            "$ORIGIN/invite/${code.uppercase()}"
        }
    }

    fun schemeUrl(code: String, customServer: String? = null): String {
        val normalizedCode = code.uppercase()
        val base = customServer?.trim()?.trimEnd('/')
        return if (!base.isNullOrBlank()) {
            val encoded = runCatching { URLEncoder.encode(base, "UTF-8") }.getOrDefault(base)
            "bitchord://party/$normalizedCode?server=$encoded"
        } else {
            "bitchord://party/$normalizedCode"
        }
    }

    /** Wavefold-specific QR that won't open the original Wavefold when both are installed. */
    fun wavefoldUrl(code: String, server: String?): String =
        schemeUrl(code, server).replaceFirst("bitchord:", "wavefold:")

    /** Recognizes web invitations only from a server already configured on this device. */
    fun parseKnownServerInvite(supplied: String, knownServers: List<String>): ParsedJamInvite? {
        parseInvite(supplied)?.let { return it }
        val uri = runCatching { URI(supplied) }.getOrNull() ?: return null
        if (uri.rawQuery != null || uri.rawFragment != null || uri.userInfo != null) return null
        return knownServers.asSequence().filter { it.isNotBlank() }.mapNotNull { raw ->
            val base = raw.trimEnd('/')
            val prefix = "$base/invite/"
            supplied.takeIf { it.startsWith(prefix) }?.removePrefix(prefix)
                ?.takeIf { Regex("[A-Za-z0-9]{${JamInvite.CODE_LENGTH}}").matches(it) }
                ?.let { ParsedJamInvite(it.uppercase(), base) }
        }.firstOrNull()
    }

    private fun cleanCode(raw: String): String? {
        return raw.takeIf { CODE.matches(it) }?.uppercase()
    }

    private fun extractQueryParam(query: String?, paramName: String): String? {
        if (query.isNullOrBlank()) return null
        return query.split('&').asSequence()
            .map { it.split('=', limit = 2) }
            .firstOrNull { it.isNotEmpty() && it[0].equals(paramName, ignoreCase = true) }
            ?.getOrNull(1)
            ?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
    }

    private fun sanitizeServerUrl(raw: String?): String? {
        val trimmed = raw?.trim()?.trimEnd('/') ?: return null
        if (trimmed.isBlank()) return null
        val withScheme = if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            trimmed
        } else {
            "https://$trimmed"
        }
        val uri = runCatching { URI(withScheme) }.getOrNull() ?: return null
        if (uri.host.isNullOrBlank() || uri.userInfo != null || uri.rawQuery != null ||
            uri.rawFragment != null
        ) return null
        return withScheme
    }

    private val CODE = Regex("[A-Za-z0-9]{${JamInvite.CODE_LENGTH}}")
    private val INVITE_PATH = Regex("""/invite/([A-Za-z0-9]{${JamInvite.CODE_LENGTH}})""")
}
