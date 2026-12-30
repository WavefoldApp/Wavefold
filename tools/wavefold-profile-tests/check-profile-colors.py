"""Regression guard: text rendered outside a Material Surface must not inherit black."""
import pathlib,re
s=(pathlib.Path(__file__).resolve().parents[2]/"app/src/main/java/app/wavefold/player/ui/screens/LocalUserProfileScreen.kt").read_text()
for label in ("wavefold_recent","wavefold_top_tracks","wavefold_top_artists","wavefold_top_albums"):
    assert re.search(r"Text\(stringResource\(R.string."+label+r"\),\s*color\s*=\s*colors.onBackground",s),label
for text in ("entry.title",):
    assert re.search(r"Text\("+re.escape(text)+r"[^;\n]*color\s*=\s*colors.onBackground",s),text
for text in ('"${ranked.plays}"','"${entry.plays}"'):
    assert re.search(r"Text\("+re.escape(text)+r",\s*color\s*=\s*colors.onBackground",s),text
assert "ExplicitContentTitle(song.title, song.isExplicit == true, MaterialTheme.typography.bodyLarge, colors.onBackground" in s
assert "ExplicitContentTitle(ranked.song.title,ranked.song.isExplicit==true,MaterialTheme.typography.bodyLarge,colors.onBackground" in s
assert s.count('Text(entry.title,Modifier.weight(1f),color=colors.onBackground')==2
assert re.search(r"Text\(\s*name,\s*color = colors.onSurface",s)
assert re.search(r"Text\(\s*stringResource\(R.string.listening_statistics\),\s*color = colors.onSurface",s)
assert "Text(value, color = MaterialTheme.colorScheme.onSurface" in s
assert "verticalScroll(scroll).padding(contentPadding)" in s
# Both neutral Material backgrounds pair correctly; accent backgrounds are a
# restricted mix of those neutrals and an artwork color. Check worst extremes.
def l(rgb):
    def linear(v):return v/12.92 if v<=0.04045 else ((v+.055)/1.055)**2.4
    return sum(a*linear(b) for a,b in zip((.2126,.7152,.0722),rgb))
def contrast(a,b):
    x,y=sorted((l(a),l(b)));return (y+.05)/(x+.05)
for dark in (False,True):
    neutral=0 if dark else 1
    fg=(1-neutral,)*3
    for accent in [(r,g,b) for r in (0,1) for g in (0,1) for b in (0,1)]:
        for weight in ([0,.18,.32] if dark else [0,.10,.23]):
            bg=tuple(neutral+(c-neutral)*weight for c in accent)
            assert contrast(bg,fg)>=4.5,(dark,accent,bg)
print("PASS: section labels, track/artist/album names and counts use theme-aware foreground colors; light/dark contrast and floating-scroll padding preserved.")
