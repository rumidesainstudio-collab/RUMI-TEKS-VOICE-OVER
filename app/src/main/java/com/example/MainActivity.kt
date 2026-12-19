package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.ThemeMode
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.screens.TranslateScreen
import com.example.ui.theme.SuaraNusaTheme
import com.example.viewmodel.AppDestination
import com.example.viewmodel.SuaraNusaViewModel

private data class NavTabItem(
    val destination: AppDestination,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val NAV_ITEMS = listOf(
    NavTabItem(AppDestination.STUDIO, R.string.nav_studio, Icons.Rounded.GraphicEq, Icons.Outlined.GraphicEq),
    NavTabItem(AppDestination.TRANSLATE, R.string.nav_translate, Icons.Rounded.Translate, Icons.Outlined.Translate),
    NavTabItem(AppDestination.HISTORY, R.string.nav_history, Icons.Rounded.History, Icons.Outlined.History),
    NavTabItem(AppDestination.SETTINGS, R.string.nav_settings, Icons.Rounded.Tune, Icons.Outlined.Tune)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SuaraNusaApp()
        }
    }
}

@Composable
fun SuaraNusaApp(vm: SuaraNusaViewModel = viewModel()) {
    val preferences by vm.userPreferences.collectAsStateWithLifecycle()
    val destination by vm.currentDestination.collectAsStateWithLifecycle()
    val studioState by vm.studioState.collectAsStateWithLifecycle()
    val translateState by vm.translateState.collectAsStateWithLifecycle()
    val historyState by vm.historyUiState.collectAsStateWithLifecycle()
    val ttsStatus by vm.ttsInitStatus.collectAsStateWithLifecycle()
    val liveSpeech by vm.liveSpeechState.collectAsStateWithLifecycle()
    val playbackState by vm.audioPlaybackState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    val textFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            vm.importTextFromUri(uri)
        }
    }

    LaunchedEffect(Unit) {
        vm.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Back handler returns secondary tabs to Studio
    BackHandler(enabled = destination != AppDestination.STUDIO) {
        vm.navigateTo(AppDestination.STUDIO)
    }

    val darkTheme = when (preferences.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    SuaraNusaTheme(darkTheme = darkTheme) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 4.dp
                        ) {
                            NAV_ITEMS.forEach { item ->
                                val selected = destination == item.destination
                                val label = stringResource(item.labelRes)
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { vm.navigateTo(item.destination) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = label
                                        )
                                    },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("nav_${item.destination.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.windowInsetsPadding(WindowInsets(0, 0, 0, 0))
                        ) {
                            NAV_ITEMS.forEach { item ->
                                val selected = destination == item.destination
                                val label = stringResource(item.labelRes)
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { vm.navigateTo(item.destination) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = label
                                        )
                                    },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("rail_${item.destination.route}")
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        Crossfade(targetState = destination, label = "screen_crossfade") { screen ->
                            when (screen) {
                                AppDestination.STUDIO -> StudioScreen(
                                    studioState = studioState,
                                    preferences = preferences,
                                    ttsStatus = ttsStatus,
                                    liveSpeechState = liveSpeech,
                                    onTextChange = vm::updateStudioText,
                                    onTitleChange = vm::updateStudioTitle,
                                    onSelectLanguage = vm::selectLanguage,
                                    onSelectGender = vm::selectGender,
                                    onSelectVibe = vm::selectVibe,
                                    onSpeedChange = vm::updateSpeed,
                                    onPitchChange = vm::updatePitch,
                                    onResetTuning = vm::resetVoiceTuning,
                                    onToggleOfflineMode = vm::setOfflineMode,
                                    onApplySample = vm::applySamplePrompt,
                                    onSuggestVibe = vm::suggestVibeForCurrentText,
                                    onImportTextFile = {
                                        textFilePicker.launch(arrayOf("text/plain", "text/*"))
                                    },
                                    onToggleSpeak = vm::toggleLiveSpeech,
                                    onExportMp3 = { vm.exportStudioToMp3(alsoCopyToPublicMusic = true) },
                                    onDismissExportBanner = vm::dismissExportBanner,
                                    onPlayRecord = vm::toggleHistoryPlayback,
                                    onShareRecord = vm::shareRecord
                                )

                                AppDestination.TRANSLATE -> TranslateScreen(
                                    translateState = translateState,
                                    onInputChange = vm::updateTranslateInput,
                                    onSelectSource = vm::selectSourceLanguage,
                                    onSelectTarget = vm::selectTargetLanguage,
                                    onSwapLanguages = vm::swapTranslateLanguages,
                                    onTranslate = vm::performTranslation,
                                    onSpeakTranslation = vm::speakTranslationNow,
                                    onSendToStudio = vm::sendTranslationToStudio
                                )

                                AppDestination.HISTORY -> HistoryScreen(
                                    historyState = historyState,
                                    playbackState = playbackState,
                                    onQueryChange = vm::updateHistoryQuery,
                                    onSelectFilter = vm::selectHistoryFilter,
                                    onTogglePlay = vm::toggleHistoryPlayback,
                                    onSeek = vm::seekAudio,
                                    onToggleFavorite = vm::toggleFavorite,
                                    onShare = vm::shareRecord,
                                    onExportToMusic = vm::exportRecordToMusic,
                                    onLoadToStudio = vm::loadRecordIntoStudio,
                                    onDelete = vm::deleteRecord,
                                    onGoToStudio = { vm.navigateTo(AppDestination.STUDIO) }
                                )

                                AppDestination.SETTINGS -> SettingsScreen(
                                    preferences = preferences,
                                    ttsStatus = ttsStatus,
                                    historyCount = historyState.totalCount,
                                    historyStorageBytes = historyState.totalStorageBytes,
                                    installedVoices = vm::getInstalledVoicesSummary,
                                    onToggleOfflineMode = vm::setOfflineMode,
                                    onSelectMp3Quality = vm::setMp3Quality,
                                    onSelectThemeMode = vm::setThemeMode,
                                    onToggleAutoSave = vm::setAutoSaveToHistory,
                                    onOpenSystemTtsSettings = vm::openSystemTtsSettings,
                                    onOpenSupport = vm::openSupport,
                                    onClearAllHistory = vm::clearAllHistory
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
