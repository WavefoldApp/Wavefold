package app.wavefold.player.playback.audio

/** Display the output rate and its provenance, never claim a guessed rate is measured. */
internal enum class OutputRateSource { ACTIVE, NEGOTIATED, MIXER, SYSTEM_DEFAULT, UNKNOWN }
internal data class OutputRateReadout(val hz:Int?, val source:OutputRateSource) {
    fun label(locale: java.util.Locale): String = hz?.let {
        java.text.NumberFormat.getNumberInstance(locale).apply {
            maximumFractionDigits=3
            minimumFractionDigits=0
            isGroupingUsed=false
        }.format(it/1000.0)+" kHz"
    } ?: "—"

    companion object {
        fun select(bitPerfect:Int?, actual:Int?, negotiated:Int?, mixer:Int?, systemDefault:Int?):OutputRateReadout {
            val candidates=listOf(
                bitPerfect to OutputRateSource.ACTIVE,
                actual to OutputRateSource.ACTIVE,
                negotiated to OutputRateSource.NEGOTIATED,
                mixer to OutputRateSource.MIXER,
                systemDefault to OutputRateSource.SYSTEM_DEFAULT,
            )
            val result=candidates.firstOrNull { (hz,_) -> hz != null && hz > 0 }
            return if(result==null) OutputRateReadout(null,OutputRateSource.UNKNOWN) else OutputRateReadout(result.first,result.second)
        }
    }
}
