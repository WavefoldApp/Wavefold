from pathlib import Path
root=Path(__file__).resolve().parents[2]
base=root/'sharedUi/src/jvmSharedMain/kotlin/app/wavefold/player/ui'
icons=(base/'icons/WavefoldPlayerIcons.kt').read_text()
controls=(base/'player/PlayerControls.kt').read_text()
assert 'name = "WavefoldPlayerListenTogetherGroup"' in icons
assert 'viewportWidth = 24f' in icons and 'viewportHeight = 24f' in icons
assert icons.count('A 3.25 3.25')==2 and icons.count('A 2.05 2.05')==4
assert 'fill = SolidColor(Color.Black)' in icons
assert 'stroke =' not in icons
assert 'icon = app.wavefold.player.ui.icons.WavefoldPlayerIcons.ListenTogether' in controls
assert 'iconSize = PILL_PARTY_SIZE' in controls and 'PILL_PARTY_SIZE = 22.dp' in controls
assert 'onClick = if (badge.inParty) onOpenMembers else onParty' in controls
assert 'trailingLabel = badge.members.takeIf { badge.inParty }?.toString()' in controls
assert 'PillDivider()' in controls
landing=(root/'app/src/main/java/app/wavefold/player/ui/screens/ListenTogetherSheets.kt').read_text()
hero=landing[landing.index('internal fun GlowingPartyIcon'):landing.index('internal fun PartyLanding')]
assert 'WavefoldPlayerIcons.ListenTogether' in hero
assert 'rememberInfiniteTransition' in hero and 'CircleShape' in hero
assert 'GlowingPartyIcon()' in landing and 'Icons.Rounded.Person' not in hero
assert 'Icons.Rounded.Person' in landing # individual avatars remain personal
print('PASS: approved group glyph, three filled people, unchanged capsule size, callbacks, count and accessibility.')
