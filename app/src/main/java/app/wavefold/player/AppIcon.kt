package app.wavefold.player

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

/**
 * The home-screen icon choices. Each is an `<activity-alias>` in the manifest
 * carrying the launcher intent filter; exactly one is enabled at a time.
 *
 * The glass icons are adaptive icons whose foreground already holds the finished
 * icon in its own shape (Apple squircle, Samsung squircle or Pixel circle), so
 * [previewRes] — that foreground — shows the variant as designed rather than
 * through the device's launcher mask. The first two keep yesterday's alias
 * names so a choice made before the update stays enabled.
 */
enum class AppIcon(val alias: String, val iconRes: Int, val labelRes: Int, val previewRes: Int? = null) {
    Default("LauncherDefault", R.mipmap.ic_launcher, R.string.app_icon_default),
    Monochrome("LauncherMonochrome", R.mipmap.ic_monochrome, R.string.app_icon_monochrome),
    PaletteRuby("LauncherPaletteRuby", R.mipmap.ic_palette_ruby, R.string.app_icon_palette_ruby),
    PaletteCobalt("LauncherPaletteCobalt", R.mipmap.ic_palette_cobalt, R.string.app_icon_palette_cobalt),
    PaletteAurora("LauncherPaletteAurora", R.mipmap.ic_palette_aurora, R.string.app_icon_palette_aurora),
    PaletteEmber("LauncherPaletteEmber", R.mipmap.ic_palette_ember, R.string.app_icon_palette_ember),
    PaletteMint("LauncherPaletteMint", R.mipmap.ic_palette_mint, R.string.app_icon_palette_mint),
    PaletteLavender("LauncherPaletteLavender", R.mipmap.ic_palette_lavender, R.string.app_icon_palette_lavender),
    PaletteJade("LauncherPaletteJade", R.mipmap.ic_palette_jade, R.string.app_icon_palette_jade),
    PaletteSapphire("LauncherPaletteSapphire", R.mipmap.ic_palette_sapphire, R.string.app_icon_palette_sapphire),
    PalettePlum("LauncherPalettePlum", R.mipmap.ic_palette_plum, R.string.app_icon_palette_plum),
    PaletteTide("LauncherPaletteTide", R.mipmap.ic_palette_tide, R.string.app_icon_palette_tide),
    PaletteTwilight("LauncherPaletteTwilight", R.mipmap.ic_palette_twilight, R.string.app_icon_palette_twilight),
    PaletteSunset("LauncherPaletteSunset", R.mipmap.ic_palette_sunset, R.string.app_icon_palette_sunset),
    PaletteGlassEmerald("LauncherPaletteGlassEmerald", R.mipmap.ic_palette_glass_emerald, R.string.app_icon_palette_glass_emerald, R.mipmap.ic_palette_glass_emerald_foreground),
    PaletteGlassRose("LauncherPaletteGlassRose", R.mipmap.ic_palette_glass_rose, R.string.app_icon_palette_glass_rose, R.mipmap.ic_palette_glass_rose_foreground),
    PaletteGlassGlacier("LauncherPaletteGlassGlacier", R.mipmap.ic_palette_glass_glacier, R.string.app_icon_palette_glass_glacier, R.mipmap.ic_palette_glass_glacier_foreground),
    PaletteGraphite("LauncherPaletteGraphite", R.mipmap.ic_palette_graphite, R.string.app_icon_palette_graphite),
    PalettePapaya("LauncherPalettePapaya", R.mipmap.ic_palette_papaya, R.string.app_icon_palette_papaya),
    PaletteLagoon("LauncherPaletteLagoon", R.mipmap.ic_palette_lagoon, R.string.app_icon_palette_lagoon),
    PaletteMulberry("LauncherPaletteMulberry", R.mipmap.ic_palette_mulberry, R.string.app_icon_palette_mulberry),
    PaletteGlassAmber("LauncherPaletteGlassAmber", R.mipmap.ic_palette_glass_amber, R.string.app_icon_palette_glass_amber),
    PaletteGlassIndigo("LauncherPaletteGlassIndigo", R.mipmap.ic_palette_glass_indigo, R.string.app_icon_palette_glass_indigo),
    LiquidGlass("LauncherGlassLight", R.mipmap.ic_liquid_glass, R.string.app_icon_liquid_glass, R.mipmap.ic_liquid_glass_foreground),
    LiquidGlassDark("LauncherGlassDark", R.mipmap.ic_liquid_glass_dark, R.string.app_icon_liquid_glass_dark, R.mipmap.ic_liquid_glass_dark_foreground),
    LiquidGlassClear("LauncherGlassClear", R.mipmap.ic_liquid_glass_clear, R.string.app_icon_liquid_glass_clear, R.mipmap.ic_liquid_glass_clear_foreground),
    LiquidGlassClearDark("LauncherGlassClearDark", R.mipmap.ic_liquid_glass_clear_dark, R.string.app_icon_liquid_glass_clear_dark, R.mipmap.ic_liquid_glass_clear_dark_foreground),
    SamsungGlass("LauncherSamsungGlass", R.mipmap.ic_samsung_glass, R.string.app_icon_samsung_glass, R.mipmap.ic_samsung_glass_foreground),
    SamsungGlassDark("LauncherSamsungGlassDark", R.mipmap.ic_samsung_glass_dark, R.string.app_icon_samsung_glass_dark, R.mipmap.ic_samsung_glass_dark_foreground),
    SamsungGlassClear("LauncherSamsungGlassClear", R.mipmap.ic_samsung_glass_clear, R.string.app_icon_samsung_glass_clear, R.mipmap.ic_samsung_glass_clear_foreground),
    SamsungGlassClearDark("LauncherSamsungGlassClearDark", R.mipmap.ic_samsung_glass_clear_dark, R.string.app_icon_samsung_glass_clear_dark, R.mipmap.ic_samsung_glass_clear_dark_foreground),
    PixelGlass("LauncherPixelGlass", R.mipmap.ic_pixel_glass, R.string.app_icon_pixel_glass, R.mipmap.ic_pixel_glass_foreground),
    PixelGlassDark("LauncherPixelGlassDark", R.mipmap.ic_pixel_glass_dark, R.string.app_icon_pixel_glass_dark, R.mipmap.ic_pixel_glass_dark_foreground),
    PixelGlassClear("LauncherPixelGlassClear", R.mipmap.ic_pixel_glass_clear, R.string.app_icon_pixel_glass_clear, R.mipmap.ic_pixel_glass_clear_foreground),
    PixelGlassClearDark("LauncherPixelGlassClearDark", R.mipmap.ic_pixel_glass_clear_dark, R.string.app_icon_pixel_glass_clear_dark, R.mipmap.ic_pixel_glass_clear_dark_foreground),
    NeonSilver("LauncherNeonSilver", R.mipmap.ic_neon_silver, R.string.app_icon_neon_silver, R.mipmap.ic_neon_silver_foreground),
    NeonCyan("LauncherNeonCyan", R.mipmap.ic_neon_cyan, R.string.app_icon_neon_cyan, R.mipmap.ic_neon_cyan_foreground),
    NeonViolet("LauncherNeonViolet", R.mipmap.ic_neon_violet, R.string.app_icon_neon_violet, R.mipmap.ic_neon_violet_foreground),
    SamsungNeonSilver("LauncherSamsungNeonSilver", R.mipmap.ic_samsung_neon_silver, R.string.app_icon_samsung_neon_silver, R.mipmap.ic_samsung_neon_silver_foreground),
    SamsungNeonCyan("LauncherSamsungNeonCyan", R.mipmap.ic_samsung_neon_cyan, R.string.app_icon_samsung_neon_cyan, R.mipmap.ic_samsung_neon_cyan_foreground),
    SamsungNeonViolet("LauncherSamsungNeonViolet", R.mipmap.ic_samsung_neon_violet, R.string.app_icon_samsung_neon_violet, R.mipmap.ic_samsung_neon_violet_foreground),
    PixelNeonSilver("LauncherPixelNeonSilver", R.mipmap.ic_pixel_neon_silver, R.string.app_icon_pixel_neon_silver, R.mipmap.ic_pixel_neon_silver_foreground),
    PixelNeonCyan("LauncherPixelNeonCyan", R.mipmap.ic_pixel_neon_cyan, R.string.app_icon_pixel_neon_cyan, R.mipmap.ic_pixel_neon_cyan_foreground),
    PixelNeonViolet("LauncherPixelNeonViolet", R.mipmap.ic_pixel_neon_violet, R.string.app_icon_pixel_neon_violet, R.mipmap.ic_pixel_neon_violet_foreground),
    EncaixeFigoEVinho("LauncherEncaixeFigoEVinho", R.mipmap.ic_wf_figo_e_vinho, R.string.app_icon_wf_figo_e_vinho, R.mipmap.ic_wf_figo_e_vinho_plate),
    EncaixePetroleo("LauncherEncaixePetroleo", R.mipmap.ic_wf_petroleo, R.string.app_icon_wf_petroleo, R.mipmap.ic_wf_petroleo_plate),
    EncaixeHorizontePolar("LauncherEncaixeHorizontePolar", R.mipmap.ic_wf_horizonte_polar, R.string.app_icon_wf_horizonte_polar, R.mipmap.ic_wf_horizonte_polar_plate),
    EncaixeCafeECobre("LauncherEncaixeCafeECobre", R.mipmap.ic_wf_cafe_e_cobre, R.string.app_icon_wf_cafe_e_cobre, R.mipmap.ic_wf_cafe_e_cobre_plate),
    EncaixeIrisEletrica("LauncherEncaixeIrisEletrica", R.mipmap.ic_wf_iris_eletrica, R.string.app_icon_wf_iris_eletrica, R.mipmap.ic_wf_iris_eletrica_plate),
    EncaixeAmeixaAzul("LauncherEncaixeAmeixaAzul", R.mipmap.ic_wf_ameixa_azul, R.string.app_icon_wf_ameixa_azul, R.mipmap.ic_wf_ameixa_azul_plate),
    EncaixePeonia("LauncherEncaixePeonia", R.mipmap.ic_wf_peonia, R.string.app_icon_wf_peonia, R.mipmap.ic_wf_peonia_plate),
    EncaixeMataAtlantica("LauncherEncaixeMataAtlantica", R.mipmap.ic_wf_mata_atlantica, R.string.app_icon_wf_mata_atlantica, R.mipmap.ic_wf_mata_atlantica_plate),
    EncaixeTempestade("LauncherEncaixeTempestade", R.mipmap.ic_wf_tempestade, R.string.app_icon_wf_tempestade, R.mipmap.ic_wf_tempestade_plate),
    EncaixeNevoaDeLavanda("LauncherEncaixeNevoaDeLavanda", R.mipmap.ic_wf_nevoa_de_lavanda, R.string.app_icon_wf_nevoa_de_lavanda, R.mipmap.ic_wf_nevoa_de_lavanda_plate),
    EncaixeAreiaFria("LauncherEncaixeAreiaFria", R.mipmap.ic_wf_areia_fria, R.string.app_icon_wf_areia_fria, R.mipmap.ic_wf_areia_fria_plate),
    EncaixeAtlanticoNoturno("LauncherEncaixeAtlanticoNoturno", R.mipmap.ic_wf_atlantico_noturno, R.string.app_icon_wf_atlantico_noturno, R.mipmap.ic_wf_atlantico_noturno_plate),
    EncaixeAzulArdosia("LauncherEncaixeAzulArdosia", R.mipmap.ic_wf_azul_ardosia, R.string.app_icon_wf_azul_ardosia, R.mipmap.ic_wf_azul_ardosia_plate),
    EncaixeOlivaSeco("LauncherEncaixeOlivaSeco", R.mipmap.ic_wf_oliva_seco, R.string.app_icon_wf_oliva_seco, R.mipmap.ic_wf_oliva_seco_plate),
    EncaixeBorgonha("LauncherEncaixeBorgonha", R.mipmap.ic_wf_borgonha, R.string.app_icon_wf_borgonha, R.mipmap.ic_wf_borgonha_plate),
    EncaixePerola("LauncherEncaixePerola", R.mipmap.ic_wf_perola, R.string.app_icon_wf_perola, R.mipmap.ic_wf_perola_plate),
    EncaixeVidroChampanhe("LauncherEncaixeVidroChampanhe", R.mipmap.ic_wf_vidro_champanhe, R.string.app_icon_wf_vidro_champanhe, R.mipmap.ic_wf_vidro_champanhe_plate),
    EncaixeVidroFume("LauncherEncaixeVidroFume", R.mipmap.ic_wf_vidro_fume, R.string.app_icon_wf_vidro_fume, R.mipmap.ic_wf_vidro_fume_plate),
    EncaixeVidroLapisLazuli("LauncherEncaixeVidroLapisLazuli", R.mipmap.ic_wf_vidro_lapis_lazuli, R.string.app_icon_wf_vidro_lapis_lazuli, R.mipmap.ic_wf_vidro_lapis_lazuli_plate),
    EncaixeVidroOrquidea("LauncherEncaixeVidroOrquidea", R.mipmap.ic_wf_vidro_orquidea, R.string.app_icon_wf_vidro_orquidea, R.mipmap.ic_wf_vidro_orquidea_plate),
    EncaixePrataEscovada("LauncherEncaixePrataEscovada", R.mipmap.ic_wf_prata_escovada, R.string.app_icon_wf_prata_escovada, R.mipmap.ic_wf_prata_escovada_plate),
    EncaixeFosforo("LauncherEncaixeFosforo", R.mipmap.ic_wf_fosforo, R.string.app_icon_wf_fosforo, R.mipmap.ic_wf_fosforo_plate),
    EncaixeOuroNoturno("LauncherEncaixeOuroNoturno", R.mipmap.ic_wf_ouro_noturno, R.string.app_icon_wf_ouro_noturno, R.mipmap.ic_wf_ouro_noturno_plate),
    EncaixeCeramicaAzul("LauncherEncaixeCeramicaAzul", R.mipmap.ic_wf_ceramica_azul, R.string.app_icon_wf_ceramica_azul, R.mipmap.ic_wf_ceramica_azul_plate),
    Anniversary01("LauncherAnniversary01", R.mipmap.ic_wf_anniversary_01, R.string.anniversary_icon),
    Anniversary02("LauncherAnniversary02", R.mipmap.ic_wf_anniversary_02, R.string.anniversary_icon),
    Anniversary03("LauncherAnniversary03", R.mipmap.ic_wf_anniversary_03, R.string.anniversary_icon),
    Anniversary04("LauncherAnniversary04", R.mipmap.ic_wf_anniversary_04, R.string.anniversary_icon),
    Anniversary05("LauncherAnniversary05", R.mipmap.ic_wf_anniversary_05, R.string.anniversary_icon),
    Anniversary06("LauncherAnniversary06", R.mipmap.ic_wf_anniversary_06, R.string.anniversary_icon),
    Anniversary07("LauncherAnniversary07", R.mipmap.ic_wf_anniversary_07, R.string.anniversary_icon),
    Anniversary08("LauncherAnniversary08", R.mipmap.ic_wf_anniversary_08, R.string.anniversary_icon),
    Anniversary09("LauncherAnniversary09", R.mipmap.ic_wf_anniversary_09, R.string.anniversary_icon),
    Anniversary10("LauncherAnniversary10", R.mipmap.ic_wf_anniversary_10, R.string.anniversary_icon),
    Anniversary11("LauncherAnniversary11", R.mipmap.ic_wf_anniversary_11, R.string.anniversary_icon),
    Anniversary12("LauncherAnniversary12", R.mipmap.ic_wf_anniversary_12, R.string.anniversary_icon),
    AnniversaryGradient01("LauncherAnniversaryGradient01", R.mipmap.ic_wf_anniversary_gradient_01, R.string.anniversary_icon),
    AnniversaryGradient02("LauncherAnniversaryGradient02", R.mipmap.ic_wf_anniversary_gradient_02, R.string.anniversary_icon),
    AnniversaryGradient03("LauncherAnniversaryGradient03", R.mipmap.ic_wf_anniversary_gradient_03, R.string.anniversary_icon),
    AnniversaryGradient04("LauncherAnniversaryGradient04", R.mipmap.ic_wf_anniversary_gradient_04, R.string.anniversary_icon),
    AnniversaryGradient05("LauncherAnniversaryGradient05", R.mipmap.ic_wf_anniversary_gradient_05, R.string.anniversary_icon),
    AnniversaryGradient06("LauncherAnniversaryGradient06", R.mipmap.ic_wf_anniversary_gradient_06, R.string.anniversary_icon),
    AnniversaryGradient07("LauncherAnniversaryGradient07", R.mipmap.ic_wf_anniversary_gradient_07, R.string.anniversary_icon),
    AnniversaryGradient08("LauncherAnniversaryGradient08", R.mipmap.ic_wf_anniversary_gradient_08, R.string.anniversary_icon),
    AnniversaryGradient09("LauncherAnniversaryGradient09", R.mipmap.ic_wf_anniversary_gradient_09, R.string.anniversary_icon),
    AnniversaryGradient10("LauncherAnniversaryGradient10", R.mipmap.ic_wf_anniversary_gradient_10, R.string.anniversary_icon),
    AnniversaryGradient11("LauncherAnniversaryGradient11", R.mipmap.ic_wf_anniversary_gradient_11, R.string.anniversary_icon),
    AnniversaryGradient12("LauncherAnniversaryGradient12", R.mipmap.ic_wf_anniversary_gradient_12, R.string.anniversary_icon),
    AnniversaryGlass01("LauncherAnniversaryGlass01", R.mipmap.ic_wf_anniversary_glass_01, R.string.anniversary_icon),
    AnniversaryGlass02("LauncherAnniversaryGlass02", R.mipmap.ic_wf_anniversary_glass_02, R.string.anniversary_icon),
    AnniversaryGlass03("LauncherAnniversaryGlass03", R.mipmap.ic_wf_anniversary_glass_03, R.string.anniversary_icon),
    AnniversaryGlass04("LauncherAnniversaryGlass04", R.mipmap.ic_wf_anniversary_glass_04, R.string.anniversary_icon),
    AnniversaryGlass05("LauncherAnniversaryGlass05", R.mipmap.ic_wf_anniversary_glass_05, R.string.anniversary_icon),
    AnniversaryGlass06("LauncherAnniversaryGlass06", R.mipmap.ic_wf_anniversary_glass_06, R.string.anniversary_icon),
    AnniversaryGlass07("LauncherAnniversaryGlass07", R.mipmap.ic_wf_anniversary_glass_07, R.string.anniversary_icon),
    AnniversaryGlass08("LauncherAnniversaryGlass08", R.mipmap.ic_wf_anniversary_glass_08, R.string.anniversary_icon),
    AnniversaryGlass09("LauncherAnniversaryGlass09", R.mipmap.ic_wf_anniversary_glass_09, R.string.anniversary_icon),
    AnniversaryGlass10("LauncherAnniversaryGlass10", R.mipmap.ic_wf_anniversary_glass_10, R.string.anniversary_icon),
    AnniversaryGlass11("LauncherAnniversaryGlass11", R.mipmap.ic_wf_anniversary_glass_11, R.string.anniversary_icon),
    AnniversaryGlass12("LauncherAnniversaryGlass12", R.mipmap.ic_wf_anniversary_glass_12, R.string.anniversary_icon),
    AnniversaryMono01("LauncherAnniversaryMono01", R.mipmap.ic_wf_anniversary_mono_01, R.string.anniversary_icon),
    AnniversaryMono02("LauncherAnniversaryMono02", R.mipmap.ic_wf_anniversary_mono_02, R.string.anniversary_icon),
    AnniversaryMono03("LauncherAnniversaryMono03", R.mipmap.ic_wf_anniversary_mono_03, R.string.anniversary_icon),
    AnniversaryMono04("LauncherAnniversaryMono04", R.mipmap.ic_wf_anniversary_mono_04, R.string.anniversary_icon),
    AnniversaryMono05("LauncherAnniversaryMono05", R.mipmap.ic_wf_anniversary_mono_05, R.string.anniversary_icon),
    AnniversaryMono06("LauncherAnniversaryMono06", R.mipmap.ic_wf_anniversary_mono_06, R.string.anniversary_icon),
    AnniversaryMono07("LauncherAnniversaryMono07", R.mipmap.ic_wf_anniversary_mono_07, R.string.anniversary_icon),
    AnniversaryMono08("LauncherAnniversaryMono08", R.mipmap.ic_wf_anniversary_mono_08, R.string.anniversary_icon),
    AnniversaryMono09("LauncherAnniversaryMono09", R.mipmap.ic_wf_anniversary_mono_09, R.string.anniversary_icon),
    AnniversaryMono10("LauncherAnniversaryMono10", R.mipmap.ic_wf_anniversary_mono_10, R.string.anniversary_icon),
    AnniversaryMono11("LauncherAnniversaryMono11", R.mipmap.ic_wf_anniversary_mono_11, R.string.anniversary_icon),
    AnniversaryMono12("LauncherAnniversaryMono12", R.mipmap.ic_wf_anniversary_mono_12, R.string.anniversary_icon),
    Anniversary13("LauncherAnniversary13", R.mipmap.ic_wf_anniversary_13, R.string.anniversary_icon),
    // Legacy alias retained only so an installed preview can open and restore its chosen icon.
    SeasonRecap("LauncherSeasonRecap", R.mipmap.ic_launcher, R.string.app_icon),
    SeasonChristmas("LauncherSeasonChristmas", R.mipmap.ic_wf_season_christmas, R.string.app_icon),
    SeasonNewYear("LauncherSeasonNewYear", R.mipmap.ic_wf_season_new_year, R.string.app_icon),
    SeasonEaster("LauncherSeasonEaster", R.mipmap.ic_wf_season_easter, R.string.app_icon),
    SeasonHalloween("LauncherSeasonHalloween", R.mipmap.ic_wf_season_halloween, R.string.app_icon);

    internal val isSeasonal: Boolean get() = alias.startsWith("LauncherSeason")
    internal val anniversaryYear: Int? get() =
        alias.takeIf { it.startsWith("LauncherAnniversary") }?.takeLast(2)?.toIntOrNull()
    internal val anniversaryFinish: AppIconGroup? get() = when {
        anniversaryYear == null -> null
        alias.startsWith("LauncherAnniversaryGradient") -> AppIconGroup.GRADIENTS
        alias.startsWith("LauncherAnniversaryGlass") -> AppIconGroup.GLASS
        alias.startsWith("LauncherAnniversaryMono") -> null
        else -> AppIconGroup.STANDARD
    }

    internal fun anniversaryEdition(variant:Int?, year:Int?=null): AppIcon? {
        if(variant==null)return null
        if(this==Default && year==1)return Anniversary13
        if(this==Monochrome)return entries.firstOrNull{it.anniversaryYear==variant && it.alias.startsWith("LauncherAnniversaryMono")}
        val finish=when(group){
            AppIconGroup.GRADIENTS -> AppIconGroup.GRADIENTS
            AppIconGroup.GLASS -> AppIconGroup.GLASS
            AppIconGroup.EXTRAS -> AppIconGroup.GRADIENTS
            else -> AppIconGroup.STANDARD
        }
        return entries.firstOrNull{it.anniversaryYear==variant && it.anniversaryFinish==finish}
    }

    internal val group: AppIconGroup
        get() = when (this) {
            Default, Monochrome,
            PaletteRuby, PaletteCobalt, PaletteMint,
            PaletteLavender, PaletteJade, PaletteSapphire,
            PalettePlum, PaletteGraphite, PalettePapaya,
            EncaixeAzulArdosia, EncaixeOlivaSeco, EncaixeBorgonha,
            EncaixePerola -> AppIconGroup.STANDARD
            PaletteAurora, PaletteEmber, PaletteTide, PaletteTwilight,
            PaletteSunset, PaletteLagoon, PaletteMulberry,
            EncaixeFigoEVinho, EncaixePetroleo, EncaixeHorizontePolar,
            EncaixeCafeECobre, EncaixeIrisEletrica, EncaixeAmeixaAzul,
            EncaixePeonia, EncaixeMataAtlantica, EncaixeTempestade,
            EncaixeNevoaDeLavanda, EncaixeAreiaFria, EncaixeAtlanticoNoturno -> AppIconGroup.GRADIENTS
            PaletteGlassEmerald, PaletteGlassRose, PaletteGlassGlacier,
            PaletteGlassAmber, PaletteGlassIndigo, LiquidGlass, LiquidGlassDark,
            LiquidGlassClear, LiquidGlassClearDark, SamsungGlass, SamsungGlassDark,
            SamsungGlassClear, SamsungGlassClearDark, PixelGlass, PixelGlassDark,
            PixelGlassClear, PixelGlassClearDark,
            EncaixeVidroChampanhe, EncaixeVidroFume, EncaixeVidroLapisLazuli,
            EncaixeVidroOrquidea -> AppIconGroup.GLASS
            NeonSilver, NeonCyan, NeonViolet, SamsungNeonSilver, SamsungNeonCyan,
            SamsungNeonViolet, PixelNeonSilver, PixelNeonCyan, PixelNeonViolet,
            EncaixePrataEscovada, EncaixeFosforo, EncaixeOuroNoturno,
            EncaixeCeramicaAzul -> AppIconGroup.EXTRAS
            Anniversary01, Anniversary02, Anniversary03, Anniversary04, Anniversary05, Anniversary06, Anniversary07, Anniversary08, Anniversary09, Anniversary10, Anniversary11, Anniversary12, AnniversaryGradient01, AnniversaryGradient02, AnniversaryGradient03, AnniversaryGradient04, AnniversaryGradient05, AnniversaryGradient06, AnniversaryGradient07, AnniversaryGradient08, AnniversaryGradient09, AnniversaryGradient10, AnniversaryGradient11, AnniversaryGradient12, AnniversaryGlass01, AnniversaryGlass02, AnniversaryGlass03, AnniversaryGlass04, AnniversaryGlass05, AnniversaryGlass06, AnniversaryGlass07, AnniversaryGlass08, AnniversaryGlass09, AnniversaryGlass10, AnniversaryGlass11, AnniversaryGlass12, AnniversaryMono01, AnniversaryMono02, AnniversaryMono03, AnniversaryMono04, AnniversaryMono05, AnniversaryMono06, AnniversaryMono07, AnniversaryMono08, AnniversaryMono09, AnniversaryMono10, AnniversaryMono11, AnniversaryMono12, Anniversary13, SeasonRecap, SeasonChristmas, SeasonNewYear, SeasonEaster, SeasonHalloween -> AppIconGroup.ANNIVERSARY
        }

    private fun component(context: Context) =
        app.wavefold.player.compat.LegacyComponentIds.component(context, alias)

    companion object {
        @Suppress("DEPRECATION")
        private fun enabled(context: Context): Set<AppIcon> {
            val launchers = context.packageManager.queryIntentActivities(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(context.packageName),
                0,
            ).mapNotNull { it.activityInfo?.name }.toSet()
            return entries.filterTo(linkedSetOf()) { it.component(context).className in launchers }
        }

        fun current(context: Context): AppIcon =
            runCatching { enabled(context).firstOrNull() }.getOrNull() ?: Default

        internal fun isOnlyActive(context: Context, icon: AppIcon): Boolean =
            runCatching { enabled(context) == setOf(icon) }.getOrDefault(false)

        /** Write only aliases that need changing, atomically on newer Android. */
        fun apply(context: Context, icon: AppIcon) {
            val store = app.wavefold.player.data.profile.MembershipAnniversaryStore
            if (icon.anniversaryYear != null) store.selectAnniversaryIcon(context, icon)
            else store.selectNormalIcon(context, icon)
        }

        internal fun applyTemporary(context: Context, icon: AppIcon): Boolean {
            val pm = context.packageManager
            fun state(enabled: Boolean) = if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            val atomic: ((Map<AppIcon, Boolean>) -> Unit)? =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    { changes ->
                        pm.setComponentEnabledSettings(changes.map { (option, enabled) ->
                            PackageManager.ComponentEnabledSetting(
                                option.component(context), state(enabled), PackageManager.DONT_KILL_APP,
                            )
                        })
                    }
                } else null
            val applied = LauncherAliasTransition.apply(
                desired = icon,
                readEnabled = { enabled(context) },
                setEnabled = { option, enabled ->
                    pm.setComponentEnabledSetting(option.component(context), state(enabled), PackageManager.DONT_KILL_APP)
                },
                atomic = atomic,
            )
            // An interrupted older installation can have no launchable alias.
            // Repair only that state; don't replace a working custom icon.
            if (!applied) runCatching {
                if (enabled(context).isEmpty()) {
                    pm.setComponentEnabledSetting(Default.component(context),
                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
                }
            }
            return applied
        }
    }
}

internal enum class AppIconGroup(val labelRes: Int) {
    STANDARD(R.string.app_icon_group_standard),
    GRADIENTS(R.string.app_icon_group_gradients),
    GLASS(R.string.app_icon_group_glass),
    EXTRAS(R.string.app_icon_group_extras),
    ANNIVERSARY(R.string.anniversary_title),
}

internal val appIconsByGroup = AppIcon.entries.groupBy(AppIcon::group)
