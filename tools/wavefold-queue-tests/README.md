# Local queue restoration regression checks

This directory validates the Wavefold local playback queue and session restoration. It does not contain a Listen Together or Tor test.

- `QueueResumeCheck.kt`: synthetic queue and restoration cases.
- `check-wiring.py`: source wiring and regression checks.

Run the wiring check from the repository root:

```bash
python3 tools/wavefold-queue-tests/check-wiring.py
```

For the full Android validation and other local playback tests, use the [pipeline guide](../../docs/en/PIPELINE.md). Real-device tests remain necessary for playback, restoration and physical audio output.
