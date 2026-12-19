package com.example.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PostAdd
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.BuildConfig
import com.example.R
import com.example.update.AppUpdateInfo
import com.example.update.GitHubUpdateChecker
import com.example.data.BrickLayoutMode
import com.example.data.BrickStatus
import com.example.data.CefrLevels
import com.example.data.BrickType
import com.example.data.ClassRoomWithDetails
import com.example.data.DeckWithBricks
import com.example.data.LearningBrickEntity
import com.example.data.LearningFocusMode
import com.example.data.MainNavTab
import com.example.data.TeacherBrickReview
import com.example.data.UploadMaterialKind
import com.example.data.UserProfileConfig
import com.example.data.UserRole
import com.example.ui.components.BrickDetailContent
import com.example.ui.components.BrickEditorDialog
import com.example.ui.components.BrickStructureView
import com.example.ui.components.ClassManagementView
import com.example.ui.components.LanguageCourseSheetContent
import com.example.ui.components.RoleProfileSheetContent
import com.example.ui.components.SearchAndFilterView
import com.example.ui.components.StatisticsDashboard
import com.example.ui.components.TopicQuizSheetContent
import com.example.ui.components.UploadSourceSheetContent
import com.example.ui.components.targetLanguageLabel
import com.example.ui.theme.LocalBrickColors
import com.example.util.LocaleHelper
import kotlinx.coroutines.launch
import java.io.File

@Composable
private fun rememberScopedLernsteinViewModel(userId: String): LernsteinViewModel {
    val app = LocalContext.current.applicationContext as Application
    return viewModel(
        key = userId.ifBlank { null },
        factory = viewModelFactory {
            initializer { LernsteinViewModel(app, userId) }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LernsteinHomeScreen(
    userId: String = "",
    viewModel: LernsteinViewModel = rememberScopedLernsteinViewModel(userId)
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val studyTimerState by viewModel.studyTimerState.collectAsStateWithLifecycle()
    val dailyStudyStats by viewModel.dailyStudyStats.collectAsStateWithLifecycle()
    val notificationSettings by viewModel.notificationSettings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    var showDeleteConfirm by rememberSaveable { mutableStateOf(false) }
    var showEditDeckDialog by rememberSaveable { mutableStateOf(false) }
    var showAddBrickDialog by rememberSaveable { mutableStateOf(false) }
    var editingBrickId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showAssignClassDialog by rememberSaveable { mutableStateOf(false) }
    var showBackupMenu by remember { mutableStateOf(false) }
    var pendingCameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }

    val noCameraMessage = stringResource(R.string.error_no_camera_app)
    var cardTts by remember { mutableStateOf<TextToSpeech?>(null) }

    DisposableEffect(context) {
        var localTts: TextToSpeech? = null
        localTts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                cardTts = localTts
            }
        }
        onDispose {
            localTts?.stop()
            localTts?.shutdown()
            cardTts = null
        }
    }

    fun speakBrickPhrase(brick: LearningBrickEntity, deckTargetLanguage: String?) {
        val phrase = brick.targetPhrase?.takeIf { it.isNotBlank() } ?: brick.title
        val engine = cardTts ?: return
        val locale = if (!deckTargetLanguage.isNullOrBlank()) {
            LocaleHelper.ttsLocaleFor(deckTargetLanguage)
        } else {
            LocaleHelper.ttsLocaleFor(uiState.userProfile.appLanguage)
        }
        engine.stop()
        engine.language = locale
        engine.speak(phrase, TextToSpeech.QUEUE_FLUSH, null, "card_tts_${brick.id}")
    }

    LaunchedEffect(Unit) {
        viewModel.backupEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.exportBackup(uri)
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importBackup(uri)
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (success && uri != null) {
            viewModel.addStagedUris(listOf(uri))
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addStagedUris(uris)
        }
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addStagedUris(uris)
        }
    }

    fun launchCamera() {
        val uri = createTempCameraUri(context)
        pendingCameraUri = uri
        runCatching {
            takePictureLauncher.launch(uri)
        }.onFailure {
            pendingCameraUri = null
            coroutineScope.launch {
                snackbarHostState.showSnackbar(noCameraMessage)
            }
        }
    }

    fun launchGallery() {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    fun launchPdfOrFile() {
        documentPickerLauncher.launch(arrayOf("application/pdf", "image/*"))
    }

    val openUpdateFailedMsg = stringResource(R.string.update_open_failed)
    fun openAppUpdateUrl(info: AppUpdateInfo) {
        val targetUrl = info.preferredOpenUrl
        val launched = if (GitHubUpdateChecker.isTrustedGitHubUrl(targetUrl)) {
            runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }.isSuccess
        } else {
            false
        }
        if (!launched) {
            val fallbackLaunched = if (info.releasePageUrl.isNotBlank() &&
                info.releasePageUrl != targetUrl &&
                GitHubUpdateChecker.isTrustedGitHubUrl(info.releasePageUrl)
            ) {
                runCatching {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(info.releasePageUrl)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                }.isSuccess
            } else {
                false
            }
            if (!fallbackLaunched) {
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(openUpdateFailedMsg)
                }
            }
        }
    }

    val updateLinkCopiedMsg = stringResource(R.string.update_link_copied)
    fun copyAppUpdateLink(info: AppUpdateInfo) {
        val copyTarget = info.apkDownloadUrl?.takeIf { it.isNotBlank() } ?: info.releasePageUrl
        if (GitHubUpdateChecker.isTrustedGitHubUrl(copyTarget)) {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("APK Download URL", copyTarget))
            Toast.makeText(context, updateLinkCopiedMsg, Toast.LENGTH_SHORT).show()
        }
    }

    if (uiState.topicQuizState !is TopicQuizUiState.Closed) {
        BackHandler { viewModel.closeTopicQuiz() }
    } else if (uiState.selectedBrick != null) {
        BackHandler { viewModel.closeBrick() }
    } else if (uiState.isShowingClassManagement) {
        BackHandler { viewModel.closeClassManagement() }
    } else if (uiState.isShowingStatistics) {
        BackHandler { viewModel.closeStatistics() }
    } else if (uiState.isShowingSearch) {
        BackHandler { viewModel.closeSearch() }
    } else if (uiState.isShowingAllSubjectsOverview) {
        BackHandler { viewModel.closeSubjectsOverview() }
    } else if (uiState.mainNavTab != MainNavTab.LEARN) {
        BackHandler { viewModel.setMainNavTab(MainNavTab.LEARN) }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            CenterAlignedTopAppBar(
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    if (uiState.isShowingStatistics) {
                        IconButton(
                            onClick = { viewModel.closeStatistics() },
                            modifier = Modifier.testTag("close_stats_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.action_back)
                            )
                        }
                    } else if (uiState.isShowingSearch) {
                        IconButton(
                            onClick = { viewModel.closeSearch() },
                            modifier = Modifier.testTag("close_search_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.action_back)
                            )
                        }
                    } else if (uiState.mainNavTab != MainNavTab.LEARN) {
                        IconButton(
                            onClick = { viewModel.setMainNavTab(MainNavTab.LEARN) },
                            modifier = Modifier.testTag("back_to_learn_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.action_back)
                            )
                        }
                    } else if (uiState.allDecks.isNotEmpty()) {
                        IconButton(
                            onClick = { viewModel.openStatistics() },
                            modifier = Modifier.testTag("open_stats_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BarChart,
                                contentDescription = stringResource(R.string.action_open_stats)
                            )
                        }
                    }
                },
                title = {
                    Text(
                        text = when {
                            uiState.isShowingStatistics -> stringResource(R.string.stats_title)
                            uiState.isShowingSearch -> stringResource(R.string.search_screen_title)
                            uiState.mainNavTab == MainNavTab.LANGUAGES -> stringResource(R.string.languages_hub_title)
                            uiState.mainNavTab == MainNavTab.CLASSES -> {
                                if (uiState.userProfile.role == UserRole.TEACHER) {
                                    stringResource(R.string.teacher_classes_title)
                                } else {
                                    stringResource(R.string.student_classes_title)
                                }
                            }
                            uiState.mainNavTab == MainNavTab.PROFILE -> stringResource(R.string.nav_profile)
                            else -> stringResource(R.string.app_name)
                        },
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    if (uiState.allDecks.isNotEmpty() &&
                        uiState.mainNavTab == MainNavTab.LEARN &&
                        !uiState.isShowingStatistics &&
                        !uiState.isShowingSearch
                    ) {
                        IconButton(
                            onClick = { viewModel.openSearch() },
                            modifier = Modifier.testTag("top_bar_search_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = stringResource(R.string.search_screen_title)
                            )
                        }
                    }
                    Box {
                        IconButton(
                            onClick = { showBackupMenu = true },
                            modifier = Modifier.testTag("backup_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = stringResource(R.string.action_more_options)
                            )
                        }
                        DropdownMenu(
                            expanded = showBackupMenu,
                            onDismissRequest = { showBackupMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.language_course_title)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Translate,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showBackupMenu = false
                                    viewModel.openLanguageCourseSheet()
                                },
                                modifier = Modifier.testTag("menu_new_language_course")
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_export_backup)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = null
                                    )
                                },
                                enabled = uiState.allDecks.isNotEmpty(),
                                onClick = {
                                    showBackupMenu = false
                                    exportBackupLauncher.launch("lernstein_backup.json")
                                },
                                modifier = Modifier.testTag("menu_export_backup")
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_import_backup)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.FileOpen,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showBackupMenu = false
                                    importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                },
                                modifier = Modifier.testTag("menu_import_backup")
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(
                modifier = Modifier.testTag("main_bottom_nav_bar")
            ) {
                val isOverlayActive = uiState.isShowingStatistics || uiState.isShowingSearch
                if (uiState.userProfile.role == UserRole.LANGUAGE_LEARNER) {
                    NavigationBarItem(
                        selected = !isOverlayActive && uiState.mainNavTab == MainNavTab.LANGUAGES,
                        onClick = { viewModel.setMainNavTab(MainNavTab.LANGUAGES) },
                        icon = {
                            Icon(
                                imageVector = Icons.Rounded.Translate,
                                contentDescription = stringResource(R.string.nav_languages)
                            )
                        },
                        label = { Text(stringResource(R.string.nav_languages)) },
                        modifier = Modifier.testTag("nav_item_languages")
                    )
                } else {
                    NavigationBarItem(
                        selected = !isOverlayActive && uiState.mainNavTab == MainNavTab.CLASSES,
                        onClick = { viewModel.setMainNavTab(MainNavTab.CLASSES) },
                        icon = {
                            Icon(
                                imageVector = Icons.Rounded.Groups,
                                contentDescription = stringResource(R.string.nav_classes)
                            )
                        },
                        label = { Text(stringResource(R.string.nav_classes)) },
                        modifier = Modifier.testTag("nav_item_classes")
                    )
                }
                NavigationBarItem(
                    selected = !isOverlayActive && uiState.mainNavTab == MainNavTab.LEARN,
                    onClick = { viewModel.setMainNavTab(MainNavTab.LEARN) },
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.School,
                            contentDescription = stringResource(R.string.nav_learn)
                        )
                    },
                    label = { Text(stringResource(R.string.nav_learn)) },
                    modifier = Modifier.testTag("nav_item_learn")
                )
                NavigationBarItem(
                    selected = !isOverlayActive && uiState.mainNavTab == MainNavTab.PROFILE,
                    onClick = { viewModel.setMainNavTab(MainNavTab.PROFILE) },
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = stringResource(R.string.nav_profile)
                        )
                    },
                    label = { Text(stringResource(R.string.nav_profile)) },
                    modifier = Modifier.testTag("nav_item_profile")
                )
            }
        },
        floatingActionButton = {
            if ((uiState.mainNavTab == MainNavTab.LEARN ||
                    (uiState.mainNavTab == MainNavTab.CLASSES && uiState.userProfile.role == UserRole.TEACHER)) &&
                !uiState.isAnalyzingSheet &&
                !uiState.isShowingStatistics &&
                !uiState.isShowingSearch
            ) {
                FloatingActionButton(
                    onClick = { viewModel.openUploadSheet() },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("scan_sheet_fab")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddAPhoto,
                        contentDescription = stringResource(R.string.action_scan_sheet)
                    )
                }
            }
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent()
                            viewModel.noteStudyInteraction()
                        }
                    }
                }
        ) {
            val isExpandedScreen = maxWidth >= 840.dp
            val activeDeck = uiState.activeDeck

            Column(modifier = Modifier.fillMaxSize()) {
                val analysisError = uiState.analysisError
                if (!analysisError.isNullOrBlank()) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .testTag("analysis_error_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = analysisError,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(max = 180.dp)
                                    .verticalScroll(rememberScrollState())
                            )
                            IconButton(
                                onClick = { viewModel.dismissAnalysisError() },
                                modifier = Modifier.testTag("dismiss_analysis_error_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.action_close),
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }

                val levelUp = uiState.levelUpState
                if (levelUp != null) {
                    LevelUpBanner(
                        state = levelUp,
                        onOpenDeck = viewModel::openLevelUpDeck,
                        onRetry = viewModel::retryLevelUp,
                        onDismiss = viewModel::dismissLevelUp
                    )
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (uiState.isShowingStatistics) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            StatisticsDashboard(
                                allDecks = uiState.allDecks,
                                dailyStudyStats = dailyStudyStats,
                                studyTimer = studyTimerState,
                                dailyGoalSeconds = notificationSettings.dailyGoalSeconds,
                                onSelectSubject = { subject -> viewModel.selectSubject(subject) },
                                onSelectDeck = { deck ->
                                    viewModel.selectDeck(deck.deck.id, deck.deck.subject)
                                },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .widthIn(max = 760.dp)
                            )
                        }
                    } else if (uiState.isShowingSearch) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            SearchAndFilterView(
                                allDecks = uiState.allDecks,
                                subjects = uiState.subjects,
                                filter = uiState.searchFilter,
                                selectedBrickId = uiState.selectedBrickId,
                                onQueryChange = viewModel::updateSearchQuery,
                                onSubjectFilterSelect = viewModel::setSearchSubjectFilter,
                                onDeckFilterSelect = viewModel::setSearchDeckFilter,
                                onStatusFilterSelect = viewModel::setSearchStatusFilter,
                                onTypeFilterSelect = viewModel::setSearchTypeFilter,
                                onResetFilters = viewModel::resetSearchFilters,
                                onOpenDeck = { deck ->
                                    viewModel.selectDeck(deck.deck.id, deck.deck.subject)
                                    viewModel.closeSearch()
                                    viewModel.setMainNavTab(MainNavTab.LEARN)
                                },
                                onBrickClick = { brick -> viewModel.openBrick(brick) },
                                onStatusCycle = { brick -> viewModel.cycleBrickStatus(brick) },
                                onHelpClick = { brick ->
                                    viewModel.openBrick(brick)
                                    if (brick.cachedHelpJson.isNullOrBlank()) {
                                        viewModel.generateBrickHelp(brick)
                                    }
                                },
                                onSpeakClick = { brick ->
                                    val ownerDeck = uiState.allDecks.firstOrNull { it.deck.id == brick.deckId }?.deck
                                    speakBrickPhrase(brick, ownerDeck?.targetLanguage)
                                },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .widthIn(max = 680.dp)
                            )
                        }
                    } else {
                        when (uiState.mainNavTab) {
                            MainNavTab.LANGUAGES -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 16.dp),
                                    contentAlignment = Alignment.TopCenter
                                ) {
                                    LanguageHubView(
                                        allDecks = uiState.allDecks,
                                        onOpenDeck = { deck ->
                                            viewModel.selectDeck(deck.deck.id, deck.deck.subject)
                                            viewModel.setMainNavTab(MainNavTab.LEARN)
                                        },
                                        onStartLanguageCourse = { langCode ->
                                            viewModel.openLanguageCourseSheet(initialTargetLanguage = langCode)
                                        },
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .widthIn(max = 720.dp)
                                    )
                                }
                            }
                            MainNavTab.CLASSES -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 16.dp),
                                    contentAlignment = Alignment.TopCenter
                                ) {
                                    if (uiState.userProfile.role == UserRole.TEACHER) {
                                        ClassManagementView(
                                             classRooms = uiState.classRooms,
                                             allDecks = uiState.allDecks,
                                            onCreateClass = viewModel::createClassRoom,
                                            onDeleteClass = viewModel::deleteClassRoom,
                                            onAssignDeckToClass = viewModel::assignDeckToClassRoom,
                                            onUploadChecklistForClass = { classRoomId ->
                                                viewModel.openUploadSheet(targetClassRoomId = classRoomId)
                                            },
                                            onAddStudent = viewModel::addStudentToClass,
                                            onUpdateStudentProgress = viewModel::updateStudentProgress,
                                            onDeleteStudent = viewModel::deleteStudentFromClass,
                                            onOpenDeck = { deckId, subject ->
                                                viewModel.selectDeck(deckId, subject)
                                                viewModel.setMainNavTab(MainNavTab.LEARN)
                                            },
                                            onCodeCopied = { code ->
                                                viewModel.notifyMessage(
                                                    context.getString(R.string.teacher_code_copied, code)
                                                )
                                            },
                                            onReviewStudentBrick = { classRoomId, student, deck, brick, approve, feedback ->
                                                viewModel.reviewStudentBrick(
                                                    classRoomId = classRoomId,
                                                    student = student,
                                                    deck = deck,
                                                    brick = brick,
                                                    approve = approve,
                                                    feedback = feedback
                                                )
                                            },
                                            onUpdateStudentDetails = { studentId, progress, note ->
                                                viewModel.updateStudentDetails(studentId, progress, note)
                                            },
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .widthIn(max = 760.dp)
                                        )
                                    } else {
                                        StudentClassesView(
                                             classRooms = uiState.classRooms,
                                             allDecks = uiState.allDecks,
                                            currentUserId = userId,
                                            onOpenDeck = { deckId, subject ->
                                                viewModel.selectDeck(deckId, subject)
                                                viewModel.setMainNavTab(MainNavTab.LEARN)
                                            },
                                            onJoinClass = { code, name ->
                                                viewModel.joinClassByCode(code, name)
                                            },
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .widthIn(max = 680.dp)
                                        )
                                    }
                                }
                            }
                            MainNavTab.PROFILE -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 16.dp),
                                    contentAlignment = Alignment.TopCenter
                                ) {
                                    RoleProfileSheetContent(
                                        profile = uiState.userProfile,
                                        onProfileNameChange = viewModel::updateProfileName,
                                        onGradeLevelChange = viewModel::updateGradeLevel,
                                        onSelectFocusMode = viewModel::setLearningFocus,
                                        onOpenClassManagement = { viewModel.openClassManagement() },
                                        onJoinClass = { code, name -> viewModel.joinClassByCode(code, name) },
                                        keycloakPendingTeacherRole = uiState.keycloakPendingTeacherRole,
                                        updateSettings = uiState.updateSettings,
                                        isCheckingUpdates = uiState.isCheckingUpdates,
                                        updateCheckResult = uiState.updateCheckResult,
                                        onAutoCheckUpdatesChange = viewModel::setAutoCheckUpdates,
                                        onGitHubRepoChange = viewModel::setGitHubRepo,
                                        onCheckUpdatesNow = { repo -> viewModel.checkForUpdates(isManual = true, repoOverride = repo) },
                                        onOpenUpdateUrl = { info -> openAppUpdateUrl(info) },
                                        onExportBackup = { exportBackupLauncher.launch("lernstein_backup.json") },
                                        onImportBackup = { importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                                        canExportBackup = uiState.allDecks.isNotEmpty(),
                                        appLanguage = uiState.userProfile.appLanguage,
                                        onAppLanguageChange = viewModel::updateAppLanguage,
                                        notificationSettings = notificationSettings,
                                        onNotificationsEnabledChange = viewModel::setNotificationsEnabled,
                                        onDailyGoalMinutesChange = viewModel::setDailyGoalMinutes,
                                        onQuotaAlertEnabledChange = viewModel::setQuotaAlertEnabled,
                                        onReminderTimeChange = viewModel::setReminderTime,
                                        onClose = null,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .widthIn(max = 680.dp)
                                    )
                                }
                            }
                            MainNavTab.LEARN -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .widthIn(max = 680.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (activeDeck == null) {
                                            EmptyStudyState(
                                                isLanguageLearnerRole = uiState.userProfile.role == UserRole.LANGUAGE_LEARNER,
                                                onCameraClick = { launchCamera() },
                                                onGalleryClick = { launchGallery() },
                                                onPdfClick = { launchPdfOrFile() },
                                                onStartLanguageCourse = { viewModel.openLanguageCourseSheet() },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxWidth()
                                            )
                                        } else {
                                        // Level 1: Subjects (Fächer)
                                        if (uiState.subjects.isNotEmpty()) {
                                            SubjectSelectorRow(
                                                subjects = uiState.subjects,
                                                selectedSubject = if (uiState.isShowingAllSubjectsOverview) null else uiState.selectedSubject,
                                                isOverviewActive = uiState.isShowingAllSubjectsOverview,
                                                onSelectSubject = viewModel::selectSubject,
                                                onOpenLanguageCourse = { viewModel.openLanguageCourseSheet() }
                                            )
                                        }

                                        if (uiState.isShowingAllSubjectsOverview) {
                                            SubjectsOverviewContent(
                                                subjects = uiState.subjects,
                                                allDecks = uiState.allDecks,
                                                onOpenDeck = { deck ->
                                                    viewModel.selectDeck(deck.deck.id, deck.deck.subject)
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(bottom = 8.dp)
                                            )
                                        } else {
                                            // Level 2: Topics (Themen) inside selected subject
                                            if (uiState.visibleDecks.size > 1) {
                                                LazyRow(
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    contentPadding = PaddingValues(vertical = 2.dp),
                                                    modifier = Modifier.testTag("deck_selector_row")
                                                ) {
                                                    items(uiState.visibleDecks, key = { it.deck.id }) { item ->
                                                        val doneCount = item.bricks.count { it.status == BrickStatus.MASTERED }
                                                        FilterChip(
                                                            selected = item.deck.id == activeDeck.deck.id,
                                                            onClick = { viewModel.selectDeck(item.deck.id) },
                                                            label = {
                                                                Text(
                                                                    text = "${item.deck.title} ($doneCount/${item.bricks.size})",
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                            },
                                                            modifier = Modifier.testTag("deck_chip_${item.deck.id}")
                                                        )
                                                    }
                                                }
                                            }

                                            val assignedClassName = uiState.classRooms
                                                .firstOrNull { it.classRoom.id == activeDeck.deck.classRoomId }
                                                ?.classRoom
                                                ?.name

                                            // Minimalist Mastery Progress Header
                                            DeckProgressHeader(
                                                deckWithBricks = activeDeck,
                                                isTeacherMode = uiState.userProfile.role == UserRole.TEACHER,
                                                assignedClassName = assignedClassName,
                                                onEditMetadata = { showEditDeckDialog = true },
                                                onDeleteDeck = { showDeleteConfirm = true },
                                                onStartTopicQuiz = { viewModel.startTopicQuiz() },
                                                onAddWorksheet = {
                                                    viewModel.openUploadSheet(
                                                        targetDeckId = activeDeck.deck.id,
                                                        initialKind = UploadMaterialKind.WORKSHEET
                                                    )
                                                },
                                                onAddManualBrick = { showAddBrickDialog = true },
                                                onAssignClassClick = { showAssignClassDialog = true }
                                            )

                                            val isLanguageOnlyWorkspace =
                                                uiState.userProfile.role == UserRole.LANGUAGE_LEARNER ||
                                                    activeDeck.deck.isLanguageDeck
                                            val effectiveLayoutMode = if (isLanguageOnlyWorkspace) {
                                                BrickLayoutMode.PATH
                                            } else {
                                                uiState.layoutMode
                                            }

                                            // Layout Mode Switcher: Pfad / Mauer / Turm (only Pfad for language role/decks)
                                            if (!isLanguageOnlyWorkspace) {
                                                LayoutModeSwitcher(
                                                    selectedMode = uiState.layoutMode,
                                                    onModeSelected = viewModel::setLayoutMode
                                                )
                                            }

                                            // Interactive Brick Wall / Tower / Path
                                            BrickStructureView(
                                                bricks = activeDeck.bricks,
                                                layoutMode = effectiveLayoutMode,
                                                selectedBrickId = uiState.selectedBrickId,
                                                onBrickClick = { brick -> viewModel.openBrick(brick) },
                                                onStatusCycle = { brick -> viewModel.cycleBrickStatus(brick) },
                                                onHelpClick = { brick ->
                                                    viewModel.openBrick(brick)
                                                    if (brick.cachedHelpJson.isNullOrBlank()) {
                                                        viewModel.generateBrickHelp(brick)
                                                    }
                                                },
                                                onSpeakClick = { brick ->
                                                    speakBrickPhrase(brick, activeDeck.deck.targetLanguage)
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(bottom = 8.dp)
                                            )
                                        }
                                    }
                                }

                            // Supporting Pane on Tablet/Foldable Expanded Screens
                            if (isExpandedScreen && uiState.selectedBrick != null) {
                                val selectedBrick = uiState.selectedBrick!!
                                Surface(
                                    shape = RoundedCornerShape(24.dp),
                                    tonalElevation = 1.dp,
                                    border = BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)
                                    ),
                                    modifier = Modifier
                                        .weight(0.95f)
                                        .fillMaxHeight()
                                        .padding(bottom = 16.dp)
                                ) {
                                    val brickDeck = uiState.allDecks.firstOrNull { it.deck.id == selectedBrick.deckId }?.deck ?: activeDeck?.deck
                                    BrickDetailContent(
                                        brick = selectedBrick,
                                        helpState = uiState.helpState,
                                        quizState = uiState.quizState,
                                        onStatusSelected = { status ->
                                            viewModel.setBrickStatus(selectedBrick.id, status)
                                        },
                                        onRequestHelp = { force ->
                                            viewModel.generateBrickHelp(selectedBrick, force)
                                        },
                                        onRetryQuiz = {
                                            viewModel.loadBrickQuiz(selectedBrick, forceRefresh = true)
                                        },
                                        onClose = { viewModel.closeBrick() },
                                        showCloseButton = true,
                                        isTeacherMode = uiState.userProfile.role == UserRole.TEACHER,
                                        classRooms = uiState.classRooms,
                                        deckCloudId = brickDeck?.cloudId.orEmpty(),
                                        deckClassRoomId = brickDeck?.classRoomId,
                                        appLanguage = uiState.userProfile.appLanguage,
                                        targetLanguage = brickDeck?.targetLanguage.orEmpty(),
                                        languageLevel = brickDeck?.languageLevel.orEmpty(),
                                        onEditBrickClick = { editingBrickId = selectedBrick.id },
                                        onMarkMasteredFromQuiz = {
                                            viewModel.setBrickStatus(
                                                brickId = selectedBrick.id,
                                                status = BrickStatus.MASTERED,
                                                verifiedByQuiz = true
                                            )
                                            viewModel.closeBrick()
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

            // Full-screen translucent scanning overlay while Gemini analyzes the sheet
            AnimatedVisibility(
                visible = uiState.isAnalyzingSheet,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background.copy(alpha = 0.88f))
                        .testTag("analyzing_overlay"),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                        modifier = Modifier
                            .padding(24.dp)
                            .widthIn(max = 360.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(44.dp),
                                strokeWidth = 4.dp
                            )
                            Text(
                                text = stringResource(R.string.analyzing_title),
                                style = MaterialTheme.typography.titleLarge,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = stringResource(R.string.analyzing_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            // Compact-screen ModalBottomSheet for Brick Detail & "Hilf mir dabei"
            if (!isExpandedScreen && uiState.selectedBrick != null) {
                val brick = uiState.selectedBrick!!
                val detailSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                ModalBottomSheet(
                    onDismissRequest = { viewModel.closeBrick() },
                    sheetState = detailSheetState,
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    val brickDeck = uiState.allDecks.firstOrNull { it.deck.id == brick.deckId }?.deck ?: activeDeck?.deck
                    BrickDetailContent(
                        brick = brick,
                        helpState = uiState.helpState,
                        quizState = uiState.quizState,
                        onStatusSelected = { status ->
                            viewModel.setBrickStatus(brick.id, status)
                        },
                        onRequestHelp = { force ->
                            viewModel.generateBrickHelp(brick, force)
                        },
                        onRetryQuiz = {
                            viewModel.loadBrickQuiz(brick, forceRefresh = true)
                        },
                        onClose = { viewModel.closeBrick() },
                        showCloseButton = true,
                        isTeacherMode = uiState.userProfile.role == UserRole.TEACHER,
                        classRooms = uiState.classRooms,
                        deckCloudId = brickDeck?.cloudId.orEmpty(),
                        deckClassRoomId = brickDeck?.classRoomId,
                        appLanguage = uiState.userProfile.appLanguage,
                        targetLanguage = brickDeck?.targetLanguage.orEmpty(),
                        languageLevel = brickDeck?.languageLevel.orEmpty(),
                        onEditBrickClick = { editingBrickId = brick.id },
                        onMarkMasteredFromQuiz = {
                            viewModel.setBrickStatus(
                                brickId = brick.id,
                                status = BrickStatus.MASTERED,
                                verifiedByQuiz = true
                            )
                            viewModel.closeBrick()
                        }
                    )
                }
            }
        }
    }

    if (uiState.topicQuizState !is TopicQuizUiState.Closed && uiState.activeDeck != null) {
        val topicQuizSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { viewModel.closeTopicQuiz() },
            sheetState = topicQuizSheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            TopicQuizSheetContent(
                deckTitle = uiState.activeDeck!!.deck.title,
                quizState = uiState.topicQuizState,
                onRetry = { viewModel.startTopicQuiz() },
                onStartNewRound = { viewModel.startTopicQuiz() },
                onMarkSolvedBricksMastered = viewModel::markBricksMastered,
                onClose = { viewModel.closeTopicQuiz() }
            )
        }
    }

    if (uiState.isUploadSheetOpen) {
        val uploadSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { viewModel.closeUploadSheet() },
            sheetState = uploadSheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            val targetClassName = uiState.stagedTargetClassRoomId?.let { targetId ->
                uiState.classRooms.firstOrNull { it.classRoom.id == targetId }?.classRoom?.name
            }
            UploadSourceSheetContent(
                stagedItems = uiState.stagedUploads,
                existingSubjects = uiState.subjects.map { it.name },
                selectedSubjectOverride = uiState.stagedSubjectOverride,
                onSelectSubjectOverride = viewModel::setStagedSubjectOverride,
                selectedMaterialKind = uiState.stagedMaterialKind,
                onSelectMaterialKind = viewModel::setStagedMaterialKind,
                existingDecks = uiState.allDecks,
                selectedTargetDeckId = uiState.stagedTargetDeckId,
                onSelectTargetDeckId = viewModel::setStagedTargetDeckId,
                targetClassRoomName = targetClassName,
                onClearTargetClassRoom = { viewModel.setStagedTargetClassRoomId(null) },
                selectedTargetLanguage = uiState.stagedTargetLanguage,
                onSelectTargetLanguage = viewModel::setStagedTargetLanguage,
                selectedTargetLevel = uiState.stagedTargetLevel,
                onSelectTargetLevel = viewModel::setStagedTargetLevel,
                onOpenLanguageCourse = {
                    viewModel.closeUploadSheet()
                    viewModel.openLanguageCourseSheet()
                },
                onCameraClick = { launchCamera() },
                onGalleryClick = { launchGallery() },
                onPdfClick = { launchPdfOrFile() },
                onRemoveItem = viewModel::removeStagedUri,
                onClearAll = viewModel::clearStagedUploads,
                onAnalyzeClick = { viewModel.analyzeStagedUploads() }
            )
        }
    }

    if (uiState.isLanguageCourseSheetOpen) {
        val languageSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { viewModel.closeLanguageCourseSheet() },
            sheetState = languageSheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            LanguageCourseSheetContent(
                onGenerateCourse = { targetLang, level, topicFocus ->
                    viewModel.generateLanguageCourse(
                        targetLanguageCode = targetLang,
                        cefrLevel = level,
                        topic = topicFocus
                    )
                },
                onClose = { viewModel.closeLanguageCourseSheet() },
                initialTargetLanguage = uiState.preselectedCourseLanguage
            )
        }
    }

    if (showEditDeckDialog && uiState.activeDeck != null) {
        val deck = uiState.activeDeck!!.deck
        EditDeckMetadataDialog(
            initialSubject = deck.subject,
            initialTitle = deck.title,
            existingSubjects = uiState.subjects.map { it.name },
            onDismiss = { showEditDeckDialog = false },
            onSave = { newSubject, newTitle ->
                showEditDeckDialog = false
                viewModel.updateActiveDeckMetadata(newSubject, newTitle)
            }
        )
    }

    if (showDeleteConfirm && uiState.activeDeck != null) {
        val deckTitle = uiState.activeDeck!!.deck.title
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.delete_deck_confirm_title)) },
            text = { Text(stringResource(R.string.delete_deck_confirm_message, deckTitle)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        viewModel.deleteActiveDeck()
                    },
                    modifier = Modifier.testTag("confirm_delete_deck_button")
                ) {
                    Text(
                        text = stringResource(R.string.confirm_delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (uiState.isRoleSheetOpen) {
        val roleSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { viewModel.closeRoleSheet() },
            sheetState = roleSheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            RoleProfileSheetContent(
                profile = uiState.userProfile,
                onProfileNameChange = viewModel::updateProfileName,
                onGradeLevelChange = viewModel::updateGradeLevel,
                onSelectFocusMode = viewModel::setLearningFocus,
                onOpenClassManagement = { viewModel.openClassManagement() },
                onJoinClass = { code, name -> viewModel.joinClassByCode(code, name) },
                keycloakPendingTeacherRole = uiState.keycloakPendingTeacherRole,
                updateSettings = uiState.updateSettings,
                isCheckingUpdates = uiState.isCheckingUpdates,
                updateCheckResult = uiState.updateCheckResult,
                onAutoCheckUpdatesChange = viewModel::setAutoCheckUpdates,
                onGitHubRepoChange = viewModel::setGitHubRepo,
                onCheckUpdatesNow = { repo -> viewModel.checkForUpdates(isManual = true, repoOverride = repo) },
                onOpenUpdateUrl = { info -> openAppUpdateUrl(info) },
                onExportBackup = { exportBackupLauncher.launch("lernstein_backup.json") },
                onImportBackup = { importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                canExportBackup = uiState.allDecks.isNotEmpty(),
                appLanguage = uiState.userProfile.appLanguage,
                onAppLanguageChange = viewModel::updateAppLanguage,
                notificationSettings = notificationSettings,
                onNotificationsEnabledChange = viewModel::setNotificationsEnabled,
                onDailyGoalMinutesChange = viewModel::setDailyGoalMinutes,
                onQuotaAlertEnabledChange = viewModel::setQuotaAlertEnabled,
                onReminderTimeChange = viewModel::setReminderTime,
                onClose = { viewModel.closeRoleSheet() }
            )
        }
    }

    uiState.availableAppUpdate?.let { updateInfo ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissUpdateDialog() },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text(stringResource(R.string.update_dialog_title)) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(
                            R.string.update_dialog_version_summary,
                            updateInfo.latestVersion,
                            "v${BuildConfig.VERSION_NAME}"
                        ),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (updateInfo.releaseTitle.isNotBlank() && updateInfo.releaseTitle != updateInfo.latestVersion) {
                        Text(
                            text = updateInfo.releaseTitle,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (updateInfo.releaseNotes.isNotBlank()) {
                        Text(
                            text = updateInfo.releaseNotes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 6,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.update_chrome_download_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { copyAppUpdateLink(updateInfo) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("copy_app_update_link_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.update_copy_link))
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.dismissUpdateDialog()
                        openAppUpdateUrl(updateInfo)
                    },
                    modifier = Modifier.testTag("confirm_app_update_button")
                ) {
                    Text(stringResource(R.string.update_dialog_download))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.dismissUpdateDialog() },
                    modifier = Modifier.testTag("dismiss_app_update_button")
                ) {
                    Text(stringResource(R.string.update_dialog_later))
                }
            },
            modifier = Modifier.testTag("app_update_dialog")
        )
    }

    if (showAddBrickDialog && uiState.activeDeck != null) {
        BrickEditorDialog(
            isEdit = false,
            initialTitle = "",
            initialLearningGoal = "",
            initialDifficulty = 1,
            initialBrickType = BrickType.THEORY,
            initialTaskContext = null,
            onDismiss = { showAddBrickDialog = false },
            onSave = { title, goal, difficulty, brickType, taskContext ->
                showAddBrickDialog = false
                viewModel.addManualBrickToActiveDeck(
                    title = title,
                    learningGoal = goal,
                    difficulty = difficulty,
                    brickType = brickType,
                    taskContext = taskContext
                )
            }
        )
    }

    editingBrickId?.let { targetBrickId ->
        val targetBrick = uiState.allDecks
            .asSequence()
            .flatMap { it.bricks.asSequence() }
            .firstOrNull { it.id == targetBrickId }
        if (targetBrick != null) {
            BrickEditorDialog(
                isEdit = true,
                initialTitle = targetBrick.title,
                initialLearningGoal = targetBrick.learningGoal,
                initialDifficulty = targetBrick.difficulty,
                initialBrickType = targetBrick.brickType,
                initialTaskContext = targetBrick.taskContext,
                onDismiss = { editingBrickId = null },
                onSave = { title, goal, difficulty, brickType, taskContext ->
                    editingBrickId = null
                    viewModel.updateBrickDetails(
                        brickId = targetBrick.id,
                        title = title,
                        learningGoal = goal,
                        difficulty = difficulty,
                        brickType = brickType,
                        taskContext = taskContext
                    )
                }
            )
        } else {
            editingBrickId = null
        }
    }

    if (showAssignClassDialog && uiState.activeDeck != null) {
        val currentDeck = uiState.activeDeck!!.deck
        AssignDeckToClassDialog(
            classRooms = uiState.classRooms,
            deckTitle = currentDeck.title,
            currentClassRoomId = currentDeck.classRoomId,
            onSelectClassRoom = { classRoomId ->
                showAssignClassDialog = false
                viewModel.assignDeckToClassRoom(currentDeck.id, classRoomId)
            },
            onCreateNewClass = {
                showAssignClassDialog = false
                viewModel.openClassManagement()
            },
            onDismiss = { showAssignClassDialog = false }
        )
    }
}



@Composable
private fun AssignDeckToClassDialog(
    deckTitle: String,
    currentClassRoomId: Long?,
    classRooms: List<ClassRoomWithDetails>,
    onSelectClassRoom: (Long?) -> Unit,
    onCreateNewClass: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("$deckTitle – ${stringResource(R.string.teacher_assign_to_class)}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = currentClassRoomId == null,
                    onClick = { onSelectClassRoom(null) },
                    label = { Text(stringResource(R.string.teacher_unassigned_class)) },
                    modifier = Modifier.fillMaxWidth()
                )
                if (classRooms.isEmpty()) {
                    Text(
                        text = stringResource(R.string.teacher_no_classes_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    classRooms.forEach { details ->
                        FilterChip(
                            selected = currentClassRoomId == details.classRoom.id,
                            onClick = { onSelectClassRoom(details.classRoom.id) },
                            label = {
                                Text(
                                    text = "${details.classRoom.name} (${details.classRoom.joinCode})",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onCreateNewClass) {
                Text(stringResource(R.string.teacher_create_class))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        }
    )
}

/**
 * Celebration banner shown once a language course is fully mastered: the next
 * CEFR level is generated in the background while the finished level stays
 * fully intact next to the new course.
 */
@Composable
private fun LevelUpBanner(
    state: LevelUpUiState,
    onOpenDeck: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("level_up_banner")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.tertiary
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Celebration,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiary,
                        modifier = Modifier
                            .padding(8.dp)
                            .size(26.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when (state.phase) {
                            LevelUpUiState.Phase.GENERATING ->
                                stringResource(R.string.level_up_generating_title, courseLevelName(state.toLevel))
                            LevelUpUiState.Phase.READY ->
                                stringResource(R.string.level_up_ready_title, courseLevelName(state.fromLevel))
                            LevelUpUiState.Phase.FAILED ->
                                stringResource(R.string.level_up_failed_title, courseLevelName(state.toLevel))
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    Text(
                        text = when (state.phase) {
                            LevelUpUiState.Phase.GENERATING ->
                                stringResource(R.string.level_up_generating_body, courseLevelName(state.fromLevel))
                            LevelUpUiState.Phase.READY ->
                                stringResource(
                                    R.string.level_up_ready_body,
                                    courseLevelName(state.toLevel),
                                    courseLevelName(state.fromLevel)
                                )
                            LevelUpUiState.Phase.FAILED ->
                                stringResource(R.string.level_up_failed_body, courseLevelName(state.toLevel))
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("level_up_dismiss")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.level_up_dismiss),
                        tint = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }

            when (state.phase) {
                LevelUpUiState.Phase.GENERATING -> LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("level_up_progress"),
                    color = MaterialTheme.colorScheme.tertiary
                )
                LevelUpUiState.Phase.READY -> Button(
                    onClick = onOpenDeck,
                    modifier = Modifier.testTag("level_up_open"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.tertiary,
                        contentColor = MaterialTheme.colorScheme.onTertiary
                    )
                ) {
                    Text(stringResource(R.string.level_up_new_deck))
                }
                LevelUpUiState.Phase.FAILED -> Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onRetry,
                        modifier = Modifier.testTag("level_up_retry"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.tertiary,
                            contentColor = MaterialTheme.colorScheme.onTertiary
                        )
                    ) {
                        Text(stringResource(R.string.action_retry))
                    }
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.level_up_dismiss))
                    }
                }
            }
        }
    }
}

@Composable
private fun SubjectSelectorRow(
    subjects: List<SubjectSummary>,
    selectedSubject: String?,
    isOverviewActive: Boolean,
    onSelectSubject: (String?) -> Unit,
    onOpenLanguageCourse: () -> Unit
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 2.dp),
        modifier = Modifier.testTag("subject_selector_row")
    ) {
        item {
            FilterChip(
                selected = isOverviewActive,
                onClick = { onSelectSubject(null) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Folder,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = { Text(stringResource(R.string.subject_all)) },
                modifier = Modifier.testTag("subject_chip_all")
            )
        }
        items(subjects, key = { it.name }) { subject ->
            FilterChip(
                selected = !isOverviewActive && selectedSubject.equals(subject.name, ignoreCase = true),
                onClick = { onSelectSubject(subject.name) },
                label = {
                    Text(
                        text = "${subject.name} (${subject.topicCount})",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                modifier = Modifier.testTag("subject_chip_${subject.name}")
            )
        }
        item {
            FilterChip(
                selected = false,
                onClick = onOpenLanguageCourse,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Translate,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = { Text(stringResource(R.string.language_course_chip)) },
                modifier = Modifier.testTag("subject_chip_language_course")
            )
        }
    }
}

@Composable
private fun SubjectsOverviewContent(
    subjects: List<SubjectSummary>,
    allDecks: List<DeckWithBricks>,
    onOpenDeck: (DeckWithBricks) -> Unit,
    modifier: Modifier = Modifier
) {
    val brickColors = LocalBrickColors.current
    val defaultGeneralSubject = stringResource(R.string.default_subject_general)

    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .testTag("subjects_overview_list"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = 76.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.subjects_overview_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = stringResource(R.string.subjects_overview_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        items(subjects, key = { it.name }) { subject ->
            val subjectDecks = allDecks.filter {
                it.deck.subject.trim().ifBlank { defaultGeneralSubject }
                    .equals(subject.name, ignoreCase = true)
            }
            val subjectProgress = if (subject.totalBricks > 0) {
                subject.masteredBricks.toFloat() / subject.totalBricks.toFloat()
            } else {
                0f
            }

            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("subject_folder_card_${subject.name}")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier
                                        .padding(8.dp)
                                        .size(20.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = subject.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (subject.topicCount == 1) {
                                        stringResource(R.string.subjects_topic_count_one)
                                    } else {
                                        stringResource(R.string.subjects_topic_count_many, subject.topicCount)
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Text(
                            text = "${subject.masteredBricks}/${subject.totalBricks}",
                            style = MaterialTheme.typography.labelLarge,
                            color = brickColors.masteredAccent
                        )
                    }

                    LinearProgressIndicator(
                        progress = { subjectProgress },
                        color = brickColors.masteredAccent,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(50))
                    )

                    subjectDecks.forEach { deckItem ->
                        val mastered = deckItem.bricks.count { it.status == BrickStatus.MASTERED }
                        val total = deckItem.bricks.size
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            onClick = { onOpenDeck(deckItem) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("overview_topic_${deckItem.deck.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = deckItem.deck.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.progress_bricks_count,
                                            mastered,
                                            total
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditDeckMetadataDialog(
    initialSubject: String,
    initialTitle: String,
    existingSubjects: List<String>,
    onDismiss: () -> Unit,
    onSave: (subject: String, title: String) -> Unit
) {
    var subjectText by rememberSaveable { mutableStateOf(initialSubject) }
    var titleText by rememberSaveable { mutableStateOf(initialTitle) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.edit_deck_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (existingSubjects.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(existingSubjects) { subj ->
                            FilterChip(
                                selected = subjectText.equals(subj, ignoreCase = true),
                                onClick = { subjectText = subj },
                                label = { Text(subj) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = subjectText,
                    onValueChange = { subjectText = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.edit_deck_subject_label)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_deck_subject_input")
                )
                OutlinedTextField(
                    value = titleText,
                    onValueChange = { titleText = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.edit_deck_topic_label)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_deck_title_input")
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(subjectText, titleText) },
                modifier = Modifier.testTag("save_deck_metadata_button")
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeckProgressHeader(
    deckWithBricks: DeckWithBricks,
    isTeacherMode: Boolean,
    assignedClassName: String?,
    onEditMetadata: () -> Unit,
    onDeleteDeck: () -> Unit,
    onStartTopicQuiz: () -> Unit,
    onAddWorksheet: () -> Unit,
    onAddManualBrick: () -> Unit,
    onAssignClassClick: () -> Unit
) {
    val brickColors = LocalBrickColors.current
    val total = deckWithBricks.bricks.size.coerceAtLeast(1)
    val mastered = deckWithBricks.bricks.count { it.status == BrickStatus.MASTERED }
    val progressTarget = mastered.toFloat() / total.toFloat()
    val animatedProgress by animateFloatAsState(
        targetValue = progressTarget,
        animationSpec = tween(durationMillis = 200),
        label = "deckProgress"
    )
    val allDone = mastered == deckWithBricks.bricks.size && deckWithBricks.bricks.isNotEmpty()
    val deck = deckWithBricks.deck

    Surface(
        color = Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("deck_progress_header")
    ) {
        Column(
            modifier = Modifier.padding(top = 2.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    val subjectTagText = if (deck.isLanguageDeck) {
                        buildString {
                            append(deck.targetLanguage.uppercase())
                            if (CefrLevels.stepOf(deck.languageLevel) > 0) {
                                append(" · ")
                                append(courseStepLabel(deck.languageLevel).uppercase())
                            }
                            append(" · ")
                            append(deck.subject.uppercase())
                        }
                    } else {
                        deck.subject.uppercase()
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                        onClick = onEditMetadata
                    ) {
                        Text(
                            text = subjectTagText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                    if (isTeacherMode) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                            onClick = onAssignClassClick,
                            modifier = Modifier.testTag("deck_assign_class_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Groups,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = if (assignedClassName != null) {
                                        stringResource(R.string.teacher_assigned_class_label, assignedClassName)
                                    } else {
                                        stringResource(R.string.teacher_unassigned_class)
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                IconButton(
                    onClick = onEditMetadata,
                    modifier = Modifier.testTag("edit_deck_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = stringResource(R.string.action_edit_deck),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(
                    onClick = onDeleteDeck,
                    modifier = Modifier.testTag("delete_deck_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.action_delete_deck),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }
                if (isTeacherMode) {
                    IconButton(
                        onClick = onAddManualBrick,
                        modifier = Modifier.testTag("teacher_add_brick_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.teacher_add_brick),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = deck.title,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (allDone) {
                        Icon(
                            imageVector = Icons.Rounded.Celebration,
                            contentDescription = null,
                            tint = brickColors.masteredAccent,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Text(
                        text = "$mastered/${deckWithBricks.bricks.size} · ${(progressTarget * 100).toInt()}%",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = if (allDone) brickColors.masteredAccent else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            LinearProgressIndicator(
                progress = { animatedProgress },
                color = brickColors.masteredAccent,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(50))
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = onStartTopicQuiz,
                    enabled = deckWithBricks.bricks.isNotEmpty(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("topic_quiz_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Quiz,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_topic_quiz),
                        style = MaterialTheme.typography.labelMedium,
                        softWrap = false,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = onAddWorksheet,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("add_worksheet_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PostAdd,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_add_worksheet),
                        style = MaterialTheme.typography.labelMedium,
                        softWrap = false,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LayoutModeSwitcher(
    selectedMode: BrickLayoutMode,
    onModeSelected: (BrickLayoutMode) -> Unit
) {
    val options = listOf(
        Triple(BrickLayoutMode.PATH, stringResource(R.string.view_mode_path), Icons.Rounded.Route),
        Triple(BrickLayoutMode.WALL, stringResource(R.string.view_mode_wall), Icons.Rounded.GridView),
        Triple(BrickLayoutMode.TOWER, stringResource(R.string.view_mode_tower), Icons.Rounded.Layers)
    )

    SingleChoiceSegmentedButtonRow(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("layout_mode_switcher")
    ) {
        options.forEachIndexed { idx, (mode, label, icon) ->
            SegmentedButton(
                selected = selectedMode == mode,
                onClick = { onModeSelected(mode) },
                shape = SegmentedButtonDefaults.itemShape(index = idx, count = options.size),
                icon = {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                },
                label = { Text(label, maxLines = 1) },
                modifier = Modifier.testTag("layout_mode_${mode.name.lowercase()}")
            )
        }
    }
}

@Composable
private fun EmptyStudyState(
    isLanguageLearnerRole: Boolean = false,
    onCameraClick: () -> Unit,
    onGalleryClick: () -> Unit,
    onPdfClick: () -> Unit,
    onStartLanguageCourse: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
            modifier = Modifier.widthIn(max = 460.dp)
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_empty_tower_1796992991378),
                    contentDescription = stringResource(R.string.empty_state_image_desc),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp)
                        .clip(RoundedCornerShape(16.dp))
                )

                Text(
                    text = stringResource(
                        if (isLanguageLearnerRole) R.string.empty_state_language_title else R.string.empty_state_title
                    ),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(
                        if (isLanguageLearnerRole) R.string.empty_state_language_subtitle else R.string.empty_state_subtitle
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                if (isLanguageLearnerRole) {
                    Button(
                        onClick = onStartLanguageCourse,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("empty_language_course_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Translate,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.language_course_zero_cta))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onCameraClick,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("empty_camera_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoCamera,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_camera), maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onGalleryClick,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("empty_gallery_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoLibrary,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_gallery), maxLines = 1)
                        }
                    }

                    OutlinedButton(
                        onClick = onPdfClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("empty_pdf_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PictureAsPdf,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.action_pdf))
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onCameraClick,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("empty_camera_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoCamera,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_camera), maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onGalleryClick,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("empty_gallery_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoLibrary,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_gallery), maxLines = 1)
                        }
                    }

                    OutlinedButton(
                        onClick = onPdfClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("empty_pdf_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PictureAsPdf,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.action_pdf))
                    }

                    FilledTonalButton(
                        onClick = onStartLanguageCourse,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("empty_language_course_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Translate,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.language_course_cta))
                    }
                }
            }
        }
    }
}

@Composable
private fun LanguageHubView(
    allDecks: List<DeckWithBricks>,
    onOpenDeck: (DeckWithBricks) -> Unit,
    onStartLanguageCourse: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val brickColors = LocalBrickColors.current
    val languageDecks = remember(allDecks) { allDecks.filter { it.deck.isLanguageDeck } }
    val totalBricks = languageDecks.sumOf { it.bricks.size }
    val masteredBricks = languageDecks.sumOf { deck -> deck.bricks.count { it.status == BrickStatus.MASTERED } }
    val overallProgress = if (totalBricks > 0) masteredBricks.toFloat() / totalBricks.toFloat() else 0f
    val activeLangCodes = remember(languageDecks) {
        languageDecks.mapNotNull { it.deck.targetLanguage.trim().lowercase().takeIf(String::isNotBlank) }.toSet()
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("languages_hub_view"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = 32.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("languages_stats_card")
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.languages_hub_stats_title),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(
                                    R.string.languages_hub_stats_summary,
                                    activeLangCodes.size,
                                    masteredBricks,
                                    totalBricks
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "${(overallProgress * 100).toInt()}%",
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = brickColors.masteredAccent
                        )
                    }
                    LinearProgressIndicator(
                        progress = { overallProgress },
                        color = brickColors.masteredAccent,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(50))
                    )
                    Button(
                        onClick = { onStartLanguageCourse(null) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("languages_hub_new_course_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.language_course_zero_cta))
                    }
                }
            }
        }

        if (languageDecks.isNotEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.languages_hub_active_courses),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            items(languageDecks, key = { it.deck.id }) { deckItem ->
                val doneCount = deckItem.bricks.count { it.status == BrickStatus.MASTERED }
                val totalCount = deckItem.bricks.size.coerceAtLeast(1)
                val deckProgress = doneCount.toFloat() / totalCount.toFloat()

                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
                    onClick = { onOpenDeck(deckItem) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("languages_hub_deck_${deckItem.deck.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = buildString {
                                        append(targetLanguageLabel(deckItem.deck.targetLanguage))
                                        if (CefrLevels.stepOf(deckItem.deck.languageLevel) > 0) {
                                            append(" · ")
                                            append(courseStepLabel(deckItem.deck.languageLevel))
                                        }
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = deckItem.deck.title,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "$doneCount/${deckItem.bricks.size}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = brickColors.masteredAccent
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        LinearProgressIndicator(
                            progress = { deckProgress },
                            color = brickColors.masteredAccent,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(50))
                        )
                    }
                }
            }
        }

        item {
            Text(
                text = stringResource(R.string.languages_hub_discover_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        items(LocaleHelper.supportedTargetLanguages) { code ->
            val coursesCount = languageDecks.count {
                it.deck.targetLanguage.equals(code, ignoreCase = true)
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
                onClick = { onStartLanguageCourse(code) },
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("languages_hub_pick_$code")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = code.uppercase(),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                            )
                        }
                        Column {
                            Text(
                                text = targetLanguageLabel(code),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (coursesCount > 0) {
                                    stringResource(R.string.languages_hub_course_count, coursesCount)
                                } else {
                                    stringResource(R.string.languages_hub_start_from_zero)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.language_course_title),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun StudentClassesView(
                                     classRooms: List<ClassRoomWithDetails>,
    allDecks: List<DeckWithBricks>,
    currentUserId: String = "",
    onOpenDeck: (deckId: Long, subject: String) -> Unit,
    onJoinClass: (code: String, name: String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showJoinDialog by rememberSaveable { mutableStateOf(false) }
    var joinCodeInput by rememberSaveable { mutableStateOf("") }
    var studentNameInput by rememberSaveable { mutableStateOf("") }

    if (showJoinDialog) {
        AlertDialog(
            onDismissRequest = {
                showJoinDialog = false
                joinCodeInput = ""
                studentNameInput = ""
            },
            title = { Text(stringResource(R.string.teacher_join_class_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.student_classes_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = joinCodeInput,
                        onValueChange = { joinCodeInput = it.uppercase() },
                        singleLine = true,
                        label = { Text(stringResource(R.string.teacher_join_class_code_hint)) },
                        placeholder = { Text(stringResource(R.string.student_join_code_placeholder)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("student_join_code_input")
                    )
                    OutlinedTextField(
                        value = studentNameInput,
                        onValueChange = { studentNameInput = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.teacher_student_name_label)) },
                        placeholder = { Text(stringResource(R.string.student_name_placeholder)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("student_name_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val code = joinCodeInput.trim()
                        val name = studentNameInput.trim()
                        if (code.isNotBlank()) {
                            onJoinClass(code, name)
                            showJoinDialog = false
                            joinCodeInput = ""
                            studentNameInput = ""
                        }
                    },
                    enabled = joinCodeInput.isNotBlank(),
                    modifier = Modifier.testTag("student_confirm_join_button")
                ) {
                    Text(stringResource(R.string.action_join))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showJoinDialog = false
                        joinCodeInput = ""
                        studentNameInput = ""
                    }
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("student_classes_view"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = 84.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.student_classes_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.student_classes_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = { showJoinDialog = true },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("student_open_join_dialog_button")
                ) {
                    Icon(imageVector = Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.teacher_join_class),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (classRooms.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.teacher_no_classes_title),
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = { showJoinDialog = true },
                            modifier = Modifier.testTag("student_empty_join_button")
                        ) {
                            Text(stringResource(R.string.teacher_join_class))
                        }
                    }
                }
            }
        } else {
            items(classRooms, key = { it.classRoom.id }) { details ->
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = details.classRoom.subject.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = details.classRoom.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = details.classRoom.joinCode,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        if (details.classRoom.notes.isNotBlank()) {
                            Text(
                                text = details.classRoom.notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        val ownStudentEntry = details.students.firstOrNull {
                            currentUserId.isNotBlank() && it.studentUid == currentUserId
                        } ?: details.students.firstOrNull()
                        if (ownStudentEntry != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = stringResource(
                                            R.string.student_your_progress,
                                            ownStudentEntry.progressPercent
                                        ),
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (ownStudentEntry.note.isNotBlank()) {
                                        Text(
                                            text = stringResource(R.string.student_teacher_note, ownStudentEntry.note),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        if (details.decks.isEmpty()) {
                            Text(
                                text = stringResource(R.string.stats_empty_title),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.student_assigned_topics_header),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val brickColors = LocalBrickColors.current
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                details.decks.forEach { deck ->
                                    val fullDeck = allDecks.firstOrNull { it.deck.id == deck.id }
                                    val bricks = fullDeck?.bricks.orEmpty().sortedBy { it.orderIndex }
                                    val masteredCount = bricks.count { it.status == BrickStatus.MASTERED }
                                    val confirmedCount = bricks.count { it.teacherReview == TeacherBrickReview.CONFIRMED }
                                    val reviewedBricks = bricks.filter { it.teacherReview != TeacherBrickReview.NONE }

                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                                        onClick = { onOpenDeck(deck.id, details.classRoom.subject) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .minimumInteractiveComponentSize()
                                            .testTag("student_class_deck_${deck.id}")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = deck.title,
                                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    if (bricks.isNotEmpty()) {
                                                        Text(
                                                            text = stringResource(
                                                                R.string.student_class_bricks_summary,
                                                                masteredCount,
                                                                bricks.size,
                                                                confirmedCount
                                                            ),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }

                                            if (reviewedBricks.isNotEmpty()) {
                                                @OptIn(ExperimentalLayoutApi::class)
                                                FlowRow(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    reviewedBricks.forEach { rBrick ->
                                                        val isConfirmed = rBrick.teacherReview == TeacherBrickReview.CONFIRMED
                                                        val chipBg = if (isConfirmed) {
                                                            brickColors.masteredFill
                                                        } else {
                                                            MaterialTheme.colorScheme.errorContainer
                                                        }
                                                        val chipFg = if (isConfirmed) {
                                                            brickColors.masteredAccent
                                                        } else {
                                                            MaterialTheme.colorScheme.onErrorContainer
                                                        }
                                                        Surface(
                                                            shape = RoundedCornerShape(8.dp),
                                                            color = chipBg,
                                                            modifier = Modifier.testTag("student_class_brick_review_${rBrick.id}")
                                                        ) {
                                                            Column(
                                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                                            ) {
                                                                Row(
                                                                    verticalAlignment = Alignment.CenterVertically,
                                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                                ) {
                                                                    Icon(
                                                                        imageVector = if (isConfirmed) {
                                                                            Icons.Rounded.Verified
                                                                        } else {
                                                                            Icons.Rounded.Cancel
                                                                        },
                                                                        contentDescription = null,
                                                                        tint = chipFg,
                                                                        modifier = Modifier.size(13.dp)
                                                                    )
                                                                    Text(
                                                                        text = stringResource(
                                                                            if (isConfirmed) {
                                                                                R.string.student_class_brick_confirmed_chip
                                                                            } else {
                                                                                R.string.student_class_brick_rejected_chip
                                                                            },
                                                                            rBrick.title
                                                                        ),
                                                                        style = MaterialTheme.typography.labelSmall,
                                                                        color = chipFg,
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis
                                                                    )
                                                                }
                                                                val feedback = rBrick.teacherFeedback
                                                                if (!feedback.isNullOrBlank()) {
                                                                    Text(
                                                                        text = feedback,
                                                                        style = MaterialTheme.typography.labelSmall,
                                                                        color = chipFg.copy(alpha = 0.85f),
                                                                        maxLines = 2,
                                                                        overflow = TextOverflow.Ellipsis
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun createTempCameraUri(context: Context): Uri {
    val cameraDir = File(context.cacheDir, "camera").apply { mkdirs() }
    val photoFile = File(cameraDir, "lernzettel_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        photoFile
    )
}
