package app.wavefold.player.ui.components

import androidx.annotation.StringRes
import app.wavefold.player.R
import app.wavefold.player.data.AppUpdateChecker.UpdateChannel

@StringRes
internal fun UpdateChannel.updateChannelLabel(): Int = when (this) {
    UpdateChannel.STABLE -> R.string.wavefold_update_stable
    UpdateChannel.BETA -> R.string.wavefold_update_beta
    UpdateChannel.EXPERIMENTAL -> R.string.wavefold_update_experimental
}
