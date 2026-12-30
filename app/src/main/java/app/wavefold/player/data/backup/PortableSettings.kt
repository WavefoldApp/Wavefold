package app.wavefold.player.data.backup

import app.wavefold.player.data.stats.Backup.PrefValue

/** Deliberate allowlist. Device grants, account IDs, auth, hosts/URLs, passwords,
 * external services, write permission and retired features are never exported
 * or accepted from a backup. Unknown future preferences remain device-local. */
internal object PortableSettings {
    private val types = mapOf(
        "audio_quality" to "string",
        "audio_quality_wifi" to "string",
        "audio_quality_cellular" to "string",
        "upgrade_length_slack_seconds" to "int",
        "audio_quality_download" to "string",
        "wifi_only_downloads" to "bool",
        "export_downloads" to "bool",
        "sync_downloaded_playlists" to "bool",
        "download_liked_songs" to "bool",
        "crossfade_seconds" to "int",
        "wavefold_continue_playback" to "bool",
        "smart_fade_enabled" to "bool",
        "haptic_feedback_enabled" to "bool",
        "automix_art_transition" to "bool",
        "automix_mini_art_transition" to "bool",
        "sleep_timer_fade_out" to "bool",
        "automix_same_album" to "bool",
        "automix_performance_mode" to "string",
        "skip_silence" to "bool",
        "output_pcm_mode" to "string",
        "prefer_usb_dac" to "bool",
        "bit_perfect_mode" to "string",
        "convert_for_limited_dac" to "bool",
        "loudness_normalization" to "bool",
        "loudness_off_on_speaker" to "bool",
        "dolby_atmos" to "bool",
        "direct_source_stream" to "bool",
        "youtube_premium_audio" to "bool",
        "spatial_audio" to "bool",
        "equalizer_enabled" to "bool",
        "equalizer_mode" to "string",
        "equalizer_tone_x" to "int",
        "equalizer_tone_y" to "int",
        "equalizer_focused" to "bool",
        "equalizer_balance" to "float",
        "equalizer_bands" to "string",
        "playback_speed" to "float",
        "karaoke_vocal_level" to "float",
        "karaoke_drums_level" to "float",
        "karaoke_bass_level" to "float",
        "karaoke_other_level" to "float",
        "theme_mode" to "string",
        "home_greeting" to "bool",
        "day_atmosphere" to "bool",
        "app_font" to "string",
        "autoplay" to "bool",
        "auto_play_on_bluetooth_connection" to "bool",
        "shuffle_enabled" to "bool",
        "repeat_mode" to "int",
        "show_nerd_stats" to "bool",
        "keep_screen_on" to "bool",
        "audio_cache_limit_bytes" to "long",
        "reduce_animation" to "bool",
        "high_performance_mode" to "bool",
        "performance_refresh_rate" to "int",
        "stop_on_task_removed" to "bool",
        "hide_volume_bar" to "bool",
        "hide_player_handle" to "bool",
        "hide_status_bar_in_player" to "bool",
        "hide_song_status" to "bool",
        "hide_lyrics_preview" to "bool",
        "lyrics_card_logo" to "bool",
        "show_queue_history" to "bool",
        "swipe_to_play_next" to "bool",
        "player_swipe_skips_tracks" to "bool",
        "dont_repeat_suggestions" to "bool",
        "prefer_music_only" to "bool",
        "hide_recents" to "bool",
        "hide_home_videos" to "bool",
        "online_explicit_metadata" to "bool",
        "hide_top_picks" to "bool",
        "home_speed_dial" to "bool",
        "karaoke_feature" to "bool",
        "hide_home_chips" to "bool",
        "home_layout" to "string",
        "hide_home_moods" to "bool",
        "square_video_thumbnails" to "bool",
        "smart_version_alignment" to "bool",
        "reduce_dynamic_blur" to "bool",
        "disable_blend_effects" to "bool",
        "liquid_glass" to "bool",
        "glass_performance" to "bool",
        "compact_bar_on_scroll" to "bool",
        "progressive_blur" to "bool",
        "lyrics_blur" to "bool",
        "lyrics_offset_ms" to "int",
        "translation_language" to "string",
        "animated_canvas" to "bool",
        "disable_artist_video" to "bool",
        "canvas_over_cellular" to "bool",
        "disable_spotify_canvas" to "bool",
        "spotify_canvas_auto_hide" to "bool",
        "prioritize_spotify_canvas" to "bool",
        "full_bleed_artwork" to "bool",
        "portrait_cover_art" to "bool",
        "full_bleed_detail_artwork" to "bool",
        "show_total_duration" to "bool",
        "player_theme" to "string",
        "legacy_mesh_gradient" to "bool",
        "last_player_screen" to "string",
        "synced_lyrics" to "bool",
        "lyrics_sources" to "string",
        "lyrics_sources_seen" to "string",
        "lyrics_source_order" to "string",
        "prioritize_syllable_sync" to "bool",
        "replay_genres" to "bool",
        "filter_non_music_audio" to "bool",
        "show_cache_folder" to "bool",
        "local_music_sort" to "string",
        "local_artist_albums_preview" to "bool",
        "downloaded_music_sort" to "string",
        "library_sort" to "string",
        "wavefold_library_collection_view_type" to "string",
        "detail_song_sorts" to "string",
        "local_music_view_type" to "string",
        "downloaded_music_view_type" to "string",
        "pinned_playlists" to "string",
        "search_history" to "string",
        "addon_search_history" to "string",
    )
    val keys get() = types.keys
    fun export(values: Map<String, Any?>): Map<String, PrefValue> =
        values.mapNotNull { (key,value) ->
            val encoded = PrefValue.of(value)
            if(encoded != null && valid(key,encoded)) key to encoded else null
        }.toMap()

    fun validate(values: Map<String, PrefValue>, legacy: Boolean = false): Map<String, Any?> {
        if (!legacy) require(values.keys.all { it in keys }) { "Unsupported backup setting" }
        return values.filterKeys { it in keys }.mapValues { (key,value) ->
            require(valid(key,value)) { "Invalid backup setting" }
            value.decoded()
        }
    }
    private fun valid(key:String, value:PrefValue):Boolean {
        if(types[key] != value.type) return false
        val decoded=value.decoded() ?: return false
        return when(decoded) {
            is Float -> decoded.isFinite()
            is String -> decoded.length <= 1_000_000
            is Set<*> -> decoded.size <= 10_000 && decoded.all { it is String && it.length <= 4096 }
            else -> true
        }
    }
}
