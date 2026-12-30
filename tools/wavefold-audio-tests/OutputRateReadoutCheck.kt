package app.wavefold.player.playback.audio
import java.util.Locale
fun main() {
    check(OutputRateReadout.select(192000,48000,96000,48000,48000).label(Locale.US)=="192 kHz")
    check(OutputRateReadout.select(null,44100,96000,48000,48000).label(Locale("pt","BR"))=="44,1 kHz")
    check(OutputRateReadout.select(null,null,96000,48000,48000).source==OutputRateSource.NEGOTIATED)
    check(OutputRateReadout.select(null,0,null,48000,44100).source==OutputRateSource.MIXER)
    check(OutputRateReadout.select(null,null,null,null,48000).source==OutputRateSource.SYSTEM_DEFAULT)
    check(OutputRateReadout.select(null,null,null,null,null).label(Locale.US)=="—")
    check(OutputRateReadout.select(null,22050,null,null,null).label(Locale.US)=="22.05 kHz")
    println("PASS: measured/negotiated/mixer/default/unknown rate and localized precision.")
}
