package app.wavefold.player.data
fun main() {
    check(SmartMetadataFacts.year("2026-12-24") == 2026)
    check(SmartMetadataFacts.year("1999") == 1999)
    check(SmartMetadataFacts.year("unknown") == null)
    check(SmartMetadataFacts.bitrate(320000) == 320)
    check(SmartMetadataFacts.bitrate(0) == null)
    check(SmartMetadataFacts.quality("audio/flac","flac",700) == "LOSSLESS")
    check(SmartMetadataFacts.quality("audio/alac","m4a",900) == "LOSSLESS")
    check(SmartMetadataFacts.quality("audio/mp4a-latm","m4a",256) == "HIGH")
    check(SmartMetadataFacts.quality("audio/mpeg","mp3",192) == "STANDARD")
    check(SmartMetadataFacts.quality(null,"m4a",null) == null)
    check(SmartMetadataFacts.quality(null,"m4a",960) == null)
    check(SmartMetadataFacts.quality(null,"wav",null) == null)
    check(SmartMetadataFacts.quality("audio/raw","wav",null) == "LOSSLESS")
    check(SmartMetadataFacts.quality(null,"flac",null) == "LOSSLESS")
    check(SmartMetadataFacts.quality(null,null,null,"HIGH") == "HIGH")
    println("PASS: actual tag year, bitrate, codec-based distinction of ALAC/AAC, WAV unknown vs PCM, and missing metadata")
}
