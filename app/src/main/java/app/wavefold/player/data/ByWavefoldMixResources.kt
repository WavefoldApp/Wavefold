package app.wavefold.player.data

import app.wavefold.player.R
import app.wavefold.player.data.stats.ByWavefoldMix

internal fun ByWavefoldMix.titleResource(): Int = when (this) {
    ByWavefoldMix.MORNING -> R.string.by_wavefold_morning
    ByWavefoldMix.AFTERNOON -> R.string.by_wavefold_afternoon
    ByWavefoldMix.NIGHT -> R.string.by_wavefold_night
    ByWavefoldMix.DAWN -> R.string.by_wavefold_dawn
    ByWavefoldMix.FOR_YOU -> R.string.by_wavefold_for_you
    ByWavefoldMix.REDISCOVER -> R.string.by_wavefold_rediscover
    ByWavefoldMix.DISCOVERY -> R.string.by_wavefold_discovery
    ByWavefoldMix.SPRING -> R.string.by_wavefold_spring
    ByWavefoldMix.SUMMER -> R.string.by_wavefold_summer
    ByWavefoldMix.AUTUMN -> R.string.by_wavefold_autumn
    ByWavefoldMix.WINTER -> R.string.by_wavefold_winter
    ByWavefoldMix.QUARTER -> R.string.by_wavefold_quarter
}

internal fun ByWavefoldMix.descriptionResource(): Int = when (this) {
    ByWavefoldMix.MORNING, ByWavefoldMix.AFTERNOON, ByWavefoldMix.NIGHT, ByWavefoldMix.DAWN -> R.string.by_wavefold_daypart_description
    ByWavefoldMix.FOR_YOU -> R.string.by_wavefold_for_you_description
    ByWavefoldMix.REDISCOVER -> R.string.by_wavefold_rediscover_description
    ByWavefoldMix.DISCOVERY -> R.string.by_wavefold_discovery_description
    ByWavefoldMix.SPRING, ByWavefoldMix.SUMMER, ByWavefoldMix.AUTUMN, ByWavefoldMix.WINTER -> R.string.by_wavefold_season_description
    ByWavefoldMix.QUARTER -> R.string.by_wavefold_quarter_description
}

internal fun ByWavefoldMix.coverResource(): Int = when (this) {
    ByWavefoldMix.MORNING -> R.drawable.by_wavefold_cover_morning
    ByWavefoldMix.AFTERNOON -> R.drawable.by_wavefold_cover_afternoon
    ByWavefoldMix.NIGHT -> R.drawable.by_wavefold_cover_night
    ByWavefoldMix.DAWN -> R.drawable.by_wavefold_cover_dawn
    ByWavefoldMix.FOR_YOU -> R.drawable.by_wavefold_cover_for_you
    ByWavefoldMix.REDISCOVER -> R.drawable.by_wavefold_cover_rediscover
    ByWavefoldMix.DISCOVERY -> R.drawable.by_wavefold_cover_discovery
    ByWavefoldMix.SPRING -> R.drawable.by_wavefold_cover_spring
    ByWavefoldMix.SUMMER -> R.drawable.by_wavefold_cover_summer
    ByWavefoldMix.AUTUMN -> R.drawable.by_wavefold_cover_autumn
    ByWavefoldMix.WINTER -> R.drawable.by_wavefold_cover_winter
    ByWavefoldMix.QUARTER -> R.drawable.by_wavefold_cover_quarter
}
