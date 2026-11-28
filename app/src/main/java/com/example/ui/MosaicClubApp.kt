package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.data.auth.signOut
import com.example.data.repository.ClubRepository
import com.example.ui.components.MemberMonogramAvatar
import com.example.ui.components.StatusPill
import com.example.ui.screens.AdminScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DirectoryScreen
import com.example.ui.screens.EventsScreen
import com.example.ui.screens.GalleryScreen
import com.example.ui.screens.MapScreen
import com.example.ui.theme.SaffronContainer
import com.example.ui.theme.SaffronDeep
import com.example.ui.viewmodel.ClubViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private data class ClubDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val BaseDestinations = listOf(
    ClubDestination("events", "Events", Icons.Filled.Event, Icons.Outlined.Event),
    ClubDestination("directory", "Directory", Icons.Filled.Groups, Icons.Outlined.Groups),
    ClubDestination("gallery", "Gallery", Icons.Filled.Collections, Icons.Outlined.Collections),
    ClubDestination("map", "Map", Icons.Filled.Place, Icons.Outlined.Place)
)

private val AdminDestination = ClubDestination(
    route = "admin",
    label = "Admin",
    selectedIcon = Icons.Filled.AdminPanelSettings,
    unselectedIcon = Icons.Outlined.AdminPanelSettings
)

@Composable
fun MosaicClubApp(auth: FirebaseAuth = Firebase.auth) {
    var currentUser by remember { mutableStateOf(auth.currentUser) }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedClubShell(
                currentUserId = user.uid,
                currentUserName = user.displayName ?: "Club Member",
                currentUserEmail = user.email ?: ""
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedClubShell(
    currentUserId: String,
    currentUserName: String,
    currentUserEmail: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: ClubViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                ClubViewModel(
                    repository = ClubRepository(db),
                    currentUserId = currentUserId,
                    currentUserName = currentUserName,
                    currentUserEmail = currentUserEmail
                )
            }
        }
    )

    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val membersState by viewModel.membersState.collectAsStateWithLifecycle()
    val spotsState by viewModel.spotsState.collectAsStateWithLifecycle()
    val eventsState by viewModel.eventsState.collectAsStateWithLifecycle()
    val galleryState by viewModel.galleryState.collectAsStateWithLifecycle()
    val myRegistrationsState by viewModel.myRegistrationsState.collectAsStateWithLifecycle()
    val myMemberRequestState by viewModel.myMemberRequestState.collectAsStateWithLifecycle()
    val adminRequestsState by viewModel.adminMemberRequestsState.collectAsStateWithLifecycle()
    val adminAllRegistrationsState by viewModel.adminAllRegistrationsState.collectAsStateWithLifecycle()
    val isActionInProgress by viewModel.isActionInProgress.collectAsStateWithLifecycle()
    val focusedSpotId by viewModel.focusedSpotId.collectAsStateWithLifecycle()
    val userLocation by viewModel.userLocation.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.snackbarMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val destinations = remember(isAdmin) {
        if (isAdmin) BaseDestinations + AdminDestination else BaseDestinations
    }
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    var showAccountMenu by remember { mutableStateOf(false) }

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Amader Club", style = MaterialTheme.typography.headlineSmall)
                            if (isAdmin) {
                                StatusPill(
                                    label = "Admin",
                                    containerColor = SaffronContainer,
                                    contentColor = SaffronDeep
                                )
                            }
                        }
                    },
                    actions = {
                        Box {
                            IconButton(
                                onClick = { showAccountMenu = true },
                                modifier = Modifier.testTag("profile_menu_button")
                            ) {
                                MemberMonogramAvatar(
                                    name = currentUserName,
                                    circle = if (isAdmin) "Leadership" else "Crafts & Arts",
                                    size = 34.dp
                                )
                            }
                            DropdownMenu(
                                expanded = showAccountMenu,
                                onDismissRequest = { showAccountMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(currentUserName, style = MaterialTheme.typography.titleSmall)
                                            if (currentUserEmail.isNotBlank()) {
                                                Text(
                                                    currentUserEmail,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    },
                                    onClick = { showAccountMenu = false }
                                )
                                DropdownMenuItem(
                                    text = { Text("Sign out") },
                                    leadingIcon = {
                                        Icon(
                                            Icons.AutoMirrored.Filled.Logout,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    onClick = {
                                        showAccountMenu = false
                                        signOut(credentialManager = credentialManager, scope = scope)
                                    }
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        windowInsets = WindowInsets(0, 0, 0, 0).let {
                            androidx.compose.material3.NavigationBarDefaults.windowInsets
                        }
                    ) {
                        destinations.forEach { dest ->
                            val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(dest.route) },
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
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        destinations.forEach { dest ->
                            val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag("rail_${dest.route}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = "events",
                        modifier = Modifier
                            .widthIn(max = 900.dp)
                            .fillMaxSize()
                    ) {
                        composable("events") {
                            EventsScreen(
                                eventsState = eventsState,
                                spotsState = spotsState,
                                registrationsState = myRegistrationsState,
                                isAdmin = isAdmin,
                                isActionInProgress = isActionInProgress,
                                onRegister = { event, guests -> viewModel.registerForEvent(event, guests) },
                                onCancelRegistration = { event -> viewModel.cancelRegistration(event) },
                                onOpenSpotOnMap = { spotId ->
                                    viewModel.setFocusedSpot(spotId)
                                    navigateToTab("map")
                                },
                                onCreateEvent = { title, cat, desc, spot, dateLabel, days, cap, cover, onDone ->
                                    viewModel.createEvent(title, cat, desc, spot, dateLabel, days, cap, cover, onDone)
                                }
                            )
                        }
                        composable("directory") {
                            DirectoryScreen(
                                membersState = membersState,
                                myRequestState = myMemberRequestState,
                                currentUserId = currentUserId,
                                currentUserName = currentUserName,
                                isAdmin = isAdmin,
                                isActionInProgress = isActionInProgress,
                                onSubmitJoinRequest = { name, circle, specialty, motivation, onDone ->
                                    viewModel.submitMemberRequest(name, circle, specialty, motivation, onDone)
                                }
                            )
                        }
                        composable("gallery") {
                            GalleryScreen(
                                galleryState = galleryState,
                                currentUserId = currentUserId,
                                isAdmin = isAdmin,
                                isActionInProgress = isActionInProgress,
                                onShareItem = { title, cap, type, key, url, evtTitle, actDate, dur, onDone ->
                                    viewModel.shareGalleryItem(title, cap, type, key, url, evtTitle, actDate, dur, onDone)
                                },
                                onDeleteItem = { item -> viewModel.deleteGalleryItem(item) }
                            )
                        }
                        composable("map") {
                            MapScreen(
                                spotsState = spotsState,
                                eventsState = eventsState,
                                focusedSpotId = focusedSpotId,
                                userLocation = userLocation,
                                isAdmin = isAdmin,
                                isActionInProgress = isActionInProgress,
                                onUpdateUserLocation = { lat, lng -> viewModel.updateUserLocation(lat, lng) },
                                onClearFocusedSpot = { viewModel.setFocusedSpot(null) },
                                onCreateSpot = { name, cat, addr, desc, sched, lat, lng, cap, amenities, onDone ->
                                    viewModel.createClubSpot(name, cat, addr, desc, sched, lat, lng, cap, amenities, onDone)
                                }
                            )
                        }
                        if (isAdmin) {
                            composable("admin") {
                                AdminScreen(
                                    requestsState = adminRequestsState,
                                    eventsState = eventsState,
                                    allRegistrationsState = adminAllRegistrationsState,
                                    membersState = membersState,
                                    isActionInProgress = isActionInProgress,
                                    onReviewRequest = { req, approve, note ->
                                        viewModel.reviewMemberRequest(req, approve, note)
                                    },
                                    onToggleCheckIn = { reg -> viewModel.toggleAttendeeCheckIn(reg) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
