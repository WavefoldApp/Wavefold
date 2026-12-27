package com.music.bitchord.ui.components

import com.music.bitchord.data.model.PlaybackSourceType

fun playingCollectionId(playing: Boolean, sourceType: PlaybackSourceType?, sourceId: String?): String? =
    sourceId?.takeIf { playing && sourceType == PlaybackSourceType.BROWSE && it.isNotBlank() }

fun collectionIsPlaying(collectionId: String?, activeId: String?): Boolean =
    collectionId != null && activeId != null && collectionId == activeId
