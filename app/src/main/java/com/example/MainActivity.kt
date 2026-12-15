@file:OptIn(ExperimentalSharedTransitionApi::class)
package com.example

import android.Manifest
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.components.AnimatedActionIcon
import com.example.ui.components.InternetRequiredDialog
import com.example.ui.components.OfflineStatusBanner
import com.example.ui.components.openNetworkSettings
import com.example.ui.components.rememberRoomeeHaptics
import android.content.Intent
import com.example.notifications.RoomeeNotificationHelper
import com.example.ui.screens.AddPropertyScreen
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.BookingsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.InteractiveOnboardingScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.PropertyDetailsScreen
import com.example.ui.screens.RoomeeSplashScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.utils.AppLanguages
import com.example.utils.LocationUtils
import com.example.utils.ProvideAppLocale
import com.example.utils.ThemePreference
import com.example.viewmodel.RoomeeViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: RoomeeViewModel by viewModels()

    private var latestLaunchIntent by mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Protect against tapjacking without blocking emulator/preview screen streaming
        window.decorView.filterTouchesWhenObscured = true
        latestLaunchIntent = intent

        enableEdgeToEdge()
        setContent {
            var showSplash by rememberSaveable { mutableStateOf(true) }
            var viewModelReady by remember { mutableStateOf(false) }

            LaunchedEffect(Unit) {
                kotlinx.coroutines.yield()
                // Instantiate RoomeeViewModel after the splash screen renders its first frame
                viewModel
                viewModelReady = true
            }

            val themePref by if (viewModelReady) {
                viewModel.themePreference.collectAsStateWithLifecycle()
            } else {
                remember { mutableStateOf(ThemePreference.SYSTEM) }
            }
            val preferredLanguage by if (viewModelReady) {
                viewModel.preferredLanguage.collectAsStateWithLifecycle()
            } else {
                remember { mutableStateOf(AppLanguages.ENGLISH) }
            }
            val preferencesLoaded by if (viewModelReady) {
                viewModel.preferencesLoaded.collectAsStateWithLifecycle()
            } else {
                remember { mutableStateOf(false) }
            }
            val isDataLoading by if (viewModelReady) {
                viewModel.isLoading.collectAsStateWithLifecycle()
            } else {
                remember { mutableStateOf(true) }
            }
            val hasCompletedOnboarding by if (viewModelReady) {
                viewModel.hasCompletedOnboarding.collectAsStateWithLifecycle()
            } else {
                remember { mutableStateOf(true) }
            }
            val isSplashReadyToDismiss = viewModelReady && preferencesLoaded && !isDataLoading
            val isDark = when (themePref) {
                ThemePreference.SYSTEM -> isSystemInDarkTheme()
                ThemePreference.LIGHT -> false
                ThemePreference.DARK -> true
            }
            DisposableEffect(isDark, showSplash) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
                    navigationBarStyle = if (isDark || showSplash) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    }
                )
                onDispose {}
            }
            MyApplicationTheme(darkTheme = isDark) {
                ProvideAppLocale(preferredLanguage = preferredLanguage) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (viewModelReady && preferencesLoaded) {
                            if (!hasCompletedOnboarding) {
                                InteractiveOnboardingScreen(
                                    viewModel = viewModel,
                                    onFinishOnboarding = {}
                                )
                            } else {
                                RoomeeApp(
                                    viewModel = viewModel,
                                    launchIntent = latestLaunchIntent,
                                    canPromptStartupPermissions = !showSplash
                                )
                            }
                        }

                        if (showSplash) {
                            RoomeeSplashScreen(
                                onSplashFinished = {
                                    viewModel
                                    viewModelReady = true
                                    showSplash = false
                                },
                                displayDurationMs = 900L,
                                isReadyToDismiss = isSplashReadyToDismiss
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        latestLaunchIntent = intent
    }
}

@Composable
fun RoomeeApp(
    viewModel: RoomeeViewModel,
    launchIntent: Intent? = null,
    canPromptStartupPermissions: Boolean = true
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val userRole by viewModel.userRole.collectAsStateWithLifecycle()
    val pendingBookingsCount by viewModel.pendingBookingsCount.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val currentUserEmail by viewModel.currentUserEmail.collectAsStateWithLifecycle()
    val currentUserProfile by viewModel.currentUserProfile.collectAsStateWithLifecycle()
    val isVerifiedAdmin = !currentUserEmail.isNullOrBlank() &&
        userRole.equals("Admin", ignoreCase = true) &&
        currentUserProfile?.role.equals("Admin", ignoreCase = true)
    val context = LocalContext.current
    val haptics = rememberRoomeeHaptics()
    var offlineDialogDismissed by remember { mutableStateOf(false) }
    var askedStartupPermissions by remember { mutableStateOf(false) }

    val startupPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results[Manifest.permission.POST_NOTIFICATIONS] == true) {
            RoomeeNotificationHelper.createNotificationChannels(context)
            viewModel.syncPushRegistrations()
        }
        if (LocationUtils.hasLocationPermission(context)) {
            viewModel.autoSelectDistrictFromLocation(force = false)
        }
    }

    LaunchedEffect(canPromptStartupPermissions) {
        if (!canPromptStartupPermissions) return@LaunchedEffect
        if (RoomeeNotificationHelper.hasNotificationPermission(context)) {
            RoomeeNotificationHelper.createNotificationChannels(context)
            viewModel.syncPushRegistrations()
        }
        val hasSavedCity = viewModel.hasSavedDistrict()
        if (LocationUtils.hasLocationPermission(context) && !hasSavedCity) {
            viewModel.autoSelectDistrictFromLocation(force = false)
        }
        if (!askedStartupPermissions) {
            askedStartupPermissions = true
            val missingPermissions = buildList {
                if (!RoomeeNotificationHelper.hasNotificationPermission(context) &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                ) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
                if (!LocationUtils.hasLocationPermission(context) && !hasSavedCity) {
                    add(Manifest.permission.ACCESS_COARSE_LOCATION)
                }
            }
            if (missingPermissions.isNotEmpty()) {
                runCatching {
                    startupPermissionsLauncher.launch(missingPermissions.toTypedArray())
                }
            }
        }
    }

    LaunchedEffect(isOnline) {
        if (isOnline) {
            offlineDialogDismissed = false
        }
    }

    val navigateToTab: (String) -> Unit = { route ->
        haptics.tap()
        if (currentRoute != route) {
            navController.navigate(route) {
                popUpTo("home") {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    LaunchedEffect(launchIntent, currentUserEmail, currentRoute) {
        if (currentRoute == null) return@LaunchedEffect
        val target = launchIntent?.getStringExtra(RoomeeNotificationHelper.EXTRA_NAV_TARGET)
            ?: return@LaunchedEffect
        val notifId = launchIntent.getStringExtra(RoomeeNotificationHelper.EXTRA_NOTIFICATION_ID).orEmpty()
        if (notifId.isNotBlank() && notifId.length <= 128 && !notifId.contains("/")) {
            viewModel.markNotificationRead(notifId)
        }
        when (target) {
            RoomeeNotificationHelper.NAV_BOOKINGS -> {
                if (!currentUserEmail.isNullOrBlank()) {
                    navigateToTab("bookings")
                } else {
                    navigateToTab("home")
                }
            }
            RoomeeNotificationHelper.NAV_NOTIFICATIONS -> {
                navController.navigate("notifications") { launchSingleTop = true }
            }
            RoomeeNotificationHelper.NAV_PROPERTY -> {
                val propId = launchIntent.getStringExtra(RoomeeNotificationHelper.EXTRA_PROPERTY_ID)?.trim().orEmpty()
                val isSafePropId = propId.isNotBlank() &&
                    propId.length <= 128 &&
                    !propId.contains("/") &&
                    !propId.contains("..") &&
                    !propId.contains("?") &&
                    !propId.contains("#")
                val rawOpenChat = launchIntent.getBooleanExtra(RoomeeNotificationHelper.EXTRA_OPEN_CHAT, false)
                val openChat = rawOpenChat && !currentUserEmail.isNullOrBlank()
                val rawFinderEmail = launchIntent.getStringExtra(RoomeeNotificationHelper.EXTRA_FINDER_EMAIL)
                    ?.trim()
                    ?.lowercase()
                    .orEmpty()
                val safeFinderEmail = if (
                    openChat &&
                    rawFinderEmail.length <= 254 &&
                    !rawFinderEmail.contains("/") &&
                    !rawFinderEmail.contains("..") &&
                    !rawFinderEmail.any { it.isWhitespace() }
                ) {
                    rawFinderEmail
                } else {
                    ""
                }
                if (isSafePropId) {
                    navController.navigate(
                        "details/${Uri.encode(propId)}?openChat=$openChat&finderEmail=${Uri.encode(safeFinderEmail)}"
                    ) { launchSingleTop = true }
                }
            }
        }
        launchIntent.removeExtra(RoomeeNotificationHelper.EXTRA_NAV_TARGET)
    }

    Scaffold(
        bottomBar = {
            Column {
                androidx.compose.material3.HorizontalDivider(
                    thickness = androidx.compose.ui.unit.Dp.Hairline,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = androidx.compose.ui.unit.Dp(0f)
                ) {
                NavigationBarItem(
                    selected = currentRoute == "home",
                    onClick = {
                        haptics.tap()
                        navController.navigate("home") {
                            popUpTo("home") {
                                inclusive = false
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    icon = {
                        AnimatedActionIcon(triggerKey = currentRoute == "home", tiltDegrees = 0f) {
                            Icon(
                                imageVector = if (currentRoute == "home") Icons.Filled.Home else Icons.Outlined.Home,
                                contentDescription = stringResource(R.string.nav_explore)
                            )
                        }
                    },
                    label = { Text(stringResource(R.string.nav_explore)) }
                )
                NavigationBarItem(
                    selected = currentRoute == "bookings",
                    onClick = { navigateToTab("bookings") },
                    icon = {
                        AnimatedActionIcon(triggerKey = currentRoute == "bookings", tiltDegrees = 0f) {
                            BadgedBox(
                                badge = {
                                    if (pendingBookingsCount > 0) {
                                        Badge {
                                            Text(if (pendingBookingsCount > 9) "9+" else "$pendingBookingsCount")
                                        }
                                    }
                                }
                            ) {
                                Icon(Icons.AutoMirrored.Filled.List, contentDescription = stringResource(R.string.nav_bookings))
                            }
                        }
                    },
                    label = { Text(stringResource(R.string.nav_bookings)) }
                )
                if (isVerifiedAdmin) {
                    NavigationBarItem(
                        selected = currentRoute == "admin",
                        onClick = { navigateToTab("admin") },
                        icon = {
                            AnimatedActionIcon(triggerKey = currentRoute == "admin", tiltDegrees = 0f) {
                                Icon(
                                    imageVector = if (currentRoute == "admin") Icons.Filled.Security else Icons.Outlined.Security,
                                    contentDescription = stringResource(R.string.nav_admin)
                                )
                            }
                        },
                        label = { Text(stringResource(R.string.nav_admin)) }
                    )
                }
                if (userRole == "Room Lister" || isVerifiedAdmin) {
                    NavigationBarItem(
                        selected = currentRoute == "add",
                        onClick = { navigateToTab("add") },
                        icon = {
                            AnimatedActionIcon(triggerKey = currentRoute == "add", tiltDegrees = 0f) {
                                Icon(
                                    imageVector = if (currentRoute == "add") Icons.Filled.AddCircle else Icons.Outlined.AddCircleOutline,
                                    contentDescription = stringResource(R.string.nav_list)
                                )
                            }
                        },
                        label = { Text(stringResource(R.string.nav_list)) }
                    )
                }
                NavigationBarItem(
                    selected = currentRoute == "profile",
                    onClick = { navigateToTab("profile") },
                    icon = {
                        AnimatedActionIcon(triggerKey = currentRoute == "profile", tiltDegrees = 0f) {
                            Icon(
                                imageVector = if (currentRoute == "profile") Icons.Filled.Person else Icons.Outlined.Person,
                                contentDescription = stringResource(R.string.nav_profile)
                            )
                        }
                    },
                    label = { Text(stringResource(R.string.nav_profile)) }
                )
            }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
                .consumeWindowInsets(PaddingValues(bottom = innerPadding.calculateBottomPadding()))
        ) {
            AnimatedVisibility(
                visible = !isOnline,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                OfflineStatusBanner(
                    onRetry = { viewModel.refreshConnectivity() },
                    onOpenSettings = { openNetworkSettings(context) }
                )
            }

            SharedTransitionLayout(modifier = Modifier.weight(1f)) {
                NavHost(
                    navController = navController,
                    startDestination = "home",
                    enterTransition = { fadeIn(tween(220)) + slideInHorizontally(tween(220)) { it / 12 } },
                    exitTransition = { fadeOut(tween(180)) },
                    popEnterTransition = { fadeIn(tween(200)) },
                    popExitTransition = { fadeOut(tween(180)) + slideOutHorizontally(tween(200)) { it / 12 } }
                ) {
                composable("home") {
                    HomeScreen(
                        viewModel = viewModel,
                        onPropertyClick = { propertyId ->
                            if (propertyId.isNotBlank()) {
                                navController.navigate("details/${Uri.encode(propertyId)}") {
                                    launchSingleTop = true
                                }
                            }
                        },
                        onAddPropertyClick = {
                            navController.navigate("add") { launchSingleTop = true }
                        },
                        onNavigateToAdmin = {
                            if (isVerifiedAdmin) navigateToTab("admin")
                        },
                        onNavigateToNotifications = {
                            navController.navigate("notifications") { launchSingleTop = true }
                        },
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedVisibilityScope = this
                    )
                }
                composable("notifications") {
                    NotificationsScreen(
                        viewModel = viewModel,
                        onBack = { navController.navigateUp() },
                        onOpenProperty = { propertyId, openChat, finderEmail ->
                            if (propertyId.isNotBlank()) {
                                navController.navigate(
                                    "details/${Uri.encode(propertyId)}?openChat=$openChat&finderEmail=${Uri.encode(finderEmail)}"
                                ) { launchSingleTop = true }
                            }
                        },
                        onOpenBookings = {
                            navigateToTab("bookings")
                        }
                    )
                }
                composable("bookings") {
                    BookingsScreen(
                        viewModel = viewModel,
                        onExploreClick = { navigateToTab("home") },
                        onPropertyClick = { propertyId ->
                            if (propertyId.isNotBlank()) {
                                navController.navigate("details/${Uri.encode(propertyId)}") {
                                    launchSingleTop = true
                                }
                            }
                        }
                    )
                }
                composable("admin") {
                    if (isVerifiedAdmin) {
                        AdminDashboardScreen(
                            viewModel = viewModel,
                            onBack = {
                                navController.navigate("home") {
                                    popUpTo("home") { inclusive = false }
                                    launchSingleTop = true
                                }
                            },
                            onNavigateToAddProperty = {
                                navController.navigate("add") { launchSingleTop = true }
                            },
                            onNavigateToPropertyDetails = { propertyId ->
                                if (propertyId.isNotBlank()) {
                                    navController.navigate("details/${Uri.encode(propertyId)}") {
                                        launchSingleTop = true
                                    }
                                }
                            }
                        )
                    } else {
                        LaunchedEffect(Unit) {
                            navController.navigate("home") {
                                popUpTo("home") { inclusive = false }
                                launchSingleTop = true
                            }
                        }
                    }
                }
                composable(
                    route = "details/{propertyId}?openChat={openChat}&finderEmail={finderEmail}",
                    arguments = listOf(
                        navArgument("propertyId") { type = NavType.StringType },
                        navArgument("openChat") {
                            type = NavType.BoolType
                            defaultValue = false
                        },
                        navArgument("finderEmail") {
                            type = NavType.StringType
                            defaultValue = ""
                        }
                    )
                ) { backStackEntry ->
                    val rawId = backStackEntry.arguments?.getString("propertyId") ?: return@composable
                    val propertyId = Uri.decode(rawId)
                    val openChat = backStackEntry.arguments?.getBoolean("openChat") ?: false
                    val rawFinder = backStackEntry.arguments?.getString("finderEmail").orEmpty()
                    PropertyDetailsScreen(
                        propertyId = propertyId,
                        viewModel = viewModel,
                        onBack = { navController.navigateUp() },
                        onViewBookings = { navigateToTab("bookings") },
                        autoOpenChat = openChat,
                        initialChatFinderEmail = Uri.decode(rawFinder),
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedVisibilityScope = this
                    )
                }
                composable("add") {
                    AddPropertyScreen(
                        viewModel = viewModel,
                        onBack = { navController.navigateUp() }
                    )
                }
                composable("profile") {
                    ProfileScreen(
                        viewModel = viewModel,
                        onLogout = { viewModel.logout() },
                        onNavigateToAdmin = {
                            if (isVerifiedAdmin) navigateToTab("admin")
                        },
                        onNavigateToBookings = {
                            navigateToTab("bookings")
                        },
                        onNavigateToNotifications = {
                            navController.navigate("notifications") { launchSingleTop = true }
                        }
                    )
                }
            }
        }
        }

        if (!isOnline && !offlineDialogDismissed) {
            InternetRequiredDialog(
                onRetry = { viewModel.refreshConnectivity() },
                onOpenSettings = { openNetworkSettings(context) },
                onDismiss = { offlineDialogDismissed = true }
            )
        }
    }
}
