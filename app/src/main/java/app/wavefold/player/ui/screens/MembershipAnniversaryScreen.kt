package app.wavefold.player.ui.screens

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.res.painterResource
import app.wavefold.player.data.profile.PersonalAnniversaryEdition
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.wavefold.player.AppIcon
import app.wavefold.player.R
import app.wavefold.player.data.profile.MembershipAnniversaryStore
import app.wavefold.player.data.profile.AnniversaryProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** No timer while listening to music: reevaluate only at resume, date/time
 * changes, onboarding, or a restored profile preference. */
@Composable
internal fun MembershipAnniversaryObserver(active: Boolean) {
    val context = LocalContext.current.applicationContext
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    DisposableEffect(context, owner, active) {
        if (!active) return@DisposableEffect onDispose {}
        fun refresh() { scope.launch(Dispatchers.IO) { MembershipAnniversaryStore.refresh(context) } }
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) refresh() }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) { refresh() }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        val prefs = MembershipAnniversaryStore.prefs(context)
        val changes = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key in MembershipAnniversaryStore.backupKeys) refresh()
        }
        owner.lifecycle.addObserver(observer)
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        prefs.registerOnSharedPreferenceChangeListener(changes)
        refresh()
        onDispose {
            prefs.unregisterOnSharedPreferenceChangeListener(changes)
            context.unregisterReceiver(receiver)
            owner.lifecycle.removeObserver(observer)
        }
    }
}

/** One short Home-only overlay. Canvas is draw-only, never intercepts taps,
 * and is removed completely when finished or Home is left. */
@Composable
internal fun MembershipAnniversaryConfetti(progress:AnniversaryProgress, homeVisible:Boolean) {
    val context=LocalContext.current.applicationContext
    var activeYear by remember { mutableStateOf<Int?>(null) }
    val motion=remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(homeVisible,progress.pendingYear) {
        val year=progress.pendingYear ?: return@LaunchedEffect
        if(homeVisible && activeYear==null) {
            activeYear=year
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable+Dispatchers.IO) {
                MembershipAnniversaryStore.celebrateHome(context,year)
            }
        }
    }
    LaunchedEffect(homeVisible,activeYear) {
        if(!homeVisible) { activeYear=null;return@LaunchedEffect }
        if(activeYear==null)return@LaunchedEffect
        motion.snapTo(0f)
        motion.animateTo(1f,androidx.compose.animation.core.tween(2300,easing=androidx.compose.animation.core.LinearEasing))
        activeYear=null
    }
    if(!homeVisible || activeYear==null)return
    val edition=progress.reward
    val colors=remember(edition) {
        listOf(edition?.let { Color(it.accent) } ?: Color(0xFFEAA0AD),
            edition?.let { Color(it.secondary) } ?: Color(0xFFFFCF86),
            Color(0xFF78CFC2),Color(0xFFF4BD75),Color(0xFFAAB7EC))
    }
    val pieces=remember(activeYear) {
        val random=kotlin.random.Random(activeYear ?: 1)
        List(32) { FloatArray(5) { random.nextFloat() } }
    }
    Canvas(Modifier.fillMaxSize()) {
        val t=motion.value
        val fade=(1f-((t-.72f)/.28f).coerceIn(0f,1f))*.72f
        for((index,part) in pieces.withIndex()) {
            val local=((t-part[0]*.26f)/.74f).coerceIn(0f,1f)
            if(local<=0f || fade<=0f)continue
            val x=size.width*(.08f+part[1]*.84f)+kotlin.math.sin(local*6.28f+part[2]*6.28f)*12.dp.toPx()
            val y=-18.dp.toPx()+size.height*(.74f+part[3]*.30f)*local
            val w=(2.4f+part[4]*2.5f).dp.toPx()
            val h=w*1.7f
            withTransform({
                rotate(30f+part[2]*250f+local*(60f+part[3]*130f),pivot=Offset(x,y))
            }) {
                drawRoundRect(colors[index%colors.size].copy(alpha=fade),topLeft=Offset(x-w/2,y-h/2),
                    size=Size(w,h),cornerRadius=androidx.compose.ui.geometry.CornerRadius(w*.32f))
            }
        }
    }
}


/** Static generative vector art: the emblem is unchanged, but the gradient,
 * orbit texture and accents encode this profile/year edition. */
@Composable
internal fun PersonalAnniversaryMark(edition:PersonalAnniversaryEdition,modifier:Modifier=Modifier) {
    val accent=Color(edition.accent);val secondary=Color(edition.secondary);val background=Color(edition.background)
    Box(modifier.clip(RoundedCornerShape(30.dp)).background(Brush.linearGradient(listOf(background,accent.copy(alpha=.85f)))),
        contentAlignment=Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val radius=size.minDimension*.39f
            val center=Offset(size.width*.5f,size.height*.5f)
            drawCircle(secondary.copy(alpha=.22f),radius,center,style=Stroke(width=size.minDimension*.012f))
            val sig=edition.signature
            for(i in 0 until 32) {
                val a=(i*Math.PI*2/32)+(sig[i]%8)*.013
                val r=radius*(.87f+(sig[i]%16)/90f)
                val pt=Offset(center.x+kotlin.math.cos(a).toFloat()*r,center.y+kotlin.math.sin(a).toFloat()*r)
                drawCircle(if(sig[i] and 1==0)secondary else Color.White, size.minDimension*(.008f+(sig[i]%5)*.003f),pt)
            }
            for(i in 0..2) {
                val a=sig[4+i]*Math.PI*2/256
                val p=Offset(center.x+kotlin.math.cos(a).toFloat()*radius*.65f,center.y+kotlin.math.sin(a).toFloat()*radius*.65f)
                val l=size.minDimension*(.026f+(sig[10+i]%8)*.003f)
                drawLine(secondary,p.copy(x=p.x-l),p.copy(x=p.x+l),strokeWidth=size.minDimension*.009f)
                drawLine(secondary,p.copy(y=p.y-l),p.copy(y=p.y+l),strokeWidth=size.minDimension*.009f)
            }
        }
        Image(painterResource(R.drawable.ic_launcher_foreground),null,Modifier.fillMaxSize())
    }
}
