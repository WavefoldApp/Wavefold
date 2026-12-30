package app.wavefold.player.data.listentogether

/** All three presentation forms carry the same short-lived invitation, not a room capability. */
internal object PrivateInviteFormat {
    private const val CODE_PREFIX = "WF1."
    private const val CANONICAL_PREFIX = "wavefold-private.v1."
    private const val LINK = "wavefold-private://invite/"
    private val body = Regex("[A-Za-z0-9_-]{22}\\.[A-Za-z0-9_-]{43}")

    fun code(invite: PrivateInviteAdmission.Invite): String =
        CODE_PREFIX + invite.shareText().removePrefix(CANONICAL_PREFIX)

    fun link(invite: PrivateInviteAdmission.Invite) = LINK + code(invite)
    fun qrPayload(invite: PrivateInviteAdmission.Invite) = link(invite)

    /** Exact shapes only. Never accepts a server address or redirects from invitation data. */
    fun parse(value: String): PrivateInviteAdmission.Invite? {
        if (value.length > 256) return null
        val text = value.trim()
        val candidate = when {
            text.startsWith(LINK + CODE_PREFIX) -> text.removePrefix(LINK + CODE_PREFIX)
            text.startsWith(CODE_PREFIX) -> text.removePrefix(CODE_PREFIX)
            text.startsWith(CANONICAL_PREFIX) -> text.removePrefix(CANONICAL_PREFIX)
            else -> return null
        }
        if (!body.matches(candidate)) return null
        return runCatching { PrivateInviteAdmission.Invite.parse(CANONICAL_PREFIX + candidate) }.getOrNull()
    }

    /** Even a malformed private link should not fall through to a generic media router. */
    fun isPrivateInput(value: String): Boolean {
        val text = value.trimStart()
        return text.startsWith("wavefold-private:", ignoreCase = true) ||
            text.startsWith(CANONICAL_PREFIX, ignoreCase = true) ||
            text.startsWith(CODE_PREFIX, ignoreCase = true) ||
            text.startsWith(HostedPartyInvite.CODE_PREFIX, ignoreCase = true)
    }
}
