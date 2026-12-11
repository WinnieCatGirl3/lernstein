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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Close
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
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PostAdd
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Tune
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
import com.example.data.BrickType
import com.example.data.ClassRoomWithDetails
import com.example.data.DeckWithBricks
import com.example.data.LearningFocusMode
import com.example.data.StudentTab
import com.example.data.UploadMaterialKind
import com.example.data.UserProfileConfig
import com.example.data.UserRole
import com.example.ui.components.BrickDetailContent
import com.example.ui.components.BrickEditorDialog
import com.example.ui.components.BrickSearchLauncherBar
import com.example.ui.components.BrickStructureView
import com.example.ui.components.ClassManagementView
import com.example.ui.components.RoleProfileSheetContent
import com.example.ui.components.SearchAndFilterView
import com.example.ui.components.StatisticsDashboard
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
    var showAddBrickDialog by rememberSaveable { mutableStateOf(false) }
    var editingBrickId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showAssignClassDialog by rememberSaveable { mutableStateOf(false) }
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
    } else if (uiState.isShowingClassManagement) {
        BackHandler { viewModel.closeClassManagement() }
    } else if (uiState.isShowingStatistics) {
        BackHandler { viewModel.closeStatistics() }
    } else if (uiState.isShowingSearch) {
        BackHandler { viewModel.closeSearch() }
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
                navigationIcon = {
                    if (uiState.isShowingClassManagement) {
                        IconButton(
                            onClick = { viewModel.closeClassManagement() },
                            modifier = Modifier.testTag("close_class_management_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.action_back)
                            )
                        }
                    } else if (uiState.isShowingStatistics) {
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
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = when {
                                uiState.isShowingClassManagement -> stringResource(R.string.teacher_classes_title)
                                uiState.isShowingSearch -> stringResource(R.string.search_screen_title)
                                else -> stringResource(R.string.app_name)
                            },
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
                    if (uiState.activeDeck != null &&
                        !uiState.isShowingAllSubjectsOverview &&
                        !uiState.isShowingStatistics &&
                        !uiState.isShowingSearch &&
                        !uiState.isShowingClassManagement
                    ) {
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
                                text = { Text(stringResource(R.string.role_sheet_title)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (uiState.userProfile.role == UserRole.TEACHER) {
                                            Icons.Rounded.Groups
                                        } else {
                                            Icons.Rounded.School
                                        },
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showBackupMenu = false
                                    viewModel.openRoleSheet()
                                },
                                modifier = Modifier.testTag("menu_open_role_sheet")
                            )
                            if (uiState.userProfile.role == UserRole.TEACHER) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.teacher_classes_title)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Groups,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = {
                                        showBackupMenu = false
                                        viewModel.openClassManagement()
                                    },
                                    modifier = Modifier.testTag("menu_open_class_management")
                                )
                            }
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
            if (!uiState.isAnalyzingSheet &&
                !uiState.isShowingStatistics &&
                !uiState.isShowingSearch &&
                !uiState.isShowingClassManagement
            ) {
                if (uiState.userProfile.role == UserRole.TEACHER) {
                    ExtendedFloatingActionButton(
                        onClick = { viewModel.openClassManagement() },
                        icon = {
                            Icon(
                                imageVector = Icons.Rounded.Groups,
                                contentDescription = null
                            )
                        },
                        text = { Text(stringResource(R.string.teacher_classes_title)) },
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.testTag("teacher_classes_fab")
                    )
                } else {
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
                    if (uiState.isShowingStatistics) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            StatisticsDashboard(
                                allDecks = uiState.allDecks,
                                onSelectSubject = { subject -> viewModel.selectSubject(subject) },
                                onSelectDeck = { deck ->
                                    viewModel.selectDeck(deck.deck.id, deck.deck.subject)
                                },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .widthIn(max = 760.dp)
                            )
                        }
                    } else if (uiState.userProfile.role == UserRole.TEACHER || uiState.isShowingClassManagement) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            ClassManagementView(
                                classRooms = uiState.classRooms,
                                allDecks = uiState.allDecks,
                                onCreateClass = viewModel::createClassRoom,
                                onDeleteClass = viewModel::deleteClassRoom,
                                onAssignDeckToClass = viewModel::assignDeckToClassRoom,
                                onAddStudent = viewModel::addStudentToClass,
                                onUpdateStudentProgress = viewModel::updateStudentProgress,
                                onDeleteStudent = viewModel::deleteStudentFromClass,
                                onOpenDeck = { deckId, subject ->
                                    viewModel.selectDeck(deckId, subject)
                                },
                                onCodeCopied = { code ->
                                    viewModel.notifyMessage(
                                        context.getString(R.string.teacher_code_copied, code)
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .widthIn(max = 760.dp)
                            )
                        }
                    } else {
                        // Student Mode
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
                                if (uiState.isShowingSearch) {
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
                                        },
                                        onBrickClick = { brick -> viewModel.openBrick(brick) },
                                        onStatusCycle = { brick -> viewModel.cycleBrickStatus(brick) },
                                        onHelpClick = { brick ->
                                            viewModel.openBrick(brick)
                                            if (brick.cachedHelpJson.isNullOrBlank()) {
                                                viewModel.generateBrickHelp(brick)
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                } else {
                                    RoleProfileStrip(
                                        profile = uiState.userProfile,
                                        classCount = uiState.classRooms.size,
                                        onOpenRoleSheet = { viewModel.openRoleSheet() },
                                        onOpenClassManagement = { viewModel.openClassManagement() }
                                    )

                                    StudentTabRow(
                                        selectedTab = uiState.studentTab,
                                        onTabSelected = viewModel::setStudentTab
                                    )

                                    if (uiState.studentTab == StudentTab.CLASSES) {
                                        StudentClassesView(
                                            classRooms = uiState.classRooms,
                                            allDecks = uiState.allDecks,
                                            onOpenDeck = { deckId, subject ->
                                                viewModel.selectDeck(deckId, subject)
                                                viewModel.setStudentTab(StudentTab.DECKS)
                                            },
                                            onJoinClassClick = { viewModel.openRoleSheet() },
                                            modifier = Modifier.weight(1f)
                                        )
                                    } else if (activeDeck == null) {
                                        EmptyStudyState(
                                            userProfile = uiState.userProfile,
                                            classCount = uiState.classRooms.size,
                                            onOpenRoleSheet = { viewModel.openRoleSheet() },
                                            onOpenClassManagement = { viewModel.openClassManagement() },
                                            onCameraClick = { launchCamera() },
                                            onGalleryClick = { launchGallery() },
                                            onPdfClick = { launchPdfOrFile() },
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxWidth()
                                        )
                                    } else {
                                        BrickSearchLauncherBar(
                                            onClick = { viewModel.openSearch() }
                                        )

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

                                            val assignedClassName = uiState.classRooms
                                                .firstOrNull { it.classRoom.id == activeDeck.deck.classRoomId }
                                                ?.classRoom
                                                ?.name

                                            // Mastery Progress Header
                                            DeckProgressHeader(
                                                deckWithBricks = activeDeck,
                                                isTeacherMode = uiState.userProfile.role == UserRole.TEACHER,
                                                assignedClassName = assignedClassName,
                                                onEditMetadata = { showEditDeckDialog = true },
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
                                }
                            }

                            // Supporting Pane on Tablet/Foldable Expanded Screens
                            if (isExpandedScreen && uiState.selectedBrick != null) {
                                val selectedBrick = uiState.selectedBrick!!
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
                                        onEditBrickClick = { editingBrickId = selectedBrick.id }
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
                        showCloseButton = true,
                        isTeacherMode = uiState.userProfile.role == UserRole.TEACHER,
                        onEditBrickClick = { editingBrickId = brick.id }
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

    if (uiState.isRoleSheetOpen) {
        val roleSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { viewModel.closeRoleSheet() },
            sheetState = roleSheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            RoleProfileSheetContent(
                profile = uiState.userProfile,
                onSelectRole = viewModel::setUserRole,
                onProfileNameChange = viewModel::updateProfileName,
                onGradeLevelChange = viewModel::updateGradeLevel,
                onSelectFocusMode = viewModel::setLearningFocus,
                onOpenClassManagement = { viewModel.openClassManagement() },
                onJoinClass = { code, name -> viewModel.joinClassByCode(code, name) },
                onClose = { viewModel.closeRoleSheet() }
            )
        }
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
            deckTitle = currentDeck.title,
            currentClassRoomId = currentDeck.classRoomId,
            classRooms = uiState.classRooms,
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
private fun RoleProfileStrip(
    profile: UserProfileConfig,
    classCount: Int,
    onOpenRoleSheet: () -> Unit,
    onOpenClassManagement: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isTeacher = profile.role == UserRole.TEACHER
    val roleLabel = stringResource(
        if (isTeacher) R.string.role_teacher else R.string.role_student
    )
    val focusLabel = stringResource(
        when (profile.focusMode) {
            LearningFocusMode.BALANCED -> R.string.focus_balanced
            LearningFocusMode.EXAM_PREP -> R.string.focus_exam_prep
            LearningFocusMode.STEP_BY_STEP -> R.string.focus_step_by_step
        }
    )
    val displayTitle = profile.profileName.takeIf { it.isNotBlank() }?.let { "$roleLabel · $it" } ?: roleLabel
    val detailParts = buildList {
        if (profile.gradeLevel.isNotBlank()) add(profile.gradeLevel)
        add(focusLabel)
    }.joinToString(" · ")

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            onClick = onOpenRoleSheet,
            shape = RoundedCornerShape(14.dp),
            color = if (isTeacher) {
                MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            },
            border = BorderStroke(
                1.dp,
                if (isTeacher) {
                    MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)
                } else {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                }
            ),
            modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("role_profile_strip")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (isTeacher) Icons.Rounded.Groups else Icons.Rounded.School,
                    contentDescription = stringResource(R.string.role_switch_desc),
                    tint = if (isTeacher) {
                        MaterialTheme.colorScheme.onTertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    },
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayTitle,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = detailParts,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = stringResource(R.string.role_switch_desc),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        if (isTeacher) {
            FilledTonalButton(
                onClick = onOpenClassManagement,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("open_class_management_chip")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Groups,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (classCount > 0) "$classCount" else stringResource(R.string.teacher_assign_to_class),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1
                )
            }
        }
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
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
    isTeacherMode: Boolean,
    assignedClassName: String?,
    onEditMetadata: () -> Unit,
    onStartTopicQuiz: () -> Unit,
    onAddWorksheet: () -> Unit,
    onAddManualBrick: () -> Unit,
    onAssignClassClick: () -> Unit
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
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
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
                        if (isTeacherMode) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.75f),
                                onClick = onAssignClassClick,
                                modifier = Modifier.testTag("deck_assign_class_pill")
                            ) {
                                Text(
                                    text = assignedClassName ?: stringResource(R.string.teacher_unassigned_class),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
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

            if (isTeacherMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onAddManualBrick,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("teacher_add_brick_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.teacher_add_brick),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = onAssignClassClick,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("teacher_assign_class_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Groups,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = assignedClassName ?: stringResource(R.string.teacher_assign_to_class),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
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
    userProfile: UserProfileConfig,
    classCount: Int,
    onOpenRoleSheet: () -> Unit,
    onOpenClassManagement: () -> Unit,
    onCameraClick: () -> Unit,
    onGalleryClick: () -> Unit,
    onPdfClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(bottom = 84.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
    ) {
        RoleProfileStrip(
            profile = userProfile,
            classCount = classCount,
            onOpenRoleSheet = onOpenRoleSheet,
            onOpenClassManagement = onOpenClassManagement,
            modifier = Modifier.widthIn(max = 460.dp)
        )
        if (userProfile.role == UserRole.STUDENT) {
            Button(
                onClick = onOpenRoleSheet,
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("empty_join_class_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.PersonAdd,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.teacher_join_class))
            }
        }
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

@Composable
private fun StudentTabRow(
    selectedTab: StudentTab,
    onTabSelected: (StudentTab) -> Unit
) {
    val options = listOf(
        StudentTab.DECKS to stringResource(R.string.student_tab_decks),
        StudentTab.CLASSES to stringResource(R.string.student_tab_classes)
    )
    SingleChoiceSegmentedButtonRow(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("student_tab_switcher")
    ) {
        options.forEachIndexed { idx, (tab, label) ->
            SegmentedButton(
                selected = selectedTab == tab,
                onClick = { onTabSelected(tab) },
                shape = SegmentedButtonDefaults.itemShape(index = idx, count = options.size),
                label = { Text(label, maxLines = 1) },
                modifier = Modifier.testTag("student_tab_${tab.name.lowercase()}")
            )
        }
    }
}

@Composable
private fun StudentClassesView(
    classRooms: List<ClassRoomWithDetails>,
    allDecks: List<DeckWithBricks>,
    onOpenDeck: (deckId: Long, subject: String) -> Unit,
    onJoinClassClick: () -> Unit,
    modifier: Modifier = Modifier
) {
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
                Button(
                    onClick = onJoinClassClick,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(imageVector = Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.teacher_join_class), maxLines = 1)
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
                        Button(onClick = onJoinClassClick) {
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

                        if (details.decks.isEmpty()) {
                            Text(
                                text = stringResource(R.string.stats_empty_title),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Text(
                                text = "Zugewiesene Themen:",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(details.decks, key = { it.id }) { deck ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                        onClick = { onOpenDeck(deck.id, details.classRoom.subject) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = deck.title,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(16.dp)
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

private fun createTempCameraUri(context: Context): Uri {
    val cameraDir = File(context.cacheDir, "camera").apply { mkdirs() }
    val photoFile = File(cameraDir, "lernzettel_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        photoFile
    )
}
