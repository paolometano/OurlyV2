package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.OurlyRepository
import com.example.data.ThemePreferences
import com.example.data.UiState
import com.example.data.configureAppCheck
import com.example.data.signOutSafely
import com.example.ui.components.ErrorStateBanner
import com.example.ui.components.LoadingSection
import com.example.ui.screens.AnniversariesScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.HomeLocationsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LiveMapHomeScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.OurlyAiCompanionScreen
import com.example.ui.screens.QuickSnapCameraScreen
import com.example.ui.screens.QuickSnapDestination
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SharedHubScreen
import com.example.ui.screens.SpaceOnboardingScreen
import com.example.ui.screens.WatchTogetherScreen
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.OurlyTheme
import com.example.viewmodel.OurlyAiViewModel
import com.example.viewmodel.OurlyViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

private enum class OurlyTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    HOME("Home", Icons.Rounded.Home, Icons.Outlined.Home, "nav_tab_home"),
    US("Us", Icons.Rounded.Favorite, Icons.Outlined.FavoriteBorder, "nav_tab_us"),
    CHAT("Chat", Icons.Rounded.ChatBubble, Icons.Outlined.ChatBubbleOutline, "nav_tab_chat"),
    SHARED("Shared", Icons.Rounded.Bookmarks, Icons.Outlined.Bookmarks, "nav_tab_shared")
}

private enum class OurlySubRoute {
    NONE,
    ANNIVERSARIES,
    LOCATIONS,
    WATCH_TOGETHER,
    NOTIFICATIONS,
    SETTINGS,
    QUICK_SNAP,
    AI_COMPANION
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure Firebase App Check with launch intent before any UI or Firebase calls.
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val themePrefs = remember(context) { ThemePreferences(context) }
            val themeMode by themePrefs.themeModeFlow.collectAsStateWithLifecycle(initialValue = AppThemeMode.SYSTEM)
            val scope = rememberCoroutineScope()

            OurlyTheme(themeMode = themeMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    OurlyRoot(
                        themeMode = themeMode,
                        onThemeModeChange = { nextMode ->
                            scope.launch { themePrefs.setThemeMode(nextMode) }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun OurlyRoot(
    themeMode: AppThemeMode,
    onThemeModeChange: (AppThemeMode) -> Unit
) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        val uid = user.uid
        key(uid) {
            AuthenticatedOurlyApp(
                currentUserId = uid,
                defaultDisplayName = user.displayName.orEmpty().ifBlank { "Partner" },
                themeMode = themeMode,
                onThemeModeChange = onThemeModeChange
            )
        }
    }
}

@Composable
private fun AuthenticatedOurlyApp(
    currentUserId: String,
    defaultDisplayName: String,
    themeMode: AppThemeMode,
    onThemeModeChange: (AppThemeMode) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val viewModel: OurlyViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                OurlyViewModel(OurlyRepository(db), currentUserId)
            }
        }
    )
    val aiViewModel: OurlyAiViewModel = viewModel(key = "ai_$currentUserId")

    val userProfileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val spaceState by viewModel.spaceState.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val plansState by viewModel.plansState.collectAsStateWithLifecycle()
    val notesState by viewModel.notesState.collectAsStateWithLifecycle()
    val memoriesState by viewModel.memoriesState.collectAsStateWithLifecycle()
    val anniversariesState by viewModel.anniversariesState.collectAsStateWithLifecycle()
    val activitiesState by viewModel.activitiesState.collectAsStateWithLifecycle()
    val notificationsState by viewModel.notificationsState.collectAsStateWithLifecycle()
    val isBusy by viewModel.busy.collectAsStateWithLifecycle()
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()

    var selectedTab by rememberSaveable { mutableStateOf(OurlyTab.HOME) }
    var subRoute by rememberSaveable { mutableStateOf(OurlySubRoute.NONE) }
    var quickSnapDestination by rememberSaveable { mutableStateOf(QuickSnapDestination.CHAT) }

    LaunchedEffect(feedback) {
        if (feedback != null) {
            snackbarHostState.showSnackbar(feedback!!)
            viewModel.clearFeedback()
        }
    }

    val performSignOut: () -> Unit = {
        subRoute = OurlySubRoute.NONE
        signOutSafely(credentialManager, scope)
    }

    val profile = (userProfileState as? UiState.Success)?.data
    val space = (spaceState as? UiState.Success)?.data

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { outerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(outerPadding)
        ) {
            when {
                userProfileState is UiState.Loading -> {
                    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                        LoadingSection()
                    }
                }
                userProfileState is UiState.Error -> {
                    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(20.dp)) {
                        ErrorStateBanner((userProfileState as UiState.Error).message)
                    }
                }
                profile == null || profile.activeSpaceId.isBlank() -> {
                    SpaceOnboardingScreen(
                        initialDisplayName = profile?.displayName?.ifBlank { defaultDisplayName } ?: defaultDisplayName,
                        isBusy = isBusy,
                        onCreateSpace = { name, spaceTitle, startIso ->
                            viewModel.createSpace(name, spaceTitle, startIso)
                        },
                        onJoinSpace = { code, name ->
                            viewModel.joinSpace(code, name)
                        },
                        onSignOut = performSignOut
                    )
                }
                spaceState is UiState.Loading -> {
                    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                        LoadingSection()
                    }
                }
                spaceState is UiState.Error -> {
                    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(20.dp)) {
                        ErrorStateBanner((spaceState as UiState.Error).message)
                    }
                }
                space == null -> {
                    SpaceOnboardingScreen(
                        initialDisplayName = profile.displayName.ifBlank { defaultDisplayName },
                        isBusy = isBusy,
                        onCreateSpace = { name, spaceTitle, startIso ->
                            viewModel.createSpace(name, spaceTitle, startIso)
                        },
                        onJoinSpace = { code, name ->
                            viewModel.joinSpace(code, name)
                        },
                        onSignOut = performSignOut
                    )
                }
                subRoute != OurlySubRoute.NONE -> {
                    when (subRoute) {
                        OurlySubRoute.ANNIVERSARIES -> AnniversariesScreen(
                            space = space,
                            anniversariesState = anniversariesState,
                            onAddAnniversary = { t, d, r, n -> viewModel.addAnniversary(space, t, d, r, n) },
                            onDeleteAnniversary = { id -> viewModel.deleteAnniversary(space.id, id) },
                            onBack = { subRoute = OurlySubRoute.NONE }
                        )
                        OurlySubRoute.LOCATIONS -> HomeLocationsScreen(
                            space = space,
                            currentUserId = currentUserId,
                            onUpdateLocation = { uid, label, lat, lng ->
                                viewModel.updateLocation(space, uid, label, lat, lng)
                            },
                            onInfoFeedback = viewModel::showFeedback,
                            onBack = { subRoute = OurlySubRoute.NONE }
                        )
                        OurlySubRoute.WATCH_TOGETHER -> WatchTogetherScreen(
                            space = space,
                            activitiesState = activitiesState,
                            onUpdateWatchTogether = { t, note, playing, sec, react ->
                                viewModel.updateWatchTogether(space, t, note, playing, sec, react)
                            },
                            onAddActivity = { title, cat -> viewModel.addActivity(space, title, cat) },
                            onToggleActivity = { act -> viewModel.toggleActivity(space.id, act) },
                            onDeleteActivity = { id -> viewModel.deleteActivity(space.id, id) },
                            onBack = { subRoute = OurlySubRoute.NONE }
                        )
                        OurlySubRoute.NOTIFICATIONS -> NotificationsScreen(
                            currentUserId = currentUserId,
                            notificationsState = notificationsState,
                            onMarkAllRead = { items -> viewModel.markAllNotificationsRead(space.id, items) },
                            onBack = { subRoute = OurlySubRoute.NONE }
                        )
                        OurlySubRoute.SETTINGS -> SettingsScreen(
                            userProfile = profile,
                            space = space,
                            currentUserId = currentUserId,
                            themeMode = themeMode,
                            onThemeModeChange = onThemeModeChange,
                            onSaveProfile = { name, photo, notifEnabled ->
                                viewModel.updateProfile(name, photo, notifEnabled, space.id)
                            },
                            onSaveSpaceDetails = { spaceTitle, startIso ->
                                viewModel.updateSpaceDetails(space.id, spaceTitle, startIso)
                            },
                            onLeaveSpace = {
                                subRoute = OurlySubRoute.NONE
                                viewModel.leaveCurrentSpace(space)
                            },
                            onSignOut = performSignOut,
                            onInfoFeedback = viewModel::showFeedback,
                            onBack = { subRoute = OurlySubRoute.NONE }
                        )
                        OurlySubRoute.QUICK_SNAP -> QuickSnapCameraScreen(
                            defaultLocationLabel = space.locationFor(currentUserId)?.label
                                ?.takeIf { it.isNotBlank() && it != "Live Location" }
                                .orEmpty(),
                            initialDestination = quickSnapDestination,
                            aiViewModel = aiViewModel,
                            onSendToChat = { caption, imageBase64 ->
                                viewModel.sendMessage(space, caption, imageBase64, null)
                            },
                            onAddToMemory = { title, story, dateIso, loc, imageBase64 ->
                                viewModel.addMemory(space, title, story, dateIso, loc, imageBase64)
                            },
                            onInfoFeedback = viewModel::showFeedback,
                            onClose = { subRoute = OurlySubRoute.NONE }
                        )
                        OurlySubRoute.AI_COMPANION -> OurlyAiCompanionScreen(
                            space = space,
                            currentUserId = currentUserId,
                            aiViewModel = aiViewModel,
                            onSavePlan = { title, desc, dateIso, timeLabel, location, category ->
                                viewModel.addPlan(space, title, desc, dateIso, timeLabel, location, category)
                            },
                            onSaveActivity = { title, category ->
                                viewModel.addActivity(space, title, category)
                            },
                            onSendToChat = { text ->
                                viewModel.sendMessage(space, text, null, null)
                            },
                            onSaveNote = { title, content ->
                                viewModel.saveNote(space, null, title, content, "blush", false)
                            },
                            onInfoFeedback = viewModel::showFeedback,
                            onBack = { subRoute = OurlySubRoute.NONE }
                        )
                        OurlySubRoute.NONE -> Unit
                    }
                }
                else -> {
                    val unreadCount = if (profile.notificationsEnabled) {
                        (notificationsState as? UiState.Success)?.data
                            ?.count { currentUserId !in it.readByUids } ?: 0
                    } else 0

                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val useRail = maxWidth >= 600.dp

                        val tabContent: @Composable (Modifier) -> Unit = { contentMod ->
                            Box(modifier = contentMod) {
                                when (selectedTab) {
                                    OurlyTab.HOME -> LiveMapHomeScreen(
                                        space = space,
                                        currentUserId = currentUserId,
                                        unreadNotificationCount = unreadCount,
                                        onUpdateLiveLocation = { uid, label, lat, lng ->
                                            viewModel.updateLocation(space, uid, label, lat, lng)
                                        },
                                        onOpenSettings = { subRoute = OurlySubRoute.SETTINGS },
                                        onOpenNotifications = { subRoute = OurlySubRoute.NOTIFICATIONS },
                                        onOpenAnniversaries = { subRoute = OurlySubRoute.ANNIVERSARIES },
                                        onOpenSaveSpot = { subRoute = OurlySubRoute.LOCATIONS },
                                        onOpenQuickSnap = {
                                            quickSnapDestination = QuickSnapDestination.CHAT
                                            subRoute = OurlySubRoute.QUICK_SNAP
                                        },
                                        onInfoFeedback = viewModel::showFeedback
                                    )
                                    OurlyTab.US -> HomeScreen(
                                        space = space,
                                        currentUserId = currentUserId,
                                        anniversaries = (anniversariesState as? UiState.Success)?.data.orEmpty(),
                                        activities = (activitiesState as? UiState.Success)?.data.orEmpty(),
                                        unreadNotificationCount = unreadCount,
                                        onOpenNotifications = { subRoute = OurlySubRoute.NOTIFICATIONS },
                                        onOpenSettings = { subRoute = OurlySubRoute.SETTINGS },
                                        onOpenAnniversaries = { subRoute = OurlySubRoute.ANNIVERSARIES },
                                        onOpenWatchTogether = { subRoute = OurlySubRoute.WATCH_TOGETHER },
                                        onOpenAiCompanion = { subRoute = OurlySubRoute.AI_COMPANION },
                                        onSelectMood = { mood -> viewModel.updateMood(space, mood) },
                                        onSendNudge = { nudge -> viewModel.sendNudge(space, nudge) },
                                        onCopiedInvite = { viewModel.showFeedback("Invite code copied") }
                                    )
                                    OurlyTab.CHAT -> ChatScreen(
                                        space = space,
                                        currentUserId = currentUserId,
                                        messagesState = messagesState,
                                        onSendMessage = { txt, img, reply ->
                                            viewModel.sendMessage(space, txt, img, reply)
                                        },
                                        onToggleReaction = { msg, emoji ->
                                            viewModel.toggleReaction(space.id, msg, emoji)
                                        },
                                        onDeleteMessage = { id -> viewModel.deleteMessage(space.id, id) },
                                        onOpenQuickSnap = {
                                            quickSnapDestination = QuickSnapDestination.CHAT
                                            subRoute = OurlySubRoute.QUICK_SNAP
                                        },
                                        onInfoFeedback = viewModel::showFeedback
                                    )
                                    OurlyTab.SHARED -> SharedHubScreen(
                                        plansState = plansState,
                                        notesState = notesState,
                                        memoriesState = memoriesState,
                                        onAddPlan = { t, d, dt, tm, loc, cat ->
                                            viewModel.addPlan(space, t, d, dt, tm, loc, cat)
                                        },
                                        onTogglePlan = { plan -> viewModel.togglePlan(space.id, plan) },
                                        onDeletePlan = { id -> viewModel.deletePlan(space.id, id) },
                                        onSaveNote = { id, t, c, tint, pin ->
                                            viewModel.saveNote(space, id, t, c, tint, pin)
                                        },
                                        onTogglePinNote = { note -> viewModel.toggleNotePinned(space.id, note) },
                                        onDeleteNote = { id -> viewModel.deleteNote(space.id, id) },
                                        onAddMemory = { t, s, dt, loc, img ->
                                            viewModel.addMemory(space, t, s, dt, loc, img)
                                        },
                                        onToggleFavoriteMemory = { mem -> viewModel.toggleMemoryFavorite(space.id, mem) },
                                        onDeleteMemory = { id -> viewModel.deleteMemory(space.id, id) },
                                        onOpenQuickSnap = {
                                            quickSnapDestination = QuickSnapDestination.MEMORY
                                            subRoute = OurlySubRoute.QUICK_SNAP
                                        },
                                        onInfoFeedback = viewModel::showFeedback
                                    )
                                }
                            }
                        }

                        if (useRail) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .windowInsetsPadding(WindowInsets.safeDrawing)
                            ) {
                                NavigationRail(
                                    containerColor = MaterialTheme.colorScheme.surface
                                ) {
                                    Spacer(Modifier.weight(1f))
                                    OurlyTab.entries.forEach { tab ->
                                        val selected = selectedTab == tab
                                        NavigationRailItem(
                                            selected = selected,
                                            onClick = { selectedTab = tab },
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = tab.label
                                                )
                                            },
                                            label = { Text(tab.label) },
                                            colors = NavigationRailItemDefaults.colors(
                                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                            ),
                                            modifier = Modifier.testTag(tab.tag)
                                        )
                                    }
                                    Spacer(Modifier.weight(1f))
                                }
                                tabContent(Modifier.weight(1f).fillMaxSize())
                            }
                        } else {
                            Scaffold(
                                containerColor = MaterialTheme.colorScheme.background,
                                bottomBar = {
                                    NavigationBar(
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        tonalElevation = 2.dp
                                    ) {
                                        OurlyTab.entries.forEach { tab ->
                                            val selected = selectedTab == tab
                                            NavigationBarItem(
                                                selected = selected,
                                                onClick = { selectedTab = tab },
                                                icon = {
                                                    Icon(
                                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                        contentDescription = tab.label
                                                    )
                                                },
                                                label = {
                                                    Text(
                                                        text = tab.label,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        maxLines = 1
                                                    )
                                                },
                                                colors = NavigationBarItemDefaults.colors(
                                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                                ),
                                                modifier = Modifier.testTag(tab.tag)
                                            )
                                        }
                                    }
                                }
                            ) { innerPadding ->
                                val contentModifier = if (selectedTab == OurlyTab.HOME) {
                                    Modifier.fillMaxSize().padding(bottom = innerPadding.calculateBottomPadding())
                                } else {
                                    Modifier.fillMaxSize().padding(innerPadding)
                                }
                                tabContent(contentModifier)
                            }
                        }
                    }
                }
            }
        }
    }
}
