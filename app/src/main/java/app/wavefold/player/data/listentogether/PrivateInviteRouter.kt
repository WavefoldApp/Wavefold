package app.wavefold.player.data.listentogether

import android.content.Intent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** In-memory only. Intents are scrubbed before the generic music and link handlers. */
internal object PrivateInviteRouter {
    private val mutable = MutableStateFlow<PrivateInviteAdmission.Invite?>(null)
    val pending = mutable.asStateFlow()
    private val mutableHosted = MutableStateFlow<HostedPartyInvite?>(null)
    val pendingHosted = mutableHosted.asStateFlow()

    fun consume(intent: Intent?): Boolean {
        if (intent == null) return false
        val raw = when (intent.action) {
            Intent.ACTION_VIEW -> intent.dataString
            Intent.ACTION_SEND -> intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
            else -> null
        } ?: return false
        if (!PrivateInviteFormat.isPrivateInput(raw)) return false
        val invite: PrivateInviteAdmission.Invite? = null
        val hosted: HostedPartyInvite? = null
        intent.data = null
        intent.clipData = null
        intent.replaceExtras(null as android.os.Bundle?)
        // Prevent the intent from re-processing the same token after process recreation.
        intent.action = Intent.ACTION_MAIN
        mutable.value = invite
        mutableHosted.value = hosted
        return true
    }

    fun handledHosted(invite: HostedPartyInvite) { mutableHosted.compareAndSet(invite, null) }

    fun handled(invite: PrivateInviteAdmission.Invite) {
        mutable.compareAndSet(invite, null)
    }
}
