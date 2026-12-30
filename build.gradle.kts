// Top-level build configuration. AGP supplies the matching D8/R8 toolchain.
/*
 * The version of the phone app and of the watch app that ships inside it, in
 * one place. The watch has to move with the phone: it is installed and updated
 * from the phone's own APK (see app/build.gradle.kts), and Android refuses an
 * update whose versionCode is lower than the one installed.
 *
 * No "v" in the name — the in-app updater reads it as a number; the "v" is the
 * release tag's alone.
 */
extra["wavefoldVersionCode"] = 174
extra["wavefoldVersionName"] = "2.0.0"

/*
 * Development builds carry the current prerelease suffix by default. Tagged
 * production builds provide the validated suffix through wavefold.versionSuffix;
 * an explicitly empty value is reserved for a stable release.
 * Phone and Wear OS use the same version name and code.
 */
extra["wavefoldReleaseSuffix"] = providers.gradleProperty("wavefold.versionSuffix").orElse("redesign.3").get().also { suffix ->
    require(suffix.isEmpty() || Regex("(?:beta(?:\\.[1-9][0-9]*)?|redesign\\.[1-9][0-9]*)").matches(suffix)) { "Invalid Wavefold release suffix" }
}

plugins {
    id("com.android.application") version "9.3.1" apply false
    id("com.android.kotlin.multiplatform.library") version "9.3.1" apply false
    id("org.jetbrains.kotlin.multiplatform") version "2.4.21" apply false
    id("org.jetbrains.kotlin.jvm") version "2.4.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.4.21" apply false
    id("org.jetbrains.compose") version "1.10.3" apply false
}
