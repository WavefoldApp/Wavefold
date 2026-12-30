from pathlib import Path
root=Path(__file__).resolve().parents[2]
player=root/'sharedUi/src/jvmSharedMain/kotlin/app/wavefold/player/ui/player'
edge=(player/'ArtworkEdgeFill.kt').read_text()
gradient=(player/'ArtworkEdgeGradient.kt').read_text()
cover=(player/'AutoMixCover.kt').read_text()
state=(player/'PlayerState.kt').read_text()
assert 'Brush.linearGradient' in edge and 'srcSize = IntSize' not in edge
assert 'withContext(Dispatchers.Default)' in edge and 'image.readPixels(strip' in edge
assert 'remember(image)' in edge and 'coerceIn(1, 32)' in edge
assert 'smoothEdgeColors' in edge and 'radius + 1' in gradient
assert 'drawArtworkEdgeFill(bitmap, edges)' in cover and 'drawArtworkEdgeFill(it, edges)' in cover
assert 'contentScale = ContentScale.Fit' in cover
assert '.forPixelAccess()' in state
print('PASS: smooth edge extension for both live and prepared covers, original image unaltered; sampling off-main.')
