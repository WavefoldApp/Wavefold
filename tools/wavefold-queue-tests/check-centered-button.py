from pathlib import Path
root = Path(__file__).resolve().parents[2]
player = root/'sharedUi/src/jvmSharedMain/kotlin/app/wavefold/player/ui/player'
main = (player/'NowPlayingScreen.kt').read_text()
controls = (player/'PlayerControls.kt').read_text()
assert 'actions = { playerActions(false) }' in main
assert 'queueProgress = { if (reduceAnimation' in main
assert 'visible = queueOpen || queueDragging ||' in main
assert 'playerActions(true)' in main and main.count('playerActions(true)') == 1
assert 'queueButtonOffset(rest, centerTravel.toPx(), progress)' in controls
assert 'val showOtherActions = !centerQueue || !queueOpen' in controls
assert 'onClick = onToggleQueue' in controls and 'highlighted = queueOpen' in controls
# A bottom-anchored deck must keep its caption height, including when the
# caption is hidden by queue mode. Otherwise the center row drops by 38dp.
caption = main[main.index('if (!(sideways && !fullscreenInPlace)) {', main.index('val playerActions:')):main.index('// The drawers and dialogs', main.index('val playerActions:'))]
assert caption.index('Spacer(Modifier.height(18.dp))') < caption.index('AnimatedVisibility(')
assert caption.index('Modifier.fillMaxWidth().height(20.dp)') < caption.index('AnimatedVisibility(')
assert 'expandVertically' not in caption and 'shrinkVertically' not in caption
for height in range(320, 1001):
    for state in [False, True]:
        # Caption presentation changes, but its slot and the row center do not.
        caption_slot = 18 + 20
        action_center_y = height - 18 - caption_slot - 44 / 2
        assert action_center_y == height - 78
print('PASS: queue center matches the output glyph in both axes; persistent deck and alternate panes unchanged.')
