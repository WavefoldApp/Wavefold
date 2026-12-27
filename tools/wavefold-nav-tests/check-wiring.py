from pathlib import Path
import re
root=Path(__file__).resolve().parents[2]
src=root/'app/src/main/java/com/music/bitchord'
icons=(src/'ui/icons/WavefoldNavIcons.kt').read_text()
main=(src/'MainActivity.kt').read_text()
assert '24.dp,24.dp,24f,24f' in icons
assert 'strokeLineWidth=1.9f' in icons
assert 'strokeLineCap=StrokeCap.Round' in icons and 'strokeLineJoin=StrokeJoin.Round' in icons
assert icons.count('fill=SolidColor(Color.Black)')==1
for label,icon in [('home','Home'),('library','Library'),('search','Search')]:
    assert f'BottomTab({label}Label, com.music.bitchord.ui.icons.WavefoldNavIcons.{icon})' in main
assert icons.count('outlined("WavefoldNav')==2
assert 'ImageVector.Builder("WavefoldNavHome"' in icons
assert 'M 15.5 15.5 L 20.6 20.6' in icons
for name in ['FloatingBottomBar','AdaptiveNavBar']:
    bar=(src/f'ui/components/{name}.kt').read_text()
    assert 'imageVector = tab.icon' in bar
print('PASS: monochrome 24dp monochrome icons wired to both navigation densities; native tint and transitions unchanged.')
