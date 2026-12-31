package app.wavefold.player.ui.screens

/** All values are measured pixels. Share one height across the bounded pager. */
internal fun recentCardHeight(
    cover: Int,
    label: Int,
    title: Int,
    artist: Int,
    play: Int,
    spacing: Int,
    padding: Int,
): Int = maxOf(cover, label + title + maxOf(artist, play) + spacing) + padding
