package app.wavefold.player.ui.screens

import android.content.Context
import android.content.SharedPreferences
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import app.wavefold.player.ui.components.WavefoldFormField
import app.wavefold.player.ui.components.ExplicitContentTitle
import app.wavefold.player.data.settings.AppSettings
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.wavefold.player.ui.components.IosMenuContents
import app.wavefold.player.ui.components.IosMenuRow
import app.wavefold.player.ui.components.IosMenuSeparator
import app.wavefold.player.ui.components.iosMenuPanel
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import coil3.compose.AsyncImage
import app.wavefold.player.R
import app.wavefold.player.data.stats.ReplaySummary
import app.wavefold.player.ui.icons.WavefoldIcons
import app.wavefold.player.ui.icons.SfIcons
import app.wavefold.player.ui.replay.localizedLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.text.NumberFormat
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale
import app.wavefold.player.data.stats.ListeningStats

private const val PREFS = "local_user_profile"
private const val NAME_KEY = "name"
private const val PHOTO_KEY = "photo"
private const val BANNER_KEY = "banner"
private const val MEMBER_SINCE_KEY = "member_since_month"
private const val MAX_PHOTO_BYTES = 16L * 1024 * 1024

private fun Context.profilePreferences(): SharedPreferences =
    getSharedPreferences(PREFS, Context.MODE_PRIVATE)

internal fun setLocalProfileName(context: Context, name: String) {
    context.applicationContext.profilePreferences().edit()
        .putString(NAME_KEY, name.trim().take(50)).apply()
}

/**
 * Persist the oldest defensible local month. Older installations may have
 * listening records but no explicit creation date; an install timestamp can
 * predate the first listen or exist even before any music is imported.
 * Never infer membership from an online account or a device's current date.
 */
private fun Context.localMembershipMonth(): YearMonth? =
    app.wavefold.player.data.profile.MembershipAnniversaryStore.origin(this)?.month

private fun Context.profileImage(key: String): File? =
    profilePreferences().getString(key, null)?.let {
        File(noBackupFilesDir, it).takeIf(File::isFile)
    }

@Composable
internal fun rememberLocalProfileName(): String {
    val context = LocalContext.current.applicationContext
    val prefs = remember(context) { context.profilePreferences() }
    var name by remember(prefs) { mutableStateOf(prefs.getString(NAME_KEY, "").orEmpty()) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == NAME_KEY || key == null) name = prefs.getString(NAME_KEY, "").orEmpty()
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        name = prefs.getString(NAME_KEY, "").orEmpty()
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return name
}

@Composable
internal fun rememberLocalProfilePhoto(): File? = rememberLocalProfileImage(PHOTO_KEY)

@Composable
private fun rememberLocalProfileImage(imageKey: String): File? {
    val context = LocalContext.current.applicationContext
    val prefs = remember(context) { context.profilePreferences() }
    var image by remember(context, imageKey) { mutableStateOf(context.profileImage(imageKey)) }
    DisposableEffect(prefs, imageKey) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == imageKey || key == null) image = context.profileImage(imageKey)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        image = context.profileImage(imageKey)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return image
}

@Composable
internal fun LocalProfileMediaEditor(
    modifier: Modifier = Modifier,
    onSavingChanged: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val avatar = rememberLocalProfilePhoto()
    val banner = rememberLocalProfileImage(BANNER_KEY)
    var saving by remember { mutableStateOf(false) }
    var imageError by rememberSaveable { mutableStateOf(false) }
    val saveImage: (String, Uri?) -> Unit = { key, uri ->
        if (uri != null && !saving) {
            saving = true
            onSavingChanged(true)
            imageError = false
            scope.launch {
                try {
                    withContext(Dispatchers.IO) { context.saveProfileImage(key, uri) }
                } catch (_: IOException) {
                    imageError = true
                } catch (_: SecurityException) {
                    imageError = true
                } finally {
                    saving = false
                    onSavingChanged(false)
                }
            }
        }
    }
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) {
        saveImage(PHOTO_KEY, it)
    }
    val bannerPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) {
        saveImage(BANNER_KEY, it)
    }
    val launchPicker: (() -> Unit) -> Unit = { launch ->
        imageError = false
        try {
            launch()
        } catch (_: android.content.ActivityNotFoundException) {
            imageError = true
        }
    }

    Column(modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(192.dp)) {
            val bannerLabel = stringResource(if (banner == null) R.string.local_profile_add_banner else R.string.local_profile_change_banner)
            Box(
                Modifier.fillMaxWidth().height(148.dp).clip(RoundedCornerShape(22.dp))
                    .background(Brush.horizontalGradient(listOf(colors.surfaceVariant, colors.surfaceContainerHighest)))
                    .clickable(enabled = !saving, onClickLabel = bannerLabel, role = Role.Button) {
                        launchPicker { bannerPicker.launch("image/*") }
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (banner != null) {
                    AsyncImage(banner, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AddPhotoAlternate, null, tint = colors.onSurfaceVariant)
                        Text(bannerLabel, color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            val avatarLabel = stringResource(R.string.local_profile_change_photo)
            // Only the photo is clipped to a circle. The badge sits over its
            // rim as a sibling, inside the same accessible touch target.
            Box(
                Modifier.align(Alignment.BottomStart).padding(start = 16.dp).size(88.dp)
                    .clickable(enabled = !saving, onClickLabel = avatarLabel, role = Role.Button) {
                        launchPicker { avatarPicker.launch("image/*") }
                    },
            ) {
                Box(
                    Modifier.align(Alignment.TopStart).size(82.dp).clip(CircleShape)
                        .background(colors.surfaceVariant)
                        .border(4.dp, colors.surfaceContainer, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (avatar != null) {
                        AsyncImage(avatar, null, Modifier.fillMaxSize().padding(4.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                    } else {
                        Icon(Icons.Rounded.Person, null, Modifier.size(38.dp), tint = colors.onSurfaceVariant)
                    }
                }
                if (avatar == null) {
                    Box(
                        Modifier.align(Alignment.BottomEnd).size(26.dp)
                            .background(colors.inverseSurface, CircleShape)
                            .border(2.dp, colors.surfaceContainer, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.AddPhotoAlternate, null, Modifier.size(14.dp), tint = colors.inverseOnSurface)
                    }
                }
            }
        }
        if (avatar != null || banner != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (avatar != null) {
                    TextButton(enabled = !saving, onClick = {
                        context.profilePreferences().edit().remove(PHOTO_KEY).apply()
                        avatar.delete()
                    }) { Text(stringResource(R.string.local_profile_remove_photo)) }
                }
                if (banner != null) {
                    TextButton(enabled = !saving, onClick = {
                        context.profilePreferences().edit().remove(BANNER_KEY).apply()
                        banner.delete()
                    }) { Text(stringResource(R.string.local_profile_remove_banner)) }
                }
            }
        }
        if (saving) LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 8.dp))
        if (imageError) {
            Text(stringResource(R.string.local_profile_photo_error), color = colors.error, modifier = Modifier.padding(12.dp))
        }
    }
}

@Composable
internal fun LocalUserProfileScreen(
    contentPadding: PaddingValues,
    summary: ReplaySummary?,
    onOpenStatistics: () -> Unit,
    onOpenMembershipBadges: () -> Unit,
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val anniversary by app.wavefold.player.data.profile.MembershipAnniversaryStore.progress.collectAsStateWithLifecycle()
    val memberBadge by app.wavefold.player.data.profile.MembershipAnniversaryStore.badge.collectAsStateWithLifecycle()
    val prefs = remember(appContext) { appContext.profilePreferences() }
    val colors = MaterialTheme.colorScheme
    var name by remember(prefs) { mutableStateOf(prefs.getString(NAME_KEY, "").orEmpty()) }
    var bio by remember(prefs){mutableStateOf(prefs.getString("bio","").orEmpty())}
    var bioDraft by rememberSaveable{mutableStateOf("")}
    var editing by rememberSaveable { mutableStateOf(false) }
    var draft by rememberSaveable { mutableStateOf("") }
    var savingMedia by remember { mutableStateOf(false) }
    val avatar = rememberLocalProfilePhoto()
    val banner = rememberLocalProfileImage(BANNER_KEY)
    val scope = rememberCoroutineScope()
    var memberSince by remember(prefs) { mutableStateOf<YearMonth?>(null) }
    LaunchedEffect(prefs) {
        memberSince = withContext(Dispatchers.IO) { appContext.localMembershipMonth() }
    }
    var bannerMenuOpen by remember { mutableStateOf(false) }
    var savingBanner by remember { mutableStateOf(false) }
    var bannerError by rememberSaveable { mutableStateOf(false) }
    val bannerPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && !savingBanner) {
            savingBanner = true
            bannerError = false
            scope.launch {
                try {
                    withContext(Dispatchers.IO) { appContext.saveProfileImage(BANNER_KEY, uri) }
                } catch (_: IOException) {
                    bannerError = true
                } catch (_: SecurityException) {
                    bannerError = true
                } finally {
                    savingBanner = false
                }
            }
        }
    }
    val chooseBanner: () -> Unit = {
        bannerMenuOpen = false
        bannerError = false
        try {
            bannerPicker.launch("image/*")
        } catch (_: android.content.ActivityNotFoundException) {
            bannerError = true
        }
    }
    var recents by remember { mutableStateOf<List<app.wavefold.player.data.model.Song>>(emptyList()) }
    val hideExplicit by AppSettings.hideExplicitContent.collectAsStateWithLifecycle()
    val advisoryRevision by app.wavefold.player.data.LocalTrackCreditRepository.updates.collectAsStateWithLifecycle()
    LaunchedEffect(summary?.totalPlays, hideExplicit, advisoryRevision) {
        val library=app.wavefold.player.data.LocalMediaRepository.getLocalMusic(appContext).filter { !hideExplicit || it.isExplicit != true }.associateBy{it.videoId}
        val scores=app.wavefold.player.data.stats.ListeningStats.localHomeScores(library.keys)
        recents=scores.filter{it.last>0}.sortedByDescending{it.last}.take(5).mapNotNull{library[it.id]}
    }

    BackHandler(enabled = editing && !savingMedia) { editing = false }
    val scroll = rememberScrollState()
    Column(
        Modifier.fillMaxSize().verticalScroll(scroll).padding(contentPadding)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = colors.surfaceContainer,
            contentColor = colors.onSurface,
        ) {
            if (editing) {
                Column(
                    Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(stringResource(R.string.local_profile_edit), color = colors.onSurface, style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold)
                    LocalProfileMediaEditor(onSavingChanged = { savingMedia = it })
                    WavefoldFormField(
                        value = draft,
                        onValueChange = { draft = it.take(50) },
                        label = stringResource(R.string.local_profile_name),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    WavefoldFormField(value=bioDraft,onValueChange={bioDraft=it.take(240)},label=stringResource(R.string.wavefold_bio),minLines=2)
                    FilledTonalButton(
                        modifier = Modifier.align(Alignment.End),
                        enabled = !savingMedia,
                        onClick = {
                            name = draft.trim()
                            bio=bioDraft.trim();prefs.edit().putString("bio",bio).apply()
                            setLocalProfileName(appContext, name)
                            editing = false
                        },
                    ) { Text(stringResource(R.string.local_profile_save)) }
                }
            } else {
                Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                    Box(Modifier.fillMaxWidth().height(200.dp)) {
                        val bannerLabel = stringResource(if (banner == null) R.string.local_profile_add_banner else R.string.local_profile_change_banner)
                        Box(
                            Modifier.fillMaxWidth().height(160.dp)
                                .background(Brush.horizontalGradient(listOf(colors.surfaceVariant, colors.surfaceContainerHighest)))
                                .clickable(enabled = !savingBanner, onClickLabel = bannerLabel, role = Role.Button) {
                                    if (banner == null) chooseBanner() else bannerMenuOpen = true
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (banner != null) {
                                AsyncImage(banner, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            } else {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.AddPhotoAlternate, null, tint = colors.onSurfaceVariant)
                                    Text(bannerLabel, color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                            if (savingBanner) {
                                LinearProgressIndicator(Modifier.align(Alignment.BottomCenter).fillMaxWidth())
                            }
                            if (bannerMenuOpen && banner != null) {
                                Popup(
                                    alignment = Alignment.Center,
                                    onDismissRequest = { bannerMenuOpen = false },
                                    properties = PopupProperties(focusable = true),
                                ) {
                                    Column(Modifier.width(246.dp).iosMenuPanel()) {
                                        IosMenuContents {
                                            IosMenuRow(stringResource(R.string.local_profile_change_banner), Icons.Rounded.AddPhotoAlternate, chooseBanner)
                                            IosMenuSeparator()
                                            IosMenuRow(stringResource(R.string.local_profile_remove_banner), SfIcons.Trash, {
                                                bannerMenuOpen = false
                                                bannerError = false
                                                val current = appContext.profileImage(BANNER_KEY)
                                                if (prefs.edit().remove(BANNER_KEY).commit()) current?.delete()
                                                else bannerError = true
                                            }, labelColor = colors.error, iconTint = colors.error)
                                        }
                                    }
                                }
                            }
                        }
                        Box(
                            Modifier.align(Alignment.BottomStart).padding(start = 16.dp).size(92.dp)
                                .background(colors.surfaceContainer, CircleShape).padding(4.dp)
                                .clip(CircleShape).background(colors.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (avatar != null) AsyncImage(avatar, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            else Icon(Icons.Rounded.Person, null, Modifier.size(32.dp), tint = colors.onSurfaceVariant)
                        }
                    }
                    if (bannerError) {
                        Text(stringResource(R.string.local_profile_photo_error), color = colors.error, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(start = 17.dp, end = 14.dp, top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (name.isNotBlank()) Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                name,
                                color = colors.onSurface,
                                modifier = Modifier.weight(1f, fill = false),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            memberBadge?.let { MembershipBadgeMark(it, onClick = onOpenMembershipBadges) }
                        } else Spacer(Modifier.weight(1f))
                        OutlinedButton(
                            onClick = { draft = name; bioDraft=bio;editing = true },
                            enabled = !savingBanner,
                            border = BorderStroke(1.dp, colors.outlineVariant),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.onSurface),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.Rounded.Edit, null, Modifier.size(16.dp))
                            Text(
                                stringResource(R.string.local_profile_edit),
                                modifier = Modifier.padding(start = 6.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if(bio.isNotBlank())Text(bio,Modifier.padding(horizontal=17.dp,vertical=8.dp),color=colors.onSurfaceVariant)
                    anniversary.reward?.takeIf { anniversary.celebrations }?.let { edition ->
                        Row(Modifier.fillMaxWidth().padding(horizontal=17.dp,vertical=8.dp),
                            horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically) {
                            PersonalAnniversaryMark(edition,Modifier.size(58.dp))
                            Column {
                                Text(stringResource(R.string.anniversary_title),style=MaterialTheme.typography.titleMedium,color=colors.onSurface)
                                Text(stringResource(R.string.anniversary_year,anniversary.dayYear ?: 0),style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)
                            }
                        }
                    }
                    memberSince?.let { month ->
                        val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
                        val monthLabel = remember(month, locale) {
                            val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, "yMMMM")
                            formatMembershipMonth(month, locale, pattern)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 17.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Rounded.DateRange, contentDescription = null,
                                modifier = Modifier.size(18.dp), tint = colors.onSurfaceVariant,
                            )
                            Text(
                                stringResource(R.string.member_since_value, monthLabel),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        if (!editing) {
            Surface(
                modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenStatistics),
                shape = RoundedCornerShape(28.dp),
                color = colors.surfaceContainer,
                contentColor = colors.onSurface,
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(15.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.BarChart, null, tint = colors.onSurfaceVariant)
                        Text(
                            stringResource(R.string.listening_statistics),
                            color = colors.onSurface,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Icon(WavefoldIcons.ChevronRight, null, tint = colors.onSurfaceVariant)
                    }
                    if (summary != null) {
                        Text(summary.localizedLabel(context), color = colors.onSurfaceVariant)
                        val numbers = remember(context) { NumberFormat.getIntegerInstance() }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ProfileStatistic(numbers.format(summary.minutes), stringResource(R.string.local_profile_minutes), Modifier.weight(1f))
                            ProfileStatistic(numbers.format(summary.totalPlays), stringResource(R.string.local_profile_plays), Modifier.weight(1f))
                            ProfileStatistic(numbers.format(summary.distinctArtists), stringResource(R.string.local_profile_artists), Modifier.weight(1f))
                        }
                    } else {
                        Text(stringResource(R.string.local_home_statistics_hint), color = colors.onSurfaceVariant)
                    }
                }
            }
            if (recents.isNotEmpty()) {
                ProfileListeningCard(stringResource(R.string.wavefold_recent), recents) { song ->
                    ProfileListeningRow(
                        artworkUrl = song.thumbnailUrl,
                        title = song.title,
                        subtitle = song.artist,
                        explicit = song.isExplicit == true,
                    )
                }
            }
            summary?.let { stats ->
                val visibleTracks = remember(stats.songs, hideExplicit) {
                    stats.songs.filter { !hideExplicit || it.song.isExplicit != true }
                }
                val numbers = remember(context) { NumberFormat.getIntegerInstance() }
                if (recents.isEmpty() && visibleTracks.isEmpty() && stats.artists.isEmpty() && stats.albums.isEmpty()) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(R.string.history_empty), color = colors.onBackground, style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.auto_empty_recents_subtitle), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (visibleTracks.isNotEmpty()) {
                    ProfileListeningCard(stringResource(R.string.wavefold_top_tracks), visibleTracks.take(5)) { ranked ->
                        ProfileListeningRow(
                            artworkUrl = ranked.song.thumbnailUrl,
                            title = ranked.song.title,
                            subtitle = ranked.song.artist,
                            explicit = ranked.song.isExplicit == true,
                            count = numbers.format(ranked.plays),
                        )
                    }
                }
                if (stats.artists.isNotEmpty()) {
                    ProfileListeningCard(stringResource(R.string.wavefold_top_artists), stats.artists.take(5)) { entry ->
                        ProfileListeningRow(
                            artworkUrl = entry.artworkUrl,
                            title = entry.title,
                            count = numbers.format(entry.plays),
                            artist = true,
                        )
                    }
                }
                if (stats.albums.isNotEmpty()) {
                    ProfileListeningCard(stringResource(R.string.wavefold_top_albums), stats.albums.take(5)) { entry ->
                        ProfileListeningRow(
                            artworkUrl = entry.artworkUrl,
                            title = entry.title,
                            count = numbers.format(entry.plays),
                        )
                    }
                }
            }
        }
    }
}

/** Match the existing profile surfaces, without introducing new theme colors
 * or costly per-row shadows. Each listening category is one floating card. */
@Composable
private fun <T> ProfileListeningCard(
    title: String,
    entries: List<T>,
    row: @Composable (T) -> Unit,
) {
    if (entries.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = colors.surfaceContainer,
        contentColor = colors.onSurface,
        shadowElevation = 1.dp,
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, color = colors.onSurface, style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold)
            entries.forEach { entry -> row(entry) }
        }
    }
}

@Composable
private fun ProfileListeningRow(
    artworkUrl: String?,
    title: String,
    subtitle: String? = null,
    count: String? = null,
    explicit: Boolean = false,
    artist: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val shape: Shape = if (artist) CircleShape else RoundedCornerShape(10.dp)
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(48.dp).clip(shape).background(colors.surfaceVariant),
            contentAlignment = Alignment.Center) {
            if (artworkUrl.isNullOrBlank()) {
                Icon(if (artist) Icons.Rounded.Person else WavefoldIcons.MusicNote,
                    contentDescription = null, tint = colors.onSurfaceVariant)
            } else {
                AsyncImage(artworkUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (subtitle != null) {
                ExplicitContentTitle(title, explicit, MaterialTheme.typography.bodyLarge,
                    colors.onSurface, badgeColor = colors.onSurfaceVariant)
                Text(subtitle, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else {
                Text(title, color = colors.onSurface, style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (count != null) {
            Text(count, color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelLarge,
                maxLines = 1)
        }
    }
}

@Composable
private fun ProfileStatistic(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(value, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
    }
}

private fun Context.saveProfileImage(key: String, uri: Uri) {
    val photo = File.createTempFile("profile-image-", ".img", noBackupFilesDir)
    val source = profileImage(key)
    var saved = false
    try {
        val input = contentResolver.openInputStream(uri) ?: throw IOException("No profile image")
        input.use { stream ->
            photo.outputStream().use { output ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var written = 0L
                while (true) {
                    val count = stream.read(buffer)
                    if (count < 0) break
                    written += count
                    if (written > MAX_PHOTO_BYTES) throw IOException("Profile image too large")
                    output.write(buffer, 0, count)
                }
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(photo.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0 || bounds.outWidth.toLong() * bounds.outHeight > 64_000_000L) {
            throw IOException("Unsupported profile image")
        }
        saved = profilePreferences().edit().putString(key, photo.name).commit()
        if (!saved) throw IOException("Could not save profile image")
        source?.delete()
    } finally {
        if (!saved) photo.delete()
    }
}
