package com.example

import android.Manifest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.audio.KoreanPronouncer
import com.example.data.local.HangulDatabase
import com.example.data.preferences.UserPreferencesStore
import com.example.data.repository.HangulRepository
import com.example.data.sync.GitHubGistSyncService
import com.example.domain.model.DeckCategory
import com.example.notifications.StudyReminderScheduler
import com.example.ui.HangulViewModel
import com.example.ui.screens.BrushStudioScreen
import com.example.ui.screens.ChartLibraryScreen
import com.example.ui.screens.NumbersPhrasesScreen
import com.example.ui.screens.ReviewSessionScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StudyHomeScreen
import com.example.ui.theme.HangulInkTheme

private enum class AppDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    STUDY("study", "Study", Icons.Filled.School, Icons.Outlined.School),
    BASICS("basics", "Phrases", Icons.Filled.Forum, Icons.Outlined.Forum),
    CHART("chart", "Chart", Icons.Filled.GridView, Icons.Outlined.GridView),
    BRUSH("brush", "Brush", Icons.Filled.Brush, Icons.Outlined.Brush),
    SETTINGS("settings", "Settings", Icons.Filled.Tune, Icons.Outlined.Tune)
}

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Ensure physical volume buttons always adjust Media volume for Korean pronunciation audio
        volumeControlStream = AudioManager.STREAM_MUSIC

        val appCtx = applicationContext
        val db = HangulDatabase.getInstance(appCtx)
        val prefs = UserPreferencesStore(appCtx)
        val syncService = GitHubGistSyncService()
        val repository = HangulRepository(db.hangulDao(), prefs, syncService)
        val reminderScheduler = StudyReminderScheduler(appCtx)

        setContent {
            val viewModel: HangulViewModel = viewModel(
                factory = HangulViewModel.factory(
                    repository = repository,
                    pronouncerProvider = { KoreanPronouncer(appCtx) },
                    reminderScheduler = reminderScheduler
                )
            )
            HangulInkApp(viewModel = viewModel)
        }
    }
}

@Composable
private fun HangulInkApp(viewModel: HangulViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var currentDestination by rememberSaveable { mutableStateOf(AppDestination.STUDY) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    var askedNotificationPermission by rememberSaveable { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Refresh clock/state so Settings permission status updates cleanly
        viewModel.refreshClock()
    }

    val requestNotificationPermissionIfNeeded: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !StudyReminderScheduler.hasNotificationPermission(context)
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Request notification permission politely when the user finishes their first session
    LaunchedEffect(uiState.reviewSession.isComplete, uiState.prefs.srsConfig.studyRemindersEnabled) {
        if (uiState.reviewSession.isComplete &&
            uiState.prefs.srsConfig.studyRemindersEnabled &&
            !askedNotificationPermission &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !StudyReminderScheduler.hasNotificationPermission(context)
        ) {
            askedNotificationPermission = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshAudio()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    HangulInkTheme(themeMode = uiState.prefs.themeMode) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            if (uiState.reviewSession.active) {
                val intervalPreviews = remember(
                    uiState.reviewSession.currentCard?.id,
                    uiState.prefs.srsConfig,
                    uiState.progressMap
                ) {
                    viewModel.previewRatingsForCurrentCard()
                }
                ReviewSessionScreen(
                    session = uiState.reviewSession,
                    intervalPreviews = intervalPreviews,
                    showStrokeByDefault = uiState.prefs.srsConfig.showStrokeOnReveal,
                    studyRemindersEnabled = uiState.prefs.srsConfig.studyRemindersEnabled,
                    nowMillis = uiState.nowMillis,
                    ttsAvailable = uiState.ttsAvailable,
                    ttsAudioNotice = uiState.ttsAudioNotice,
                    onReveal = viewModel::revealCard,
                    onToggleHint = viewModel::toggleHint,
                    onRate = viewModel::rateCurrentCard,
                    onSpeak = viewModel::speak,
                    onRestartPractice = {
                        viewModel.startReviewSession(
                            deck = uiState.reviewSession.deckFilter,
                            category = uiState.reviewSession.categoryFilter,
                            practiceAhead = true
                        )
                    },
                    onExit = viewModel::exitReviewSession
                )
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useNavRail = maxWidth >= 600.dp

                    if (useNavRail) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .windowInsetsPadding(WindowInsets.safeDrawing)
                        ) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                AppDestination.entries.forEach { dest ->
                                    val selected = dest == currentDestination
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { currentDestination = dest },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = dest.label
                                            )
                                        },
                                        label = { Text(dest.label) },
                                        modifier = Modifier.testTag("nav_${dest.route}")
                                    )
                                }
                            }

                            MainTabContent(
                                destination = currentDestination,
                                viewModel = viewModel,
                                onNavigateTo = { currentDestination = it },
                                onRequestNotificationPermission = requestNotificationPermissionIfNeeded,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    } else {
                        Scaffold(
                            containerColor = MaterialTheme.colorScheme.background,
                            contentWindowInsets = WindowInsets.safeDrawing,
                            bottomBar = {
                                NavigationBar(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                ) {
                                    AppDestination.entries.forEach { dest ->
                                        val selected = dest == currentDestination
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = { currentDestination = dest },
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                    contentDescription = dest.label
                                                )
                                            },
                                            label = { Text(dest.label) },
                                            modifier = Modifier.testTag("nav_${dest.route}")
                                        )
                                    }
                                }
                            }
                        ) { innerPadding ->
                            MainTabContent(
                                destination = currentDestination,
                                viewModel = viewModel,
                                onNavigateTo = { currentDestination = it },
                                onRequestNotificationPermission = requestNotificationPermissionIfNeeded,
                                modifier = Modifier.padding(innerPadding)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MainTabContent(
    destination: AppDestination,
    viewModel: HangulViewModel,
    onNavigateTo: (AppDestination) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    when (destination) {
        AppDestination.STUDY -> StudyHomeScreen(
            uiState = uiState,
            onStartReviewAll = { ahead ->
                viewModel.startReviewSession(
                    deck = null,
                    category = DeckCategory.ALPHABET,
                    practiceAhead = ahead
                )
            },
            onStartDeckReview = { deck, ahead ->
                viewModel.startReviewSession(deck = deck, practiceAhead = ahead)
            },
            onOpenSrsSettings = { onNavigateTo(AppDestination.SETTINGS) },
            modifier = modifier
        )
        AppDestination.BASICS -> NumbersPhrasesScreen(
            uiState = uiState,
            onStartQuizAll = { ahead ->
                viewModel.startReviewSession(
                    deck = null,
                    category = DeckCategory.NUMBERS_AND_PHRASES,
                    practiceAhead = ahead
                )
            },
            onStartDeckQuiz = { deck, ahead ->
                viewModel.startReviewSession(deck = deck, practiceAhead = ahead)
            },
            onSpeak = viewModel::speak,
            modifier = modifier
        )
        AppDestination.CHART -> ChartLibraryScreen(
            uiState = uiState,
            onSpeak = viewModel::speak,
            onPracticeInBrush = { cardId ->
                viewModel.selectBrushCard(cardId)
                onNavigateTo(AppDestination.BRUSH)
            },
            modifier = modifier
        )
        AppDestination.BRUSH -> BrushStudioScreen(
            uiState = uiState,
            onSelectCard = viewModel::selectBrushCard,
            onSpeak = viewModel::speak,
            modifier = modifier
        )
        AppDestination.SETTINGS -> SettingsScreen(
            uiState = uiState,
            onSetThemeMode = viewModel::setThemeMode,
            onUpdateSrsConfig = viewModel::updateSrsConfig,
            onRequestNotificationPermission = onRequestNotificationPermission,
            onSelectVoiceProfile = viewModel::selectKoreanVoiceProfile,
            onTestKoreanVoice = viewModel::testKoreanVoice,
            onPushGitHub = viewModel::pushBackupToGitHub,
            onPullGitHub = viewModel::pullBackupFromGitHub,
            onResetProgress = viewModel::resetAllProgress,
            modifier = modifier
        )
    }
}
