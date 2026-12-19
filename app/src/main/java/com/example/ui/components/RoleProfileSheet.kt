package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Class
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Translate
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.ai.AppCheckProviderSource
import com.example.ai.getAppCheckDiagnostics
import com.example.ai.resetAppCheckDebugToken
import com.example.ai.saveCustomAppCheckDebugToken
import com.example.ai.verifyAppCheckToken
import com.example.auth.detectSchoolDomain
import com.example.auth.hasLinkedGoogleAccount
import com.example.auth.isKeycloakOidcUser
import com.example.auth.linkGoogleAccount
import com.example.auth.normalizeOidcProviderId
import com.example.auth.resolveFirebaseAuthCallbackUrl
import com.example.auth.signOut
import androidx.core.app.NotificationManagerCompat
import com.example.data.LearningFocusMode
import com.example.data.NotificationSettingsConfig
import com.example.data.UpdateSettingsConfig
import com.example.data.UserPreferencesRepository
import com.example.data.UserProfileConfig
import com.example.data.UserRole
import com.example.update.AppUpdateInfo
import com.example.update.UpdateCheckResult
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RoleProfileSheetContent(
    profile: UserProfileConfig,
    onProfileNameChange: (String) -> Unit,
    onGradeLevelChange: (String) -> Unit,
    onSelectFocusMode: (LearningFocusMode) -> Unit,
    onOpenClassManagement: () -> Unit,
    onJoinClass: (code: String, name: String) -> Unit,
    keycloakPendingTeacherRole: Boolean = false,
    updateSettings: UpdateSettingsConfig = UpdateSettingsConfig(),
    isCheckingUpdates: Boolean = false,
    updateCheckResult: UpdateCheckResult? = null,
    onAutoCheckUpdatesChange: (Boolean) -> Unit = {},
    onGitHubRepoChange: (String) -> Unit = {},
    onCheckUpdatesNow: (String) -> Unit = {},
    onOpenUpdateUrl: (AppUpdateInfo) -> Unit = {},
    onExportBackup: (() -> Unit)? = null,
    onImportBackup: (() -> Unit)? = null,
    canExportBackup: Boolean = false,
    appLanguage: String = "de",
    onAppLanguageChange: (String) -> Unit = {},
    notificationSettings: NotificationSettingsConfig = NotificationSettingsConfig(),
    onNotificationsEnabledChange: (Boolean) -> Unit = {},
    onDailyGoalMinutesChange: (Int) -> Unit = {},
    onQuotaAlertEnabledChange: (Boolean) -> Unit = {},
    onReminderTimeChange: (hour: Int, minute: Int) -> Unit = { _, _ -> },
    onClose: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    val currentUser = Firebase.auth.currentUser
    val detectedSchool = detectSchoolDomain(currentUser?.email)
    var isLinkingGoogle by remember { mutableStateOf(false) }
    var googleLinkStatus by rememberSaveable { mutableStateOf<String?>(null) }
    var showJoinDialog by rememberSaveable { mutableStateOf(false) }
    var selectedSubTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Profil, 1 = Einstellungen

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 12.dp)
            .navigationBarsPadding()
            .testTag("role_profile_sheet_content"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Top Header (only rendered when opened as a modal sheet with an onClose callback)
        if (onClose != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (selectedSubTab == 0) {
                        stringResource(R.string.role_sheet_title)
                    } else {
                        stringResource(R.string.profile_tab_settings)
                    },
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("close_role_sheet_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_close)
                    )
                }
            }
        }

        // Sub-Tab Switcher: Profil vs Einstellungen
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("profile_subtab_switcher")
        ) {
            val subTabs = listOf(
                Triple(0, stringResource(R.string.profile_tab_profile), Icons.Rounded.Person),
                Triple(1, stringResource(R.string.profile_tab_settings), Icons.Rounded.Settings)
            )
            subTabs.forEachIndexed { idx, (tabIdx, label, icon) ->
                SegmentedButton(
                    selected = selectedSubTab == tabIdx,
                    onClick = { selectedSubTab = tabIdx },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = subTabs.size),
                    icon = {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                    modifier = Modifier.testTag("profile_subtab_${if (tabIdx == 0) "profile" else "settings"}")
                )
            }
        }

        if (selectedSubTab == 0) {
            // 1. Identity Hero Card
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("account_hero_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        val initial = (profile.profileName.ifBlank { currentUser?.displayName ?: "L" }).take(1).uppercase()
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(56.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = initial,
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = profile.profileName.ifBlank {
                                    currentUser?.displayName ?: stringResource(R.string.profile_default_user_name)
                                },
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = currentUser?.email ?: stringResource(R.string.nav_profile),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Role Badge
                    val roleLabel = when (profile.role) {
                        UserRole.ADMIN -> stringResource(R.string.role_admin)
                        UserRole.TEACHER -> stringResource(R.string.role_teacher)
                        UserRole.LANGUAGE_LEARNER -> stringResource(R.string.role_language_learner)
                        UserRole.STUDENT -> stringResource(R.string.role_student)
                    }
                    val roleBadgeContainer = when (profile.role) {
                        UserRole.ADMIN -> MaterialTheme.colorScheme.tertiaryContainer
                        UserRole.TEACHER -> MaterialTheme.colorScheme.primaryContainer
                        UserRole.LANGUAGE_LEARNER -> MaterialTheme.colorScheme.primaryContainer
                        UserRole.STUDENT -> MaterialTheme.colorScheme.secondaryContainer
                    }
                    val roleBadgeContent = when (profile.role) {
                        UserRole.ADMIN -> MaterialTheme.colorScheme.onTertiaryContainer
                        UserRole.TEACHER -> MaterialTheme.colorScheme.onPrimaryContainer
                        UserRole.LANGUAGE_LEARNER -> MaterialTheme.colorScheme.onPrimaryContainer
                        UserRole.STUDENT -> MaterialTheme.colorScheme.onSecondaryContainer
                    }
                    val roleBadgeIcon = when (profile.role) {
                        UserRole.ADMIN -> Icons.Rounded.AdminPanelSettings
                        UserRole.TEACHER -> Icons.Rounded.Groups
                        UserRole.LANGUAGE_LEARNER -> Icons.Rounded.Translate
                        UserRole.STUDENT -> Icons.Rounded.School
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = roleBadgeContainer,
                            modifier = Modifier.testTag("role_badge_${profile.role.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = roleBadgeIcon,
                                    contentDescription = null,
                                    tint = roleBadgeContent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = stringResource(R.string.profile_role_badge, roleLabel),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = roleBadgeContent
                                )
                            }
                        }

                        if (profile.role == UserRole.STUDENT && profile.gradeLevel.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Class,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "${stringResource(R.string.profile_class_label)}: ${profile.gradeLevel}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Account & Connection Details Card
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("account_details_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.profile_section_account),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    val isOidcUser = isKeycloakOidcUser(currentUser)
                    val googleLinked = hasLinkedGoogleAccount(currentUser)
                    ProfileInfoRow(
                        icon = if (isOidcUser) Icons.Rounded.VpnKey else Icons.Rounded.Person,
                        label = stringResource(R.string.profile_auth_provider_label),
                        value = if (isOidcUser) stringResource(R.string.auth_provider_badge_keycloak) else stringResource(R.string.auth_provider_badge_google),
                        chipColor = MaterialTheme.colorScheme.secondaryContainer,
                        chipContentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )

                    if (isOidcUser) {
                        if (googleLinked) {
                            ProfileInfoRow(
                                icon = Icons.Rounded.CheckCircle,
                                label = stringResource(R.string.profile_auth_provider_label),
                                value = stringResource(R.string.auth_provider_badge_google),
                                chipColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                chipContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }

                        Button(
                            onClick = {
                                coroutineScope.launch {
                                    isLinkingGoogle = true
                                    googleLinkStatus = null
                                    linkGoogleAccount(context, credentialManager)
                                        .onSuccess { email ->
                                            googleLinkStatus = context.getString(
                                                R.string.profile_google_link_success,
                                                email.ifBlank { context.getString(R.string.auth_provider_badge_google) }
                                            )
                                        }
                                        .onFailure { error ->
                                            googleLinkStatus = context.getString(
                                                R.string.profile_google_link_error,
                                                error.localizedMessage ?: error::class.simpleName.orEmpty()
                                            )
                                        }
                                    isLinkingGoogle = false
                                }
                            },
                            enabled = !isLinkingGoogle && !googleLinked,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .testTag("profile_google_link_button")
                        ) {
                            Text(
                                text = when {
                                    isLinkingGoogle -> stringResource(R.string.profile_google_link_working)
                                    googleLinked -> stringResource(R.string.profile_google_linked)
                                    else -> stringResource(R.string.profile_google_link_button)
                                }
                            )
                        }

                        Text(
                            text = stringResource(R.string.profile_google_link_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        googleLinkStatus?.let { status ->
                            Text(
                                text = status,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    ProfileInfoRow(
                        icon = Icons.Rounded.CloudDone,
                        label = stringResource(R.string.profile_cloud_status_label),
                        value = stringResource(R.string.server_status_connected),
                        chipColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        chipContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )

                    if (detectedSchool != null) {
                        ProfileInfoRow(
                            icon = Icons.Rounded.School,
                            label = stringResource(R.string.profile_organisation_label),
                            value = detectedSchool,
                            chipColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                            chipContentColor = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }

            // 3. Role-specific Actions & Settings
            if (profile.role == UserRole.STUDENT || profile.role == UserRole.LANGUAGE_LEARNER) {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.role_focus_label),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val focusOptions = listOf(
                                Triple(
                                    LearningFocusMode.BALANCED,
                                    stringResource(R.string.focus_balanced),
                                    stringResource(R.string.focus_balanced_desc)
                                ),
                                Triple(
                                    LearningFocusMode.EXAM_PREP,
                                    stringResource(R.string.focus_exam_prep),
                                    stringResource(R.string.focus_exam_prep_desc)
                                ),
                                Triple(
                                    LearningFocusMode.STEP_BY_STEP,
                                    stringResource(R.string.focus_step_by_step),
                                    stringResource(R.string.focus_step_by_step_desc)
                                )
                            )

                            focusOptions.forEach { (mode, title, desc) ->
                                val isSelected = profile.focusMode == mode
                                val tag = when (mode) {
                                    LearningFocusMode.BALANCED -> "focus_chip_balanced"
                                    LearningFocusMode.EXAM_PREP -> "focus_chip_exam"
                                    LearningFocusMode.STEP_BY_STEP -> "focus_chip_step"
                                }
                                val icon = when (mode) {
                                    LearningFocusMode.BALANCED -> Icons.Rounded.Balance
                                    LearningFocusMode.EXAM_PREP -> Icons.Rounded.Timer
                                    LearningFocusMode.STEP_BY_STEP -> Icons.Rounded.FormatListNumbered
                                }

                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                    },
                                    border = BorderStroke(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                                        }
                                    ),
                                    onClick = { onSelectFocusMode(mode) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .testTag(tag)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.surfaceVariant
                                            },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = icon,
                                                    contentDescription = null,
                                                    tint = if (isSelected) {
                                                        MaterialTheme.colorScheme.onPrimary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    },
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }

                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = title,
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = if (isSelected) {
                                                    MaterialTheme.colorScheme.onSurface
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                            )
                                            Text(
                                                text = desc,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (profile.role == UserRole.STUDENT) {
                            Button(
                                onClick = { showJoinDialog = true },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .minimumInteractiveComponentSize()
                                    .testTag("student_join_class_button")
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
                    }
                }
            }

            if (profile.role == UserRole.TEACHER) {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.teacher_open_classes),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Button(
                            onClick = onOpenClassManagement,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("open_class_management_from_sheet")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Groups,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.teacher_open_classes))
                        }
                    }
                }
            }

            if (profile.role == UserRole.ADMIN) {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.admin_system_info_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        if (currentUser != null) {
                            val copiedUidMsg = stringResource(R.string.role_uid_copied)
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_system_info_card")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.admin_uid_label, currentUser.uid),
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            clipboard?.setPrimaryClip(ClipData.newPlainText("Firebase UID", currentUser.uid))
                                            Toast.makeText(context, copiedUidMsg, Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.testTag("copy_uid_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = stringResource(R.string.role_copy_uid),
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Button(
                            onClick = { selectedSubTab = 1 },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("open_admin_settings_from_sheet")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.admin_open_settings))
                        }
                    }
                }
            }

            // 4. Abmelden (Sign Out) Button
            OutlinedButton(
                onClick = {
                    signOut(credentialManager, coroutineScope, context = context)
                },
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("sign_out_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                    contentDescription = stringResource(R.string.action_sign_out),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.action_sign_out),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                )
            }
        } else {
            // Einstellungen Tab
            SettingsTabContent(
                isAdmin = profile.role == UserRole.ADMIN,
                updateSettings = updateSettings,
                isCheckingUpdates = isCheckingUpdates,
                updateCheckResult = updateCheckResult,
                onAutoCheckUpdatesChange = onAutoCheckUpdatesChange,
                onGitHubRepoChange = onGitHubRepoChange,
                onCheckUpdatesNow = onCheckUpdatesNow,
                onOpenUpdateUrl = onOpenUpdateUrl,
                onExportBackup = onExportBackup,
                onImportBackup = onImportBackup,
                canExportBackup = canExportBackup,
                appLanguage = profile.appLanguage,
                onAppLanguageChange = onAppLanguageChange,
                notificationSettings = notificationSettings,
                onNotificationsEnabledChange = onNotificationsEnabledChange,
                onDailyGoalMinutesChange = onDailyGoalMinutesChange,
                onQuotaAlertEnabledChange = onQuotaAlertEnabledChange,
                onReminderTimeChange = onReminderTimeChange
            )
        }

        Spacer(modifier = Modifier.height(24.dp))
    }

    if (showJoinDialog) {
        JoinClassCodeDialog(
            initialName = profile.profileName,
            onDismiss = { showJoinDialog = false },
            onJoin = { code, name ->
                showJoinDialog = false
                onJoinClass(code, name)
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsTabContent(
    isAdmin: Boolean,
    updateSettings: UpdateSettingsConfig,
    isCheckingUpdates: Boolean,
    updateCheckResult: UpdateCheckResult?,
    onAutoCheckUpdatesChange: (Boolean) -> Unit,
    onGitHubRepoChange: (String) -> Unit,
    onCheckUpdatesNow: (String) -> Unit,
    onOpenUpdateUrl: (AppUpdateInfo) -> Unit,
    onExportBackup: (() -> Unit)?,
    onImportBackup: (() -> Unit)?,
    canExportBackup: Boolean,
    appLanguage: String,
    onAppLanguageChange: (String) -> Unit,
    notificationSettings: NotificationSettingsConfig = NotificationSettingsConfig(),
    onNotificationsEnabledChange: (Boolean) -> Unit = {},
    onDailyGoalMinutesChange: (Int) -> Unit = {},
    onQuotaAlertEnabledChange: (Boolean) -> Unit = {},
    onReminderTimeChange: (hour: Int, minute: Int) -> Unit = { _, _ -> }
) {
    var repoInput by rememberSaveable(updateSettings.githubRepo) {
        mutableStateOf(updateSettings.githubRepo)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("profile_settings_tab_content"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 0. Language / KI-Sprache Card
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Language,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.settings_language_section),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Text(
                    text = stringResource(R.string.settings_language_label),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                val languages = listOf(
                    Triple("de", stringResource(R.string.lang_german), "DE"),
                    Triple("en", stringResource(R.string.lang_english), "EN"),
                    Triple("fr", stringResource(R.string.lang_french), "FR"),
                    Triple("es", stringResource(R.string.lang_spanish), "ES")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    languages.forEach { (code, label, badge) ->
                        val isSelected = appLanguage.lowercase() == code
                        FilterChip(
                            selected = isSelected,
                            onClick = { onAppLanguageChange(code) },
                            label = {
                                Text(
                                    text = badge,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("lang_chip_$code")
                        )
                    }
                }
            }
        }
        // 0b. Notifications & daily study quota Card
        NotificationSettingsCard(
            settings = notificationSettings,
            onNotificationsEnabledChange = onNotificationsEnabledChange,
            onDailyGoalMinutesChange = onDailyGoalMinutesChange,
            onQuotaAlertEnabledChange = onQuotaAlertEnabledChange,
            onReminderTimeChange = onReminderTimeChange
        )

        // 1. App-Version Card
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_version_card")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.settings_version_section),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.settings_version_label),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                    ) {
                        Text(
                            text = "v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .testTag("settings_version_value")
                        )
                    }
                }

                if (isAdmin) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.settings_build_label),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "#${BuildConfig.VERSION_CODE}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // 2. GitHub Updates Card
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_updates_card")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.settings_updates_section),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = stringResource(R.string.settings_auto_update_title),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.settings_auto_update_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = updateSettings.autoCheckUpdates,
                        onCheckedChange = onAutoCheckUpdatesChange,
                        modifier = Modifier.testTag("auto_update_switch")
                    )
                }

                if (isAdmin) {
                    OutlinedTextField(
                        value = repoInput,
                        onValueChange = {
                            repoInput = it
                            onGitHubRepoChange(it)
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        label = { Text(stringResource(R.string.settings_github_repo_label)) },
                        placeholder = { Text(stringResource(R.string.settings_github_repo_hint)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("github_repo_input")
                    )
                }

                Button(
                    onClick = { onCheckUpdatesNow(repoInput) },
                    enabled = !isCheckingUpdates,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("check_updates_now_button")
                ) {
                    if (isCheckingUpdates) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.settings_checking_updates))
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.settings_check_updates_now))
                    }
                }

                when (updateCheckResult) {
                    is UpdateCheckResult.UpdateAvailable -> {
                        val context = LocalContext.current
                        val updateLinkCopiedMsg = stringResource(R.string.update_link_copied)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_update_available_banner")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.settings_update_available_inline,
                                        updateCheckResult.info.latestVersion
                                    ),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                if (updateCheckResult.info.releaseNotes.isNotBlank()) {
                                    Text(
                                        text = updateCheckResult.info.releaseNotes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Info,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.update_chrome_download_hint),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = { onOpenUpdateUrl(updateCheckResult.info) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .testTag("settings_open_update_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.OpenInNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.update_dialog_download))
                                }
                                TextButton(
                                    onClick = {
                                        val copyTarget = updateCheckResult.info.apkDownloadUrl
                                            ?.takeIf { it.isNotBlank() }
                                            ?: updateCheckResult.info.releasePageUrl
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        clipboard?.setPrimaryClip(ClipData.newPlainText("APK Download URL", copyTarget))
                                        Toast.makeText(context, updateLinkCopiedMsg, Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .testTag("settings_copy_update_link_button")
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
                        }
                    }

                    is UpdateCheckResult.UpToDate -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_update_uptodate_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(
                                        R.string.settings_update_up_to_date,
                                        "v${updateCheckResult.currentVersion}"
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }

                    UpdateCheckResult.MissingRepo -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.settings_update_missing_repo),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    is UpdateCheckResult.Error -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = updateCheckResult.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }

                    null -> Unit
                }
            }
        }

        // 3. Datensicherung (Backup) Card
        if (onExportBackup != null && onImportBackup != null) {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_backup_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_backup_section),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.settings_backup_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onExportBackup,
                            enabled = canExportBackup,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("settings_export_backup_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_export_backup), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onImportBackup,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("settings_import_backup_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FileOpen,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_import_backup), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        if (isAdmin) {
            // 4. Keycloak / OIDC Settings Card (Admin-only)
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            val preferences = remember(context) { UserPreferencesRepository(context) }
            val savedOidcProviderId by preferences.oidcProviderId.collectAsStateWithLifecycle(
                initialValue = BuildConfig.OIDC_PROVIDER_ID.ifBlank { "oidc.keycloak" }
            )
            var oidcInput by rememberSaveable(savedOidcProviderId) {
                mutableStateOf(savedOidcProviderId)
            }
            val callbackUrl = remember(context) { resolveFirebaseAuthCallbackUrl(context) }

            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_oidc_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VpnKey,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.auth_oidc_dialog_title),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    OutlinedTextField(
                        value = oidcInput,
                        onValueChange = { oidcInput = it },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        label = { Text(stringResource(R.string.auth_oidc_provider_label)) },
                        placeholder = { Text(stringResource(R.string.auth_oidc_provider_hint)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_oidc_provider_input")
                    )

                    Text(
                        text = "${stringResource(R.string.auth_oidc_callback_label)} $callbackUrl",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedButton(
                        onClick = {
                            val normalized = normalizeOidcProviderId(oidcInput)
                            oidcInput = normalized
                            scope.launch { preferences.setOidcProviderId(normalized) }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("settings_save_oidc_button")
                    ) {
                        Text(stringResource(R.string.action_save))
                    }
                }
            }

            // 5. Firebase App Check Diagnostics & Debug Token Card (Admin-only)
            var diagnostics by remember(context) { mutableStateOf(getAppCheckDiagnostics(context)) }
            var customDebugTokenInput by rememberSaveable { mutableStateOf("") }
            var isTestingAppCheck by remember { mutableStateOf(false) }
            var appCheckTestStatus by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

            val providerModeText = when (diagnostics.source) {
                AppCheckProviderSource.INTENT_EXTRA -> stringResource(R.string.settings_appcheck_mode_intent)
                AppCheckProviderSource.CI_SECRET -> stringResource(R.string.settings_appcheck_mode_ci)
                AppCheckProviderSource.MANUAL_OVERRIDE -> stringResource(R.string.settings_appcheck_mode_manual)
                AppCheckProviderSource.LOCAL_GENERATED -> stringResource(R.string.settings_appcheck_mode_local)
                AppCheckProviderSource.RECAPTCHA_ENTERPRISE -> stringResource(R.string.settings_appcheck_mode_recaptcha)
                AppCheckProviderSource.UNINITIALIZED -> stringResource(R.string.settings_appcheck_mode_unknown)
            }
            val tokenCopiedToast = stringResource(R.string.settings_appcheck_token_copied)
            val tokenValidMessage = stringResource(R.string.settings_appcheck_test_ok)
            val appCheckFailedMessage = stringResource(R.string.settings_appcheck_failed)

            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_appcheck_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.settings_appcheck_section),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.settings_appcheck_mode_label),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                        ) {
                            Text(
                                text = providerModeText,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .testTag("settings_appcheck_mode_value")
                            )
                        }
                    }

                    if (!diagnostics.isDebugBuild) {
                        diagnostics.recaptchaKeyPrefix?.let { prefix ->
                            Text(
                                text = stringResource(R.string.settings_appcheck_recaptcha_key, prefix),
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        diagnostics.lastInitError?.let { initErr ->
                            Text(
                                text = initErr,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    if (diagnostics.isDebugBuild && !diagnostics.debugToken.isNullOrBlank()) {
                        val activeToken = diagnostics.debugToken.orEmpty()
                        Text(
                            text = stringResource(R.string.settings_appcheck_token_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = activeToken,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("settings_appcheck_token_value")
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(ClipData.newPlainText("Firebase App Check Debug Token", activeToken))
                                Toast.makeText(context, tokenCopiedToast, Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("settings_appcheck_copy_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.settings_appcheck_copy_token))
                        }

                        Text(
                            text = stringResource(R.string.settings_appcheck_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedTextField(
                            value = customDebugTokenInput,
                            onValueChange = { customDebugTokenInput = it },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            label = { Text(stringResource(R.string.settings_appcheck_custom_label)) },
                            placeholder = { Text(stringResource(R.string.settings_appcheck_custom_hint)) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_appcheck_custom_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (saveCustomAppCheckDebugToken(context, customDebugTokenInput)) {
                                        customDebugTokenInput = ""
                                        diagnostics = getAppCheckDiagnostics(context)
                                        appCheckTestStatus = null
                                    }
                                },
                                enabled = customDebugTokenInput.isNotBlank(),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("settings_appcheck_save_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_appcheck_save_token),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (diagnostics.source == AppCheckProviderSource.MANUAL_OVERRIDE) {
                                OutlinedButton(
                                    onClick = {
                                        resetAppCheckDebugToken(context)
                                        diagnostics = getAppCheckDiagnostics(context)
                                        appCheckTestStatus = null
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("settings_appcheck_reset_button")
                                ) {
                                    Text(stringResource(R.string.settings_appcheck_reset_token))
                                }
                            }
                        }
                    }

                    Button(
                        onClick = {
                            scope.launch {
                                isTestingAppCheck = true
                                appCheckTestStatus = null
                                val res = verifyAppCheckToken(forceRefresh = true)
                                appCheckTestStatus = res.fold(
                                    onSuccess = { true to tokenValidMessage },
                                    onFailure = { err ->
                                        false to (err.localizedMessage ?: appCheckFailedMessage)
                                    }
                                )
                                isTestingAppCheck = false
                            }
                        },
                        enabled = !isTestingAppCheck,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("settings_appcheck_test_button")
                    ) {
                        if (isTestingAppCheck) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.settings_appcheck_testing))
                        } else {
                            Text(stringResource(R.string.settings_appcheck_test_button))
                        }
                    }

                    appCheckTestStatus?.let { (ok, statusMsg) ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (ok) {
                                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                            } else {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.75f)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_appcheck_test_result")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = statusMsg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (ok) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onErrorContainer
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotificationSettingsCard(
    settings: NotificationSettingsConfig,
    onNotificationsEnabledChange: (Boolean) -> Unit,
    onDailyGoalMinutesChange: (Int) -> Unit,
    onQuotaAlertEnabledChange: (Boolean) -> Unit,
    onReminderTimeChange: (hour: Int, minute: Int) -> Unit
) {
    val context = LocalContext.current
    var notificationsAllowed by remember {
        mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled())
    }
    // Re-check on every resume: the user may grant or revoke POST_NOTIFICATIONS
    // (or toggle notifications) in system settings while this sheet is open.
    LifecycleResumeEffect(Unit) {
        notificationsAllowed = NotificationManagerCompat.from(context).areNotificationsEnabled()
        onPauseOrDispose { }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationsAllowed = granted ||
            NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
    var showTimePicker by rememberSaveable { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_notifications_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Notifications,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.settings_notifications_section),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = stringResource(R.string.settings_notifications_reminder_title),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.settings_notifications_reminder_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.notificationsEnabled,
                    onCheckedChange = { enable ->
                        onNotificationsEnabledChange(enable)
                        if (enable &&
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !notificationsAllowed
                        ) {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    modifier = Modifier.testTag("notifications_switch")
                )
            }

            if (settings.notificationsEnabled && !notificationsAllowed) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("notifications_permission_missing")
                ) {
                    Text(
                        text = stringResource(R.string.settings_notifications_permission_missing),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.settings_daily_goal_label),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.settings_daily_goal_value, settings.dailyGoalMinutes),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = settings.dailyGoalMinutes.toFloat().coerceIn(5f, 180f),
                    onValueChange = { onDailyGoalMinutesChange(it.roundToInt()) },
                    valueRange = 5f..180f,
                    steps = 34,
                    modifier = Modifier.testTag("daily_goal_slider")
                )
            }

            if (settings.notificationsEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = stringResource(R.string.settings_quota_alert_title),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.settings_quota_alert_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.quotaAlertEnabled,
                        onCheckedChange = onQuotaAlertEnabledChange,
                        modifier = Modifier.testTag("quota_alert_switch")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.settings_reminder_time_label),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        onClick = { showTimePicker = true },
                        modifier = Modifier.testTag("reminder_time_button")
                    ) {
                        Text(
                            text = String.format(
                                Locale.getDefault(),
                                "%02d:%02d",
                                settings.reminderHour,
                                settings.reminderMinute
                            ),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }

    if (showTimePicker) {
        val timeState = rememberTimePickerState(
            initialHour = settings.reminderHour,
            initialMinute = settings.reminderMinute,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text(stringResource(R.string.settings_reminder_time_label)) },
            text = {
                TimePicker(state = timeState)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onReminderTimeChange(timeState.hour, timeState.minute)
                        showTimePicker = false
                    },
                    modifier = Modifier.testTag("reminder_time_confirm")
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun JoinClassCodeDialog(
    initialName: String,
    onDismiss: () -> Unit,
    onJoin: (code: String, name: String) -> Unit
) {
    var codeText by rememberSaveable { mutableStateOf("") }
    var nameText by rememberSaveable { mutableStateOf(initialName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.teacher_join_class_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = codeText,
                    onValueChange = { codeText = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.teacher_join_class_code_hint)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("join_class_code_input")
                )
                OutlinedTextField(
                    value = nameText,
                    onValueChange = { nameText = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.role_profile_name_label)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("join_class_name_input")
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = codeText.isNotBlank() && nameText.isNotBlank(),
                onClick = { onJoin(codeText, nameText) },
                modifier = Modifier.testTag("confirm_join_class_button")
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
private fun ProfileInfoRow(
    icon: ImageVector,
    label: String,
    value: String,
    chipColor: Color,
    chipContentColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = chipColor
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = chipContentColor,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

