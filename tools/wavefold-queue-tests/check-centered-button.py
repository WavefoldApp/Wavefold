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
print('PASS: persistent queue button follows queue motion and closes it from center; alternate panes unchanged.')
