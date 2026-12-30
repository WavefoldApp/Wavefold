package app.wavefold.player.compat

import android.content.ComponentName
import android.content.Context
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import app.wavefold.player.download.DownloadRecoveryWorker
import app.wavefold.player.download.PlaylistSyncWorker
import app.wavefold.player.data.backup.DriveBackupWorker
import app.wavefold.player.data.profile.AnniversaryExpirationWorker
import app.wavefold.player.data.scrobbling.ScrobbleRetryWorker

/**
 * Android persists launcher alias, widget, tile and worker identifiers.
 * Keep only those historical IDs as adapters; implementations live in Wavefold.
 * No component crosses into the original player's package or shares its data.
 */
internal object LegacyComponentIds {
    const val PREFIX = "com.music.bitchord"
    fun qualified(suffix: String) = "$PREFIX.$suffix"
    fun component(context: Context, suffix: String) = ComponentName(context.packageName, qualified(suffix))
}

internal object WavefoldWorkerFactory : WorkerFactory() {
    override fun createWorker(appContext: Context, workerClassName: String, workerParameters: WorkerParameters): ListenableWorker? =
        when (workerClassName) {
            LegacyComponentIds.qualified("download.DownloadRecoveryWorker") -> DownloadRecoveryWorker(appContext, workerParameters)
            LegacyComponentIds.qualified("download.PlaylistSyncWorker") -> PlaylistSyncWorker(appContext, workerParameters)
            LegacyComponentIds.qualified("data.backup.DriveBackupWorker") -> DriveBackupWorker(appContext, workerParameters)
            LegacyComponentIds.qualified("data.profile.AnniversaryExpirationWorker") -> AnniversaryExpirationWorker(appContext, workerParameters)
            LegacyComponentIds.qualified("data.scrobbling.ScrobbleRetryWorker") -> ScrobbleRetryWorker(appContext, workerParameters)
            else -> null // WorkManager's normal factory resolves the new names.
        }
}
