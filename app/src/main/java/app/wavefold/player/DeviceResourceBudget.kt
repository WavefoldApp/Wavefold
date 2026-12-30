package app.wavefold.player

/** Pure, bounded resource budget; no effect on decoding or output quality. */
internal data class DeviceResourceBudget(val constrained: Boolean, val artworkBytes: Long, val tagWorkers: Int) {
    companion object {
        private const val MiB = 1024L * 1024
        fun forDevice(lowRam: Boolean, totalBytes: Long, heapMiB: Int): DeviceResourceBudget {
            val heap = heapMiB.coerceAtLeast(16)
            val constrained = lowRam || totalBytes in 1..4831838208L || heap <= 128
            val percent = if (constrained) 12 else 20
            val cap = if (constrained) 32 else 80
            val bytes = (heap * MiB * percent / 100).coerceIn(1 * MiB, cap * MiB)
            return DeviceResourceBudget(constrained, bytes, if (constrained) 2 else 3)
        }
    }
}
