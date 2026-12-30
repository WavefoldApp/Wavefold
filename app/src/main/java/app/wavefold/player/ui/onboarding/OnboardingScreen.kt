package app.wavefold.player.ui.onboarding

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.wavefold.player.R
import app.wavefold.player.data.LocalMediaRepository
import app.wavefold.player.data.settings.AppSettings
import app.wavefold.player.ui.screens.LocalProfileMediaEditor

/** A local-only setup: display name, optional media, optional library directory. */
@Composable
fun OnboardingScreen(
    initialName: String,
    onNameChosen: (String) -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var page by rememberSaveable { mutableIntStateOf(PAGE_NAME) }
    var name by rememberSaveable { mutableStateOf(initialName) }
    var savingMedia by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val reducedMotion by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    val back: () -> Unit = {
        if (!savingMedia && page > PAGE_NAME) page -= 1
    }
    BackHandler(enabled = page != PAGE_NAME) { back() }
    Box(modifier.fillMaxSize().background(colors.background).pointerInput(Unit) {
        detectTapGestures { focusManager.clearFocus() }
    }, contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 520.dp).fillMaxSize().systemBarsPadding()
                .imePadding().padding(horizontal = 24.dp),
        ) {
            OnboardingProgress(page + 1, onBack = if (page != PAGE_NAME && !savingMedia) back else null,
                firstPage = page == PAGE_NAME)
            AnimatedContent(
                targetState = page,
                transitionSpec = {
                    fadeIn(tween(if (reducedMotion) 0 else 180))
                        .togetherWith(fadeOut(tween(if (reducedMotion) 0 else 130)))
                },
                label = "onboardingPage",
                modifier = Modifier.weight(1f),
            ) { shown ->
                Column(Modifier.fillMaxSize()) {
                    when (shown) {
                        PAGE_NAME -> NamePage(name, { name = it.take(NAME_LIMIT) }) next@{
                            val chosen = name.trim()
                            if (chosen.isEmpty()) return@next
                            focusManager.clearFocus()
                            onNameChosen(chosen)
                            page = PAGE_PROFILE_MEDIA
                        }
                        PAGE_PROFILE_MEDIA -> ProfileMediaPage(
                            saving = savingMedia,
                            onSavingChanged = { savingMedia = it },
                            onContinue = { if (!savingMedia) page = PAGE_MUSIC_FOLDER },
                        )
                        else -> MusicFolderPage(onContinue = onFinish)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.NamePage(name: String, onNameChange: (String) -> Unit, onNext: () -> Unit) {
    val keyboardUp = WindowInsets.isImeVisible
    Column(
        Modifier.weight(1f).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(12.dp))
        OnboardingHeading(stringResource(R.string.onboarding_welcome_title),
            stringResource(R.string.onboarding_welcome_hint))
        if (!keyboardUp) {
            OnboardingBrandArtwork()
        }
        Spacer(Modifier.height(10.dp))
        OnboardingNameField(name, onNameChange, onNext)
        Text(stringResource(R.string.onboarding_name_footer), color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(12.dp))
    }
    OnboardingAction(stringResource(R.string.onboarding_next), onNext, enabled = name.isNotBlank())
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun ColumnScope.ProfileMediaPage(
    saving: Boolean,
    onSavingChanged: (Boolean) -> Unit,
    onContinue: () -> Unit,
) {
    Column(
        Modifier.weight(1f).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(12.dp))
        OnboardingHeading(stringResource(R.string.onboarding_profile_heading),
            stringResource(R.string.onboarding_profile_media_hint))
        Spacer(Modifier.height(18.dp))
        // The same component and pickers used by Edit Profile, not a duplicate editor.
        LocalProfileMediaEditor(Modifier.fillMaxWidth(), onSavingChanged = onSavingChanged)
    }
    Text(stringResource(R.string.onboarding_optional_step), Modifier.fillMaxWidth().padding(bottom = 12.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodySmall)
    OnboardingAction(stringResource(R.string.onboarding_next), onContinue, enabled = !saving)
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun ColumnScope.MusicFolderPage(onContinue: () -> Unit) {
    val context = LocalContext.current
    val folderUri by AppSettings.localMusicFolderUri.collectAsStateWithLifecycle()
    val folderLabel = remember(folderUri) { LocalMediaRepository.selectedFolderLabel(folderUri) }
    var rejected by rememberSaveable { mutableStateOf(false) }
    val audioPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        // Permission is optional; if declined, the app can still open normally.
        onContinue()
    }
    val proceed: () -> Unit = {
        if (folderLabel != null && !LocalMediaRepository.hasStoragePermission(context)) {
            audioPermission.launch(
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_AUDIO
                else Manifest.permission.READ_EXTERNAL_STORAGE,
            )
        } else {
            onContinue()
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { folder ->
        if (folder != null) {
            // The current library filters Android's music index by a local filesystem folder,
            // not by a generic cloud DocumentsProvider.
            val local = folder.authority == "com.android.externalstorage.documents" &&
                LocalMediaRepository.selectedFolderLabel(folder.toString()) != null
            val recorded = local && runCatching {
                context.contentResolver.takePersistableUriPermission(folder, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }.isSuccess
            rejected = !recorded
            if (recorded) AppSettings.setLocalMusicFolderUri(folder.toString())
        }
    }
    Column(
        Modifier.weight(1f).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Spacer(Modifier.height(12.dp))
        OnboardingHeading(stringResource(R.string.onboarding_library_heading),
            stringResource(R.string.onboarding_music_folder_hint))
        Spacer(Modifier.height(8.dp))
        OnboardingLibraryCard(
            selected = folderLabel,
            onChoose = { picker.launch(null) },
        )
        OnboardingPrivacyCard()
        if (rejected) {
            Text(stringResource(R.string.onboarding_music_folder_unavailable),
                color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
    }
    OnboardingAction(
        stringResource(if (folderLabel != null) R.string.onboarding_profile_done else R.string.onboarding_music_folder_later),
        proceed, primary = folderLabel != null,
    )
    Spacer(Modifier.height(16.dp))
}

private const val PAGE_NAME = 0
private const val PAGE_PROFILE_MEDIA = 1
private const val PAGE_MUSIC_FOLDER = 2
private const val NAME_LIMIT = 40
