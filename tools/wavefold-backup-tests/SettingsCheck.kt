package app.wavefold.player.data.backup

import app.wavefold.player.data.stats.Backup.PrefValue

fun main() {
    val sample = mapOf("theme_mode" to "DARK", "crossfade_seconds" to 3, "proxy_password" to "secret", "local_music_folder_uri" to "private", "hide_explicit" to true, "lock_screen" to true, "listen_together_server" to "private")
    val exported = PortableSettings.export(sample)
    check(exported.keys == setOf("theme_mode", "crossfade_seconds"))
    check(PortableSettings.validate(exported) == sample.filterKeys { it in exported.keys })
    check(runCatching { PortableSettings.validate(mapOf("proxy_password" to PrefValue("string","pw"))) }.isFailure)
    check(PortableSettings.validate(mapOf("proxy_password" to PrefValue("string","pw")),legacy=true).isEmpty())
    check(runCatching { PortableSettings.validate(mapOf("crossfade_seconds" to PrefValue("string","3"))) }.isFailure)
    check(runCatching { PortableSettings.validate(mapOf("playback_speed" to PrefValue("float","NaN"))) }.isFailure)
    check(runCatching { PortableSettings.validate(mapOf("theme_mode" to PrefValue("string",null))) }.isFailure)
    check("online_explicit_metadata" in PortableSettings.keys && "hide_explicit" !in PortableSettings.keys)
    println("Portable preferences: 8 cases passed")
}
