from pathlib import Path
from xml.etree import ElementTree as ET
root = Path(__file__).resolve().parents[2]
app = root / 'app/src/main/java/app/wavefold/player'
shared = root / 'sharedUi/src/jvmSharedMain/kotlin/app/wavefold/player/ui'
main = (app / 'MainActivity.kt').read_text()
search = (app / 'ui/screens/LocalSearchScreen.kt').read_text()
catalog = (app / 'data/LocalSearchCatalog.kt').read_text()
player = (shared / 'player/NowPlayingScreen.kt').read_text()
theme = (app / 'ui/theme/Theme.kt').read_text()
assert 'TAB_SEARCH -> if (searchSource == SearchSource.LIBRARY)' in main
assert 'LocalSearchScreen(' in main and 'else SearchScreen(' in main
assert 'withContext(Dispatchers.Default)' in search and 'SearchHistory.recordLocalQuery' in search
assert 'LocalGroups.albumsOf("local:all", rows, emptyList())' in catalog
assert 'LocalReleaseKind.classifyRelease(release.songs)' in catalog
# Keep the Recap banner first when present, then statistics before the editorial
# featured track and all playback shelves. The player glyph has no red disc.
home = (app / 'ui/screens/LocalHomeScreen.kt').read_text()
transport = (shared / 'player/PlayerControls.kt').read_text()
assert home.index('RecapAnnouncementBanner(badge)') < home.index('item(key = "local:statistics")') < home.index('if (showRecent && recentTracks.isNotEmpty())')
assert home.count('item(key = "local:statistics")') == 1
assert 'visible.forEach' not in home and 'LocalHomeTrack(' not in home
assert 'R.string.local_home_top' not in home and 'R.string.local_home_on_repeat' not in home
assert 'localRecentRanking(scores)' in home and 'if (showPlaying) SearchPlayingBars' in home
editor = main.split('private fun LocalHomeLayoutEditorHost(', 1)[1].split('private fun HomeLayoutEditorHost(', 1)[0]
assert 'LocalHomeKind.RECENT.layoutKey()' in editor and 'LocalHomeKind.ON_REPEAT' not in editor and 'LocalHomeKind.TOP' not in editor

# Recent history is paged in recency order with a peek at the next card;
# tapping a page plays its real index, not always the first track.
carousel = home.split('private fun RecentListeningCarousel(', 1)[1].split('private fun RecentListeningCard(', 1)[0]
assert 'rememberPagerState(pageCount = { songs.size })' in carousel
assert 'HorizontalPager(' in carousel and 'pageSpacing = 12.dp' in carousel
assert 'PaddingValues(horizontal = if (songs.size > 1) 48.dp else 20.dp)' in carousel
assert 'key = { songs[it].videoId }' in carousel and 'userScrollEnabled = songs.size > 1' in carousel
feature = home.split('private fun RecentListeningCard(', 1)[1]
assert 'modifier = Modifier.align(Alignment.End)' in feature and 'height(cardHeight)' in feature
assert 'size(coverSize)' in feature and 'Spacer(Modifier.weight(1f))' in feature and 'fontScale' in feature
assert 'val coverTopInset = ((cardHeight - 20.dp - coverSize) / 2)' in feature
assert '.padding(top = coverTopInset, bottom = 4.dp)' in feature
assert 'recentCardPalette(colors.background, colors.surface, colors.surfaceContainerHighest, colors.onSurface)' in feature
assert '.background(palette.fill)' in feature and 'Modifier.border(1.dp, it, shape)' in feature
palette = (app / 'ui/theme/RecentCardPalette.kt').read_text()
assert 'background.luminance() >= 0.5f' in palette and 'RecentCardPalette(surface, null)' in palette
assert 'onClick = { onPlay(index) }' in carousel and 'onPlay = { index -> onPlay(recentTracks, index, section) }' in home

glyph = transport.split('} else if (playPauseMotion != null) {', 1)[1].split('} else {', 1)[0]
assert 'ExpandedPlayPauseGlyph(' in glyph and 'tint = Color.White.copy(alpha = alpha)' in glyph
assert '.background(' not in glyph and '0xFFC91D3B' not in transport
assert 'val playSize = if (compact) 58.dp else 74.dp' in transport
# Preserve the existing release layouts; only the artist transport changes.
detail = (app / 'ui/screens/DetailScreen.kt').read_text()
release = detail.split('private fun ReleaseHeader(',1)[1].split('private fun DetailSearchField(',1)[0]
actions = detail.split('private fun ActionRow(',1)[1].split('private fun ActionPill(',1)[0]
artist = detail.split('private fun ArtistHeader(',1)[1].split('private fun PageBackground(',1)[0]
# Artist buttons use the exact local album's component, dimensions and layout.
assert 'ArtistPlaybackPill' not in detail and 'ARTIST_ACTION_HEIGHT' not in detail
assert 'onClick = onPlay' in actions and 'if (showShuffle) ActionPill' in actions
assert actions.count('size = RELEASE_SIDE_BUTTON') == 2
assert 'Arrangement.spacedBy(RELEASE_ACTION_GAP)' in actions
assert 'showShuffle = songs.size >= 2' in detail
assert 'ActionPill(' in release
assert 'Icons.Rounded.Star' not in actions and 'SubscriptionState' not in actions
assert 'if (!isReleaseDetail && detail?.type != BrowseType.ARTIST && detail?.browseId != "local:all") TopBarAccountButton(' in main
assert 'LocalArtistPhotoButton(detail.browseId)' in main
assert 'LocalReleaseKind.classifyRelease(releaseTracks)' in release and 'LinkAnnotation.Clickable(' in release
assert 'textAlign = TextAlign.Center' in release and 'textAlign = TextAlign.Center' in artist
assert 'originalTrackNumbers[song.videoId].takeIf { numbered }' in detail
style = (shared / 'components/CollectionRowStyle.kt').read_text()
common = (shared / 'components/Common.kt').read_text()
assert 'RoundedCornerShape(14.dp)' in style and 'CollectionRowGap = 6.dp' in style
assert 'val framed = modifier.collectionRowFrame()' in common and 'rowBackground = if (isCurrent) palette.elevated' in detail
assert 'HorizontalDivider' not in detail and 'collectionRowFrame' in detail
assert 'FolderDivider' not in (app/'ui/screens/LocalFolder.kt').read_text()
assert 'HorizontalDivider' not in (shared/'screens/LibraryScreen.kt').read_text()
assert 'CollectionRowShape' in (shared/'screens/HomeScreen.kt').read_text()
assert 'onSongClick(queue, position)' in detail and 'onSwipeToQueue = { onSongSwipe(song) }' in detail

# Opening the queue uses the full portrait player; gestures cannot reshow its deck.
queue = (shared / 'player/PlayerQueue.kt').read_text()
deck = player.split('SlidingPlayerDeck(', 2)[-1].split('reveal = playerDeckReveal', 1)[0]
assert '!queueOpen &&' in deck
assert 'queueControlsOpen' not in player and 'collapsePlayerOnScroll' not in queue
assert 'Animatable(if (queueOpen) 0f else 1f)' in player
assert 'queueDeckScrollInset(listState, playerDeckInset)' in queue
assert 'PlayerBackHandler(enabled = queueOpen)' in player
assert 'Modifier.clickable(onClickLabel = stringResource(Res.string.now_playing))' in player
assert 'if (useSourceHeaders) Modifier.fillMaxSize()' in queue
# Shuffle/repeat are independent flanking controls, not duplicated on queue header.
transport_row = transport.split('internal fun TransportRow(', 1)[1].split('private fun TransportModeGlyph(', 1)[0]
assert transport_row.index('icon = WavefoldIcons.QueueShuffle') < transport_row.index('icon = Res.drawable.ic_player_previous') < transport_row.index('icon = Res.drawable.ic_player_next') < transport_row.index('WavefoldIcons.QueueRepeatOne')
assert 'val modeTouch = 48.dp' in transport_row and 'maxWidth / (playTouch + skipTouch * 2 + modeTouch * 2)' in transport_row
assert 'modifier = Modifier.size(minOf(24.dp, touchSize * 0.5f))' in transport
assert transport.count('onClick = onToggleShuffle') == 1
assert transport.count('onClick = onCycleRepeat') == 1
assert player.count('modesEnabled = !controlsLocked') == 3
queue_header = transport.split('internal fun QueuePlaybackControls(', 1)[1].split('fun QueueAutoMixPill(', 1)[0]
assert 'QueueShuffle' not in queue_header and 'QueueRepeat' not in queue_header and 'autoMixControl?.invoke' in queue_header
assert 'val thumbWidth = THUMB_SIZE' in player and 'lerp(24.dp * (1f - sleeveShown()), 10.dp, p())' in player
assert 'QueueTrackCardShape = RoundedCornerShape(14.dp)' in queue and 'QueueTrackCardGap = 3.dp' in queue
assert '.clip(if (preview) RoundedCornerShape(8.dp) else QueueTrackCardShape)' in queue and 'spaced = false' in queue
assert 'Color.White.copy(alpha = 0.10f)' in queue
swipe = (shared / 'player/QueueSwipeRow.kt').read_text()
assert '.padding(vertical = QueueTrackCardGap)' in swipe and '.clip(QueueTrackCardShape)' in swipe
# Settings retain categories but use whitespace and a simple theme-aware switch.
settings = (app / 'ui/screens/SettingsSheet.kt').read_text()
switch = (app / 'ui/components/WavefoldSwitch.kt').read_text()
assert 'internal val GroupShape = RoundedCornerShape(18.dp)' in settings
assert 'fun SettingsRowGap() {\n    Spacer(Modifier.height(3.dp))' in settings
assert 'HorizontalDivider' not in settings and 'IosSwitch' not in settings
assert 'TrackWidth = 42.dp' in switch and 'TrackHeight = 24.dp' in switch and 'ThumbSize = 16.dp' in switch
assert 'Role.Switch' in switch and 'Modifier.size(48.dp).toggleable(' in switch
assert 'scheme.primary' in switch and 'scheme.onPrimary' in switch
assert 'if (onCheckedChange != null)' in switch and 'else Modifier.size(TrackWidth, TrackHeight)' in switch
assert not (app / 'ui/components/IosSwitch.kt').exists()
# By Wavefold uses only local, indexed tracks and separates its Home shelf.
editorial = (app/'ui/screens/AutomaticMixes.kt').read_text()
offline = (app/'data/OfflinePlaylists.kt').read_text()
ranking = (app/'data/stats/ByWavefoldRanking.kt').read_text()
assert 'byWavefoldRanking(' in editorial and 'ListeningStats.localHomeScores(available.keys)' in editorial
assert 'song.localUri?.let { it.startsWith("content://") || it.startsWith("file://") }' in editorial
assert 'BY_WAVEFOLD_PREFIX + kind.key' in editorial and 'PriorityQueue(worstFirst)' in ranking
assert 'isByWavefoldPage' in offline and 'local:by-wavefold' in home and 'ByWavefoldShelf(editorial, onOpenMix)' in home
assert 'automaticMixes.filterNot { OfflinePlaylists.isByWavefoldPage(it.browseId) }' in main
assert 'rememberLocalProfileName()' in home and 'title = if (greet) greeting' in home
assert 'dayAtmosphere' in theme or 'dayTint' in theme
assert 'rememberDayTint()' in main and 'wavefoldPageBrush()' in main
update = (app/'ui/components/UpdateAvailableDialog.kt').read_text()
dialog = update.split('fun UpdateAvailableDialog(', 1)[1].split('internal fun UpdateCardAction(', 1)[0]
assert 'RoundedCornerShape(28.dp)' in dialog and 'UpdateCardAction(' in dialog
assert 'AlertRule(' not in dialog and 'AlertAction(' not in dialog
assert 'Formatter.formatShortFileSize' in dialog and 'onInstall' in dialog
assert 'PlaybackQualityLabel(' not in player
assert 'val hidePlayerHandle by' in player and 'if (!hidePlayerHandle)' in player
assert 'val fullBleedArt by PlayerSettings.fullBleedArtwork' in player
assert 'position = player.position, durationMs = player.durationMs' in main
assert '0xFF161217' in theme and '0xFFFAF3EA' in theme
assert 'WavefoldOptionsDialog(' in (app/'ui/components/LocalPlaylistEditor.kt').read_text()
res = root / 'app/src/main/res'
keys = {'local_search_all', 'local_search_hint', 'local_search_explore', 'local_search_best'}
files = sorted(res.glob('values*/strings_local_search.xml'))
assert len(files) == 25, len(files)
for file in files:
    assert {x.get('name') for x in ET.parse(file).getroot()} == keys, file
print(f'PASS: Aurora local search, full release classification, two themes, player settings, 25 locale files')

localized = sorted((root/'app/src/main/res').glob('values*/strings_by_wavefold.xml'))
assert len(localized) == 25
expected = {x.get('name') for x in ET.parse(root/'app/src/main/res/values/strings_by_wavefold.xml').getroot()}
for path in localized:
    assert {x.get('name') for x in ET.parse(path).getroot()} == expected, path
covers = sorted((root/'app/src/main/res/drawable').glob('by_wavefold_cover_*.xml'))
assert len(covers) == 7 and len({x.read_text() for x in covers}) == 7

# The four real statistics charts share the rounded row without changing launch indexes or counts.
replay = (app/'ui/replay/ReplayScreen.kt').read_text()
chart_row = replay.split('private fun ReplayChartRow(', 1)[1].split('private fun Habits(', 1)[0]
assert 'collectionRowFrame(textColor.copy(alpha = 0.12f)' in chart_row
assert 'RankBadge(' in chart_row and 'row.rank,' in chart_row and 'replayCount(row.plays, R.plurals.replay_play_count)' in chart_row
assert 'ReplayOverview(' in replay
assert 'summary.genreRows(CHART_LENGTH)' in replay and 'onClick = null' in replay

# Profile category cards keep their floating outer surface, with spacing instead of hairlines.
profile=(app/'ui/screens/LocalUserProfileScreen.kt').read_text()
profile_card=profile.split('private fun <T> ProfileListeningCard(',1)[1].split('private fun ProfileListeningRow(',1)[0]
assert 'RoundedCornerShape(28.dp)' in profile_card and 'Arrangement.spacedBy(12.dp)' in profile_card
assert '.height(1.dp)' not in profile_card and 'outlineVariant' not in profile_card
