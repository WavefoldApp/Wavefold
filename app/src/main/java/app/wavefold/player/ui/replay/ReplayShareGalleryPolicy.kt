package app.wavefold.player.ui.replay

/** The gallery follows the actual content order, without empty or duplicate cards. */
internal object ReplayShareGalleryPolicy {
    fun <T> pages(first: T, candidates: List<T>, eligible: (T) -> Boolean): List<T> =
        (listOf(first) + candidates).distinct().filter(eligible)

    fun canExport(hasFullSizePicture: Boolean, current: Int, settled: Int, scrolling: Boolean, writing: Boolean): Boolean =
        hasFullSizePicture && current == settled && !scrolling && !writing

    fun previewScale(width: Int, height: Int): Float =
        minOf(1f, 480f / maxOf(width, height))
}
