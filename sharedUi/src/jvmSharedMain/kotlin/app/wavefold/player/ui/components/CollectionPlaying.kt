package app.wavefold.player.ui.components

import androidx.compose.runtime.compositionLocalOf

/** The actual browse source of the active track, never a title or membership guess. */
val LocalPlayingCollectionId = compositionLocalOf<String?> { null }
