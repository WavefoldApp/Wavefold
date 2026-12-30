package app.wavefold.player.ui.screens

import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.wavefold.player.R
import app.wavefold.player.ui.player.PlayerDrawer
import app.wavefold.player.data.profile.MembershipBadge
import dev.chrisbanes.haze.HazeState
import java.util.Locale
import kotlin.math.roundToInt

@Composable
private fun duration(badge: MembershipBadge): String {
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    return remember(badge.age, locale) {
        val parts = buildList {
            if (badge.age.years > 0) add(Measure(badge.age.years, MeasureUnit.YEAR))
            if (badge.age.months > 0) add(Measure(badge.age.months, MeasureUnit.MONTH))
            badge.age.days?.takeIf { it > 0 }?.let { add(Measure(it, MeasureUnit.DAY)) }
            if (isEmpty()) add(Measure(0, if (badge.age.days != null) MeasureUnit.DAY else MeasureUnit.MONTH))
        }
        MeasureFormat.getInstance(locale, MeasureFormat.FormatWidth.WIDE).formatMeasures(*parts.toTypedArray())
    }
}

@Composable
private fun milestoneLabel(count:Int, annual:Boolean):String {
    if (!annual && count == 0) return stringResource(R.string.membership_starter)
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val age = remember(count,annual,locale) {
        MeasureFormat.getInstance(locale, MeasureFormat.FormatWidth.WIDE).format(
            Measure(count, if (annual) MeasureUnit.YEAR else MeasureUnit.MONTH))
    }
    if (!annual) return age
    val names = listOf(R.string.membership_ruby,R.string.membership_topaz,R.string.membership_citrine,
        R.string.membership_emerald,R.string.membership_turquoise,R.string.membership_sapphire,
        R.string.membership_amethyst,R.string.membership_rose_quartz,R.string.membership_opal,R.string.membership_prism)
    val name = if (count in 1..10) stringResource(names[count-1])
        else stringResource(R.string.membership_prism_number,count)
    return "$age · $name"
}

@Composable
internal fun MembershipBadgeMark(badge: MembershipBadge, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val description = duration(badge)
    BadgeGlyph(badge.colors, modifier.size(width=23.dp,height=19.3.dp)
        .clickable(interactionSource=remember { MutableInteractionSource() }, indication=null, role=Role.Button, onClick=onClick)
        .semantics { contentDescription=description })
}

@Composable
private fun BadgeGlyph(palette: List<Long>, modifier: Modifier = Modifier) {
    val mark = remember { PathParser().parsePathString("M 0.475,7.938 C 0.475,3.527 3.626,0.376 8.037,0.376 L 27.824,0.376 C 31.353,0.376 33.748,2.392 34.567,5.417 L 35.134,7.686 Q 35.324,8.568 34.441,8.568 L 26.312,8.568 C 23.728,8.568 21.460,9.513 19.380,11.089 L 11.188,17.895 C 9.676,19.029 8.289,19.281 6.777,19.281 L 5.516,19.281 C 2.366,19.281 0.475,17.391 0.475,14.240 L 0.475,7.938 M 37.025,17.391 L 37.025,23.062 C 37.025,27.473 33.874,30.624 29.463,30.624 L 9.297,30.624 C 6.147,30.624 3.626,28.734 2.996,25.583 L 2.555,23.818 Q 2.303,22.936 3.185,23.251 C 6.777,24.574 10.054,24.133 13.709,21.802 L 22.531,14.240 C 24.106,12.979 25.808,12.349 27.572,12.349 L 31.984,12.349 C 35.134,12.349 37.025,14.240 37.025,17.391").toPath() }
    val colors = remember(palette) { palette.map { Color(it) } }
    Canvas(modifier) {
        scale(size.width / 37f, size.height / 31f, pivot=Offset.Zero) {
            if(colors.size==1) drawPath(mark,color=colors.single())
            else drawPath(mark,brush=Brush.linearGradient(colors,start=Offset.Zero,end=Offset(37f,31f)))
        }
    }
}

@Composable
internal fun MembershipBadgeDrawer(badge: MembershipBadge, hazeState:HazeState, onDismiss:()->Unit) {
    val currentLabel=milestoneLabel(badge.count,badge.annual)
    val nextLabel=milestoneLabel(badge.nextCount,badge.nextAnnual)
    val locale=LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val remaining=remember(badge.daysUntilNext,locale) { MeasureFormat.getInstance(locale,MeasureFormat.FormatWidth.WIDE).format(Measure(badge.daysUntilNext,MeasureUnit.DAY)) }
    val percentage=remember(badge.progress,locale) { java.text.NumberFormat.getPercentInstance(locale).format(badge.progress.toDouble()) }
    PlayerDrawer(hazeState=hazeState,title=stringResource(R.string.membership_badges),onDismiss=onDismiss,maxHeight=620.dp,keepHeaderVisible=true) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha=.07f)).padding(14.dp),
            verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.membership_age),style=MaterialTheme.typography.labelMedium,color=Color.White.copy(alpha=.65f))
            Text(duration(badge),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold,color=Color.White)
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f),horizontalAlignment=Alignment.Start) {
                    BadgeGlyph(badge.colors,Modifier.size(36.dp,30.dp))
                    Spacer(Modifier.height(5.dp))
                    Text(stringResource(R.string.membership_current),color=Color.White.copy(alpha=.65f),style=MaterialTheme.typography.labelSmall)
                    Text(currentLabel,color=Color.White,style=MaterialTheme.typography.bodyMedium,fontWeight=FontWeight.SemiBold)
                }
                Column(Modifier.weight(1f),horizontalAlignment=Alignment.End) {
                    BadgeGlyph(MembershipBadge.palette(badge.nextCount,badge.nextAnnual),Modifier.size(36.dp,30.dp))
                    Spacer(Modifier.height(5.dp))
                    Text(stringResource(R.string.membership_next),color=Color.White.copy(alpha=.65f),style=MaterialTheme.typography.labelSmall)
                    Text(nextLabel,color=Color.White,style=MaterialTheme.typography.bodyMedium,textAlign=TextAlign.End,fontWeight=FontWeight.SemiBold)
                }
            }
            Box(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(99.dp)).background(Color.White.copy(alpha=.13f))) {
                Box(Modifier.fillMaxWidth(badge.progress).fillMaxHeight().clip(RoundedCornerShape(99.dp)).background(Brush.horizontalGradient(
                    listOf(Color(badge.colors.first()), Color(MembershipBadge.palette(badge.nextCount,badge.nextAnnual).last())))))
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                Text(percentage,color=Color.White,style=MaterialTheme.typography.labelMedium)
                Text(stringResource(R.string.membership_remaining,remaining),color=Color.White.copy(alpha=.75f),style=MaterialTheme.typography.labelMedium)
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.membership_milestones),Modifier.fillMaxWidth().padding(horizontal=4.dp),color=Color.White,style=MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        val years=(1..maxOf(10,if(badge.annual) badge.count.coerceAtMost(200)+1 else 10)).toList().let {
            if(badge.annual && badge.count>200) (it+listOf(badge.count,badge.count+1)).distinct() else it
        }
        val milestones=(0..11).map{it to false}+years.map{it to true}
        milestones.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                row.forEach { (count,annual) ->
                    val unlocked=badge.unlocked(count,annual)
                    val current=badge.count==count && badge.annual==annual
                    val label=milestoneLabel(count,annual)
                    val state=stringResource(if(current)R.string.membership_current else if(unlocked) R.string.membership_unlocked else R.string.membership_locked)
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(13.dp)).background(Color.White.copy(alpha=if(current).16f else .05f))
                        .semantics{contentDescription="$label, $state"}.padding(horizontal=5.dp,vertical=10.dp),
                        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(5.dp)) {
                        BadgeGlyph(MembershipBadge.palette(count,annual),Modifier.size(32.dp,27.dp).alpha(if(unlocked)1f else .38f))
                        Text(label,color=Color.White.copy(alpha=if(unlocked)1f else .72f),textAlign=TextAlign.Center,style=MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement=Arrangement.spacedBy(3.dp),verticalAlignment=Alignment.CenterVertically) {
                            Icon(if(unlocked) Icons.Rounded.Check else Icons.Rounded.Lock,null,Modifier.size(12.dp),tint=Color.White.copy(alpha=.63f))
                            Text(state,color=Color.White.copy(alpha=.68f),style=MaterialTheme.typography.labelSmall,textAlign=TextAlign.Center)
                        }
                    }
                }
                repeat(3-row.size){Spacer(Modifier.weight(1f))}
            }
            Spacer(Modifier.height(7.dp))
        }
    }
}
