"""Retired functionality: no active entry points, transports, or native payloads.
The normal player, local library and Connect to PC are intentionally retained."""
from pathlib import Path
root=Path(__file__).resolve().parents[2]
java=root/'app/src/main/java/app/wavefold/player'
settings=(java/'ui/screens/SettingsSheet.kt').read_text()
main=(java/'MainActivity.kt').read_text()
manifest=(root/'app/src/main/AndroidManifest.xml').read_text()
prefs=(java/'data/settings/AppSettings.kt').read_text()
service=(java/'playback/PlaybackService.kt').read_text()
build=(root/'app/build.gradle.kts').read_text()
router=(java/'data/listentogether/PrivateInviteRouter.kt').read_text()
audio=(java/'data/listentogether/HostedAudioRuntime.kt').read_text()
assert 'val privateRoomExperimental = false' in build
assert 'providers.gradleProperty("wavefold.privateRoomExperimental")' not in build
assert 'onListenTogether = {}' in main and 'navigator.push(AppRoute.ListenTogether)' not in main
assert 'PrivateRoomVisibilityScreen(' not in main and 'onOpenPrivateRoom' not in settings
assert 'val showListenTogetherButton = MutableStateFlow(false)' in prefs
assert prefs.count('showListenTogetherButton.value = false')>=2
assert 'HostedRoomInviteActivity' not in manifest and 'TorService' not in manifest
assert 'wavefold-private' not in manifest
for word in ('tor-android','webrtc-android','proguard-private-preview.pro'):
    assert word not in build
for f in ('HostedRoomRuntime.kt','EmbeddedTorSession.java','HostedRtcTransport.kt'):
    assert not (java/'data/listentogether'/f).exists()
assert not list((root/'app/src/main/jniLibs').rglob('libwavefold_pq.so'))
assert not list((root/'app/libs').glob('*tor-android*.aar'))
assert not list((root/'app/libs').glob('*webrtc*.aar'))
assert 'PrivateRoomPlaybackRuntime.attach' not in service and 'SharedRoomDataSource.RoutingFactory' not in service
assert 'ACTION_PARTY_START -> Unit' in service and '.add(partyStartCommand)' not in service
assert 'val invite: PrivateInviteAdmission.Invite? = null' in router
assert 'val hosted: HostedPartyInvite? = null' in router
assert 'fun availableSlots()=0' in audio and 'fun libraryUri(song:Song):Uri?=null' in audio
assert 'ConnectSettingsRow' not in settings and 'R.string.connect_to_pc' not in settings
assert 'ktor-server-cio' not in build and 'ktor-server-websockets' not in build
assert not (java/'connect/LanConnect.kt').exists()
assert 'LocalMediaRepository' in main
# Recap banner sits between the header and statistics. Old Replay route retained.
home=(java/'ui/screens/LocalHomeScreen.kt').read_text()
assert home.index('item(key = "local:heading")') < home.index('RecapAnnouncementBanner(badge)') < home.index('item(key = "local:statistics")')
assert 'recapRevisit = replayYearBadge.takeIf { RecapBannerPolicy.compactVisible(yearForBadge, recapViewed) }' in main
assert 'HomeBrandHeader(replayYear' not in home
assert home.index('RecapRevisitCard(badge)') < home.index('item(key = "local:statistics")')
assert 'recapAnnouncement = replayYearBadge.takeIf { showRecapAnnouncement }' in main
assert 'RecapBannerPolicy.markViewed' in main and 'navigator.push(AppRoute.Replay)' in main
menu=(java/'ui/components/SongActionsMenu.kt').read_text()
assert menu.index('R.string.metadata_editor)')<menu.index('R.string.song_info)')
assert 'LoadingActionRow(SfIcons.Person, stringResource(R.string.open_artist)' in menu
print("PASS: room removed from Android entrypoints, transport/native dependencies retired, Connect retired/local retained; Recap banner position and track menu ordering verified")
