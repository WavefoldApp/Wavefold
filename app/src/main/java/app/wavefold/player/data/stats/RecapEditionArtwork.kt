package app.wavefold.player.data.stats

import kotlin.math.PI
import kotlin.math.sin

/** Stable edition artwork: a year keeps its identity across devices, story and cover. */
internal data class RecapEditionArtwork(
    val dark: Int,
    val mid: Int,
    val light: Int,
    val accent: Int,
    val phase: Float,
) {
    fun contour(x: Float, strand: Int): Float {
        val angle = x * 2.25f * PI.toFloat() + phase
        return 0.32f + strand * 0.034f + 0.14f * sin(angle + strand * 0.085f) +
            0.07f * sin(angle * 1.7f + strand * 0.11f)
    }

    companion object {
        fun forYear(year: Int): RecapEditionArtwork {
            val i = Math.floorMod(year - 2026, 8)
            val colors = palettes[i]
            return RecapEditionArtwork(colors[0], colors[1], colors[2], colors[3],
                Math.floorMod(year.toLong() * 137L, 360L).toFloat() * PI.toFloat() / 180f)
        }

        // Story colours stay dark enough for white subtitles; cover uses the brighter accent.
        private val palettes = listOf(
            intArrayOf(0xFF130D29.toInt(), 0xFF391548.toInt(), 0xFF742B64.toInt(), 0xFFFFA3D3.toInt()),
            intArrayOf(0xFF071D2A.toInt(), 0xFF123D4B.toInt(), 0xFF23676A.toInt(), 0xFF9AEEE5.toInt()),
            intArrayOf(0xFF241414.toInt(), 0xFF582C24.toInt(), 0xFF814726.toInt(), 0xFFFFCA93.toInt()),
            intArrayOf(0xFF0C192A.toInt(), 0xFF24336C.toInt(), 0xFF3D57A1.toInt(), 0xFFB1C8FF.toInt()),
            intArrayOf(0xFF201B0E.toInt(), 0xFF4A3D1A.toInt(), 0xFF746323.toInt(), 0xFFF7E49B.toInt()),
            intArrayOf(0xFF27131B.toInt(), 0xFF592137.toInt(), 0xFF85364B.toInt(), 0xFFFFB0AD.toInt()),
            intArrayOf(0xFF102219.toInt(), 0xFF254E33.toInt(), 0xFF487244.toInt(), 0xFFCBF6A7.toInt()),
            intArrayOf(0xFF20152A.toInt(), 0xFF45315F.toInt(), 0xFF634D7D.toInt(), 0xFFE2CBFF.toInt()),
        )
    }
}
