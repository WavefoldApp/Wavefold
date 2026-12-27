# Wavefold · Android TV development

This directory retains the inherited Android TV / Google TV implementation. It is not an official Wavefold TV release: the module still has legacy application identifiers and requires a separate branding, local-library and real-device review before distribution.

The TV interface uses Compose for TV and reuses the phone app's data, playback, resources and native code, together with `:shared` and `:sharedUi`. Do not assume phone features or network integrations are supported on TV.

| Path | Responsibility |
| --- | --- |
| `src/main/java/.../ui/tv/**`, `TvActivity.kt` | Remote-first TV interface |
| `src/main/java/...` | TV replacements for selected phone classes |
| `src/main/res` | TV-only resources and theme |
| `src/main/AndroidManifest.xml` | TV-specific manifest and launcher |

For local development with the Android SDK configured:

```bash
./gradlew :tv:assembleProdDebug
```

The [Wavefold pipeline](../docs/en/PIPELINE.md) currently publishes only Android phone releases and the companion build. A successful TV compile is not evidence of a production-ready TV app.
