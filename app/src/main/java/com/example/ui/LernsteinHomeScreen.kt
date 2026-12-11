package com.example.ui

import android.content.Context
import android.net.Uri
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PostAdd
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.graphics.Brush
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
import com.example.R
import com.example.data.BrickLayoutMode
import com.example.data.BrickStatus
import com.example.data.DeckWithBricks
import com.example.data.UploadMaterialKind
import com.example.ui.components.BrickDetailContent
import com.example.ui.components.BrickStructureView
import com.example.ui.components.TopicQuizSheetContent
import com.example.ui.components.UploadSourceSheetContent
import com.example.ui.theme.LocalBrickColors
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LernsteinHomeScreen(
    viewModel: LernsteinViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    var showDeleteConfirm by rememberSaveable { mutableStateOf(false) }
    var showEditDeckDialog by rememberSaveable { mutableStateOf(false) }
    var showBackupMenu by remember { mutableStateOf(false) }
    var pendingCameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }

    val noCameraMessage = stringResource(R.string.error_no_camera_app)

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

    if (uiState.topicQuizState !is TopicQuizUiState.Closed) {
        BackHandler { viewModel.closeTopicQuiz() }
    } else if (uiState.selectedBrick != null) {
        BackHandler { viewModel.closeBrick() }
    } else if (uiState.isShowingAllSubjectsOverview) {
        BackHandler { viewModel.closeSubjectsOverview() }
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
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = stringResource(R.string.top_bar_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    if (uiState.activeDeck != null && !uiState.isShowingAllSubjectsOverview) {
                        IconButton(
                            onClick = { showEditDeckDialog = true },
                            modifier = Modifier.testTag("edit_deck_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = stringResource(R.string.action_edit_deck)
                            )
                        }
                        IconButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier.testTag("delete_deck_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(R.string.action_delete_deck)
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
        floatingActionButton = {
            if (!uiState.isAnalyzingSheet) {
                ExtendedFloatingActionButton(
                    onClick = { viewModel.openUploadSheet() },
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.AddAPhoto,
                            contentDescription = null
                        )
                    },
                    text = { Text(stringResource(R.string.action_scan_sheet)) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("scan_sheet_fab")
                )
            }
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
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

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (activeDeck == null) {
                        EmptyStudyState(
                            onCameraClick = { launchCamera() },
                            onGalleryClick = { launchGallery() },
                            onPdfClick = { launchPdfOrFile() },
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 20.dp)
                        )
                    } else {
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
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Level 1: Subjects (Fächer)
                                if (uiState.subjects.isNotEmpty()) {
                                    SubjectSelectorRow(
                                        subjects = uiState.subjects,
                                        selectedSubject = if (uiState.isShowingAllSubjectsOverview) null else uiState.selectedSubject,
                                        isOverviewActive = uiState.isShowingAllSubjectsOverview,
                                        onSelectSubject = viewModel::selectSubject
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
                                            .padding(bottom = 84.dp)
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

                                    // Mastery Progress Header
                                    DeckProgressHeader(
                                        deckWithBricks = activeDeck,
                                        onEditMetadata = { showEditDeckDialog = true },
                                        onStartTopicQuiz = { viewModel.startTopicQuiz() },
                                        onAddWorksheet = {
                                            viewModel.openUploadSheet(
                                                targetDeckId = activeDeck.deck.id,
                                                initialKind = UploadMaterialKind.WORKSHEET
                                            )
                                        }
                                    )

                                    // Layout Mode Switcher: Pfad / Mauer / Turm
                                    LayoutModeSwitcher(
                                        selectedMode = uiState.layoutMode,
                                        onModeSelected = viewModel::setLayoutMode
                                    )

                                    // Interactive Brick Wall / Tower / Path
                                    BrickStructureView(
                                        bricks = activeDeck.bricks,
                                        layoutMode = uiState.layoutMode,
                                        selectedBrickId = uiState.selectedBrickId,
                                        onBrickClick = { brick -> viewModel.openBrick(brick) },
                                        onStatusCycle = { brick -> viewModel.cycleBrickStatus(brick) },
                                        onHelpClick = { brick ->
                                            viewModel.openBrick(brick)
                                            if (brick.cachedHelpJson.isNullOrBlank()) {
                                                viewModel.generateBrickHelp(brick)
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(bottom = 84.dp)
                                    )
                                }
                            }

                            // Supporting Pane on Tablet/Foldable Expanded Screens
                            if (isExpandedScreen && uiState.selectedBrick != null) {
                                Surface(
                                    shape = RoundedCornerShape(24.dp),
                                    tonalElevation = 2.dp,
                                    border = BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                    ),
                                    modifier = Modifier
                                        .weight(0.95f)
                                        .fillMaxHeight()
                                        .padding(bottom = 16.dp)
                                ) {
                                    BrickDetailContent(
                                        brick = uiState.selectedBrick!!,
                                        helpState = uiState.helpState,
                                        quizState = uiState.quizState,
                                        onStatusSelected = { status ->
                                            viewModel.setBrickStatus(uiState.selectedBrick!!.id, status)
                                        },
                                        onRequestHelp = { force ->
                                            viewModel.generateBrickHelp(uiState.selectedBrick!!, force)
                                        },
                                        onRetryQuiz = {
                                            viewModel.loadBrickQuiz(uiState.selectedBrick!!, forceRefresh = true)
                                        },
                                        onClose = { viewModel.closeBrick() },
                                        showCloseButton = true
                                    )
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
                        showCloseButton = true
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
                onCameraClick = { launchCamera() },
                onGalleryClick = { launchGallery() },
                onPdfClick = { launchPdfOrFile() },
                onRemoveItem = viewModel::removeStagedUri,
                onClearAll = viewModel::clearStagedUploads,
                onAnalyzeClick = { viewModel.analyzeStagedUploads() }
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
}

@Composable
private fun SubjectSelectorRow(
    subjects: List<SubjectSummary>,
    selectedSubject: String?,
    isOverviewActive: Boolean,
    onSelectSubject: (String?) -> Unit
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

    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .testTag("subjects_overview_list"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 4.dp)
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
                it.deck.subject.trim().ifBlank { "Allgemein" }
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
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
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

@Composable
private fun DeckProgressHeader(
    deckWithBricks: DeckWithBricks,
    onEditMetadata: () -> Unit,
    onStartTopicQuiz: () -> Unit,
    onAddWorksheet: () -> Unit
) {
    val brickColors = LocalBrickColors.current
    val total = deckWithBricks.bricks.size.coerceAtLeast(1)
    val mastered = deckWithBricks.bricks.count { it.status == BrickStatus.MASTERED }
    val inProgress = deckWithBricks.bricks.count { it.status == BrickStatus.IN_PROGRESS }
    val progressTarget = mastered.toFloat() / total.toFloat()
    val animatedProgress by animateFloatAsState(
        targetValue = progressTarget,
        animationSpec = tween(durationMillis = 450),
        label = "deckProgress"
    )
    val allDone = mastered == deckWithBricks.bricks.size && deckWithBricks.bricks.isNotEmpty()

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (allDone) brickColors.masteredBevel else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("deck_progress_header")
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            MaterialTheme.colorScheme.surface,
                            if (allDone) brickColors.masteredFill.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                        )
                    )
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        onClick = onEditMetadata
                    ) {
                        Text(
                            text = deckWithBricks.deck.subject.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = deckWithBricks.deck.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (allDone) brickColors.masteredFill else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = "${(progressTarget * 100).toInt()}%",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (allDone) brickColors.masteredAccent else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            LinearProgressIndicator(
                progress = { animatedProgress },
                color = brickColors.masteredAccent,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(50))
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(
                        R.string.progress_bricks_count,
                        mastered,
                        deckWithBricks.bricks.size
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (inProgress > 0 && !allDone) {
                    Text(
                        text = "$inProgress ${stringResource(R.string.status_in_progress)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = brickColors.inProgressAccent
                    )
                }
            }

            if (allDone) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Celebration,
                        contentDescription = null,
                        tint = brickColors.masteredAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.progress_complete_banner),
                        style = MaterialTheme.typography.labelMedium,
                        color = brickColors.masteredText
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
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
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                FilledTonalButton(
                    onClick = onAddWorksheet,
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
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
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
    onCameraClick: () -> Unit,
    onGalleryClick: () -> Unit,
    onPdfClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(bottom = 84.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Card(
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
            modifier = Modifier.widthIn(max = 460.dp)
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_empty_tower_1796992991378),
                    contentDescription = stringResource(R.string.empty_state_image_desc),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .clip(RoundedCornerShape(18.dp))
                )

                Text(
                    text = stringResource(R.string.empty_state_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(R.string.empty_state_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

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
