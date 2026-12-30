package app.wavefold.player.ui.theme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.wavefold.player.data.settings.AppSettings
import app.wavefold.player.ui.player.rememberPlayerCoverThemeAccent

@Composable internal fun rememberAppThemeArtworkColors(url: String?): Color? =
    rememberPlayerCoverThemeAccent(url?.takeIf(String::isNotBlank))

internal fun appArtworkScheme(base:ColorScheme,accent:Color,dark:Boolean):ColorScheme {
    val neutral=if(dark)Color.Black else Color.White
    val fg=if(dark)Color.White else Color.Black
    fun surface(n:Float)=lerp(neutral,accent,n)
    fun ink(bg:Color,preferred:Color):Color {
        for(i in 0..10) {
            val c=lerp(preferred,fg,i/10f)
            val a=c.luminance();val b=bg.luminance()
            if((maxOf(a,b)+.05f)/(minOf(a,b)+.05f)>=4.5f)return c
        };return fg
    }
    val bg=surface(if(dark).18f else .10f);val top=surface(if(dark).26f else .17f)
    val card=surface(if(dark).32f else .23f)
    val primary=ink(bg,accent)
    return base.copy(background=bg, onBackground=ink(bg,fg), surface=top, onSurface=ink(top,fg),
        surfaceVariant=card,onSurfaceVariant=ink(card,lerp(fg,accent,.25f)),primary=primary,
        onPrimary=if(primary.luminance()>.179f)Color.Black else Color.White,
        surfaceContainerLowest=bg,surfaceContainerLow=top,surfaceContainer=card,
        surfaceContainerHigh=card,surfaceContainerHighest=surface(if(dark).35f else .27f),
        outline=lerp(fg,accent,.65f),outlineVariant=surface(if(dark).4f else .35f))
}
@Composable internal fun rememberPageArtworkPalette(imageUrl:String?,keyColors:ArtworkKeyColors?=null):ArtworkPalette {
    return rememberArtworkPalette(imageUrl,keyColors=keyColors)
}
