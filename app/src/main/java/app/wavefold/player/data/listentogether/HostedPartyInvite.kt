package app.wavefold.player.data.listentogether

/**
 * Invitation for a self-hosted ephemeral onion room. A QR/link
 * obtained directly from the intended host transports both an onion address
 * (authenticated by Tor) and the PQ host fingerprint (pinned by admission).
 * No generic endpoint, external directory or clear-net fallback is accepted.
 * No short code can convey this address without a trusted rendezvous service.
 */
internal class HostedPartyInvite private constructor(
    val onionHostname: String,
    val invite: PrivateInviteAdmission.Invite,
) {
    fun asLink(): String = PREFIX + onionHostname.removeSuffix(".onion") +
        "/" + PrivateInviteFormat.code(invite)

    /** Copyable code retains the full onion address and cryptographic invitation.
     * A short rendezvous alias cannot be resolved without a directory. */
    fun asCode(): String = CODE_PREFIX + onionHostname.removeSuffix(".onion") +
        "." + PrivateInviteFormat.code(invite).removePrefix("WF1.")

    override fun toString() = "HostedPartyInvite"

    companion object {
        private const val PREFIX = "wavefold-private://hosted/"
        const val CODE_PREFIX = "WF2."
        private val onion = Regex("[a-z2-7]{56}\\.onion")
        private val rawId = Regex("[a-z2-7]{56}")
        private val code = Regex("WF1\\.[A-Za-z0-9_-]{22}\\.[A-Za-z0-9_-]{43}")

        fun create(onionHostname: String, verifiedInvite: PrivateInviteAdmission.Invite): HostedPartyInvite {
            require(onion.matches(onionHostname)) { "Invalid onion hostname" }
            return HostedPartyInvite(onionHostname, verifiedInvite)
        }

        fun parse(text: String): HostedPartyInvite? {
            // Strict entire input. No URL decoding, paths, query, fragments,
            // userinfo, IP address, custom port or discovery endpoint accepted.
            if (text.length > 256) return null
            val cleaned = text.trim()
            val parts = when {
                cleaned.startsWith(PREFIX) -> cleaned.removePrefix(PREFIX).split('/')
                cleaned.startsWith(CODE_PREFIX) -> {
                    val segments = cleaned.removePrefix(CODE_PREFIX).split('.')
                    if (segments.size != 3) return null
                    listOf(segments[0], "WF1." + segments[1] + "." + segments[2])
                }
                else -> return null
            }
            if (parts.size != 2 || !rawId.matches(parts[0]) || !code.matches(parts[1])) return null
            val invitation = PrivateInviteFormat.parse(parts[1]) ?: return null
            return HostedPartyInvite(parts[0]+".onion", invitation)
        }
    }
}
