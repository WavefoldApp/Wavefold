# Contributing to Wavefold

Thank you for contributing to Wavefold. Follow these guidelines to ensure an efficient development and review process.

## Proposing Contributions
- Substantial features, refactors, or UI redesigns should normally be discussed before implementation. Open an issue on GitHub to outline your proposal.
- Straightforward bug fixes, documentation improvements, or minor corrections can be submitted directly as a Pull Request.

## Branch and Pull Request Workflow
Always check the repository for the current active version or development branch before starting work.

Base new work on `dev`; `main` is reserved for stable updates through reviewed pull requests.

When contributing:
- Fork the repository and create a descriptive branch (e.g., `fix/playback-buffer`, `docs/translation-guide`).
- Keep pull requests focused on a single change or bug fix. Avoid mixing unrelated refactors, cosmetic tweaks, or mass reformatting with functional changes.
- Keep your branch reasonably synchronized with the target base branch.
- Provide a clear PR description explaining what was changed and why.
- Include relevant testing and validation details with your PR.
- Address review feedback promptly and keep discussions focused on technical merits.

## Development Setup
The project requires the following tools:
- **JDK**: Java Development Kit 17 (Eclipse Temurin 17 recommended).
- **Android SDK**: Android 37.0 and 36; targetSdk 36, minSdk 26.
- **C/C++ NDK & CMake**: CMake 3.22.1+ and Android NDK (for native audio DSP components configured under `app/src/main/cpp`).

## Build and Test Commands
Run Gradle commands from the repository root.

Build:
```bash
./gradlew :app:assembleDevDebug -Pwavefold.bundleWear=false
```

Windows:
```powershell
.\gradlew.bat :app:assembleDevDebug -Pwavefold.bundleWear=false
```

Tests:
```bash
./gradlew :app:testDevDebugUnitTest -Pwavefold.bundleWear=false
```

Windows:
```powershell
.\gradlew.bat :app:testDevDebugUnitTest -Pwavefold.bundleWear=false
```

Run a specific test:
```bash
./gradlew :app:testDevDebugUnitTest -Pwavefold.bundleWear=false --tests "app.wavefold.player.playback.audio.DirectAudioStreamingRegressionTest"
```

The inherited Gradle property and Kotlin namespace remain internal compatibility identifiers. Use the Wavefold application IDs and release names in public documentation.

## Code Quality
- Follow idiomatic Kotlin and Jetpack Compose conventions.
- Maintain the project's existing architecture and separation of concerns (UI, domain logic, playback services, and data repositories).
- Write unit tests for new logic, fixes, and edge cases.
- Contributors should run relevant tests, must not introduce new failures, and should document known pre-existing failures when applicable.
- Keep diffs focused and minimal. Avoid unnecessary third-party dependencies.

## Audio Changes and Telemetry
For audio changes: application telemetry must not be presented as proof of physical hardware behavior unless that hardware behavior was actually verified.

Distinguish clearly between source metadata, decoder format, internal DSP format, AudioTrack output, AudioFlinger/HAL state, advertised device capability, and external physical endpoint behavior.

## Review Process
All pull requests require review and approval by repository maintainers before merging. Maintainers review changes for correctness, architecture fit, and maintainability.

## Dependencies and Licensing
Wavefold is licensed under the **GNU General Public License v3.0 (GPLv3)**.

All contributed code and dependencies must be strictly compatible with GPLv3. Avoid introducing external dependencies unless strictly necessary; any new dependency must be evaluated for necessity, binary size, and license compliance.

## Wavefold development workflow

Use `dev` for development, PRs for integration into `main`, and follow the [pipeline and pre-commit cleanup policy](docs/en/PIPELINE.md).
