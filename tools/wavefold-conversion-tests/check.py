"""Regression: the separate file converter must not return to the player."""
from pathlib import Path
root = Path(__file__).resolve().parents[2]
app = root / "app"
src = app / "src/main/java/app/wavefold/player"
for path in src.rglob("*.kt"):
    content = path.read_text()
    assert not any(token in content for token in ("AppRoute.AudioConverter", "LocalAudioConverter",
        "AudioConversionPolicy", "onConvertAudio", "wavefold_convert_", "libwavefoldconvert.so")), path
assert not list(app.glob("src/main/res/values*/strings_wavefold_converter.xml"))
assert not list(app.glob("src/main/jniLibs/*/libwavefoldconvert.so"))
assert not (root / "native/converter").exists()
assert "native/converter/" not in (root / ".github/workflows/pipeline.yml").read_text()
for abi in ("arm64-v8a", "armeabi-v7a", "x86_64"):
    assert (app / "src/main/jniLibs" / abi / "libffmpegJNI.so").is_file(), abi
assert (src / "playback/audio/bitperfect/DacFormatConverter.kt").is_file()
assert (src / "ui/screens/MetadataEditorScreen.kt").is_file()
print("PASS: file converter absent; playback decoders, DAC conversion and metadata editor preserved")
