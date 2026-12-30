from pathlib import Path

app=Path("app/src/main/java/app/wavefold/player")
shared=Path("sharedUi/src/jvmSharedMain/kotlin/app/wavefold/player/ui/player")
theme=(app/"ui/theme/AppArtworkTheme.kt").read_text()
activity=(app/"MainActivity.kt").read_text()
mesh=(shared/"ArtworkMeshBackdrop.kt").read_text()
player=(shared/"NowPlayingScreen.kt").read_text()
assert "rememberPlayerCoverThemeAccent(url?.takeIf(String::isNotBlank))" in theme
assert "rememberArtworkColors" not in theme
assert "rememberArtworkMesh(imageUrl, artPx = ART_PX)?.themeAccent" in mesh
assert "rememberArtworkMesh(url, { currentFrame.value() }, ART_PX, seed, canvasKey)" in player
assert "includeThemeAccent = true" in mesh and "includeThemeAccent: Boolean = false" in mesh
assert "coverThemeAccent(texels)" in mesh and "cacheStillMesh" in mesh



assert "val remoteArt = rememberRemoteArtworkUrl(song)" in player

assert "artworkAppTheme" not in activity and "artworkColors =" not in activity
assert "return rememberArtworkPalette(imageUrl,keyColors=keyColors)" in theme
print("Player retains own cover palette; global/event theme overrides removed")
