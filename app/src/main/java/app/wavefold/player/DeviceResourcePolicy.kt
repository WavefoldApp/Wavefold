package app.wavefold.player

import android.app.ActivityManager
import android.content.Context

internal fun deviceResourceBudget(context: Context): DeviceResourceBudget {
    val manager = context.getSystemService(ActivityManager::class.java)
    val info = manager?.let { ActivityManager.MemoryInfo().also(it::getMemoryInfo) }
    return DeviceResourceBudget.forDevice(
        lowRam = manager?.isLowRamDevice ?: false,
        totalBytes = info?.totalMem ?: 0L,
        heapMiB = manager?.memoryClass ?: 128,
    )
}
internal fun constrainedDevice(context: Context): Boolean = deviceResourceBudget(context).constrained
internal fun coverCrossfadeMs(constrained: Boolean) = if (constrained) 100 else 200
