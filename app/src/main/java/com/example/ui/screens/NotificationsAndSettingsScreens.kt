package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LocalMovies
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.CoupleSpace
import com.example.data.SpaceNotification
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.encodeUriToCompactBase64
import com.example.data.formatShortTime
import com.example.ui.components.EditorialCard
import com.example.ui.components.ErrorStateBanner
import com.example.ui.components.LoadingSection
import com.example.ui.components.OurlyEmptyState
import com.example.ui.components.OurlySubScreenTopBar
import com.example.ui.components.PartnerAvatar
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LocalOurlyColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun NotificationsScreen(
    currentUserId: String,
    notificationsState: UiState<List<SpaceNotification>>,
    onMarkAllRead: (List<SpaceNotification>) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val itemsList = (notificationsState as? UiState.Success)?.data.orEmpty()
    val hasUnread = itemsList.any { currentUserId !in it.readByUids }

    Scaffold(
        topBar = {
            OurlySubScreenTopBar(
                title = "Notifications",
                onBack = onBack,
                actions = {
                    if (hasUnread) {
                        TextButton(
                            onClick = { onMarkAllRead(itemsList) },
                            modifier = Modifier.testTag("notifications_mark_read_button")
                        ) {
                            Icon(Icons.Rounded.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Mark read")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            when (notificationsState) {
                is UiState.Loading -> LoadingSection()
                is UiState.Error -> Box(Modifier.padding(20.dp)) { ErrorStateBanner(notificationsState.message) }
                is UiState.Success -> {
                    if (itemsList.isEmpty()) {
                        Box(Modifier.padding(20.dp)) {
                            OurlyEmptyState(
                                title = "Quiet and peaceful",
                                subtitle = "Partner nudges, mood updates, new plans, and memories will appear here in real time.",
                                icon = Icons.Rounded.NotificationsNone
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .widthIn(max = 600.dp)
                                .fillMaxSize(),
                            contentPadding = PaddingValues(20.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(itemsList, key = { it.id }) { notif ->
                                val unread = currentUserId !in notif.readByUids
                                val icon = when (notif.type) {
                                    "plan" -> Icons.Rounded.CalendarMonth
                                    "memory" -> Icons.Rounded.PhotoCamera
                                    "watch" -> Icons.Rounded.LocalMovies
                                    "note" -> Icons.Rounded.EditNote
                                    "milestone" -> Icons.Rounded.Celebration
                                    else -> Icons.Rounded.Favorite
                                }
                                EditorialCard(
                                    containerColor = if (unread) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    else MaterialTheme.colorScheme.surface,
                                    contentPadding = PaddingValues(16.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    icon,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(notif.title, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                notif.body,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = formatShortTime(notif.createdAt),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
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

@Composable
fun SettingsScreen(
    userProfile: UserProfile?,
    space: CoupleSpace,
    currentUserId: String,
    themeMode: AppThemeMode,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onSaveProfile: (displayName: String?, photoBase64: String?, notificationsEnabled: Boolean?) -> Unit,
    onSaveSpaceDetails: (spaceName: String, startDateIso: String) -> Unit,
    onLeaveSpace: () -> Unit,
    onSignOut: () -> Unit,
    onInfoFeedback: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val ext = LocalOurlyColors.current

    var displayName by remember(userProfile?.displayName, space.memberNames[currentUserId]) {
        mutableStateOf(space.myName(currentUserId))
    }
    var spaceName by remember(space.spaceName) { mutableStateOf(space.spaceName) }
    var startDate by remember(space.relationshipStartDate) { mutableStateOf(space.relationshipStartDate) }
    var notificationsEnabled by remember(userProfile?.notificationsEnabled) {
        mutableStateOf(userProfile?.notificationsEnabled ?: true)
    }
    var showLeaveDialog by remember { mutableStateOf(false) }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val encoded = withContext(Dispatchers.IO) { encodeUriToCompactBase64(context, uri, 360) }
                if (encoded != null) {
                    onSaveProfile(null, encoded, null)
                } else {
                    onInfoFeedback("Could not update avatar photo.")
                }
            }
        }
    }

    Scaffold(
        topBar = { OurlySubScreenTopBar(title = "Profile & Settings", onBack = onBack) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1. Profile Card
                item {
                    EditorialCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            PartnerAvatar(
                                name = displayName,
                                photoBase64 = space.memberAvatars[currentUserId] ?: userProfile?.photoBase64,
                                size = 64.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(displayName, style = MaterialTheme.typography.headlineSmall)
                                OutlinedButton(
                                    onClick = {
                                        avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text("Change Photo", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        OutlinedTextField(
                            value = displayName,
                            onValueChange = { displayName = it.take(60) },
                            label = { Text("Display name") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().testTag("settings_display_name_input")
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { onSaveProfile(displayName, null, null) },
                            enabled = displayName.isNotBlank(),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().testTag("settings_save_profile_button")
                        ) {
                            Text("Save Profile")
                        }
                    }
                }

                // 2. Shared Space & Invite Code Card
                item {
                    EditorialCard(modifier = Modifier.fillMaxWidth()) {
                        Text("Shared Space", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = "Partner Invite Code",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                                    )
                                    Text(
                                        text = space.inviteCode,
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Row {
                                    IconButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(space.inviteCode))
                                            onInfoFeedback("Invite code copied")
                                        }
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy invite code")
                                    }
                                    IconButton(
                                        onClick = {
                                            val share = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(
                                                    Intent.EXTRA_TEXT,
                                                    "Join our private Ourly space with invite code: ${space.inviteCode}"
                                                )
                                            }
                                            context.startActivity(Intent.createChooser(share, "Share Ourly invite"))
                                        }
                                    ) {
                                        Icon(Icons.Rounded.Share, contentDescription = "Share invite code")
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = spaceName,
                            onValueChange = { spaceName = it.take(80) },
                            label = { Text("Space name") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = startDate,
                            onValueChange = { startDate = it.take(10) },
                            label = { Text("Relationship start date (YYYY-MM-DD)") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { onSaveSpaceDetails(spaceName, startDate) },
                            enabled = spaceName.isNotBlank() && startDate.length >= 8,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Update Space Details")
                        }
                    }
                }

                // 3. Appearance & Preferences Card
                item {
                    EditorialCard(modifier = Modifier.fillMaxWidth()) {
                        Text("Appearance", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AppThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = themeMode == mode,
                                    onClick = { onThemeModeChange(mode) },
                                    label = {
                                        Text(
                                            text = when (mode) {
                                                AppThemeMode.SYSTEM -> "System"
                                                AppThemeMode.LIGHT -> "Light"
                                                AppThemeMode.DARK -> "Dark"
                                            }
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("theme_mode_${mode.name.lowercase()}")
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        HorizontalDivider(color = ext.subtleBorder)
                        Spacer(Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Activity alerts", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Show unread badges for nudges, plans, and memories",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = notificationsEnabled,
                                onCheckedChange = { enabled ->
                                    notificationsEnabled = enabled
                                    onSaveProfile(null, null, enabled)
                                }
                            )
                        }
                    }
                }

                // 4. Account Actions Card
                item {
                    EditorialCard(modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { showLeaveDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth().testTag("settings_leave_space_button")
                        ) {
                            Text("Leave Shared Space")
                        }
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = onSignOut,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("settings_sign_out_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(8.dp))
                            Text("Sign Out")
                        }
                    }
                }
            }
        }
    }

    if (showLeaveDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveDialog = false },
            title = { Text("Leave ${space.spaceName}?") },
            text = { Text("You will return to space setup and can join again or create a new space anytime.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLeaveDialog = false
                        onLeaveSpace()
                    }
                ) {
                    Text("Leave", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
