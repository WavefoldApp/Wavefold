package app.wavefold.player.ui.components

import app.wavefold.player.data.model.PlaybackSourceType

fun playingCollectionId(playing: Boolean, sourceType: PlaybackSourceType?, sourceId: String?): String? =
    sourceId?.takeIf { playing && sourceType == PlaybackSourceType.BROWSE && it.isNotBlank() }

fun collectionIsPlaying(collectionId: String?, activeId: String?): Boolean =
    collectionId != null && activeId != null && collectionId == activeId
