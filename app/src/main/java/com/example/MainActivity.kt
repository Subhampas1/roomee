@file:OptIn(ExperimentalSharedTransitionApi::class)
package com.example

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.components.InternetRequiredDialog
import com.example.ui.components.OfflineStatusBanner
import com.example.ui.components.openNetworkSettings
import com.example.ui.screens.AddPropertyScreen
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.BookingsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.PropertyDetailsScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.utils.ThemePreference
import com.example.viewmodel.RoomeeViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: RoomeeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Protect against tapjacking without blocking emulator/preview screen streaming
        window.decorView.filterTouchesWhenObscured = true

        enableEdgeToEdge()
        setContent {
            val themePref by viewModel.themePreference.collectAsStateWithLifecycle()
            val isDark = when (themePref) {
                ThemePreference.SYSTEM -> isSystemInDarkTheme()
                ThemePreference.LIGHT -> false
                ThemePreference.DARK -> true
            }
            MyApplicationTheme(darkTheme = isDark) {
                RoomeeApp(viewModel)
            }
        }
    }
}

@Composable
fun RoomeeApp(viewModel: RoomeeViewModel) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val userRole by viewModel.userRole.collectAsStateWithLifecycle()
    val pendingBookingsCount by viewModel.pendingBookingsCount.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var offlineDialogDismissed by remember { mutableStateOf(false) }

    LaunchedEffect(isOnline) {
        if (isOnline) {
            offlineDialogDismissed = false
        }
    }

    val navigateToTab: (String) -> Unit = { route ->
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

    Scaffold(
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                NavigationBarItem(
                    selected = currentRoute == "home",
                    onClick = {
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
                        Icon(
                            imageVector = if (currentRoute == "home") Icons.Filled.Home else Icons.Outlined.Home,
                            contentDescription = "Home"
                        )
                    },
                    label = { Text("Explore") }
                )
                NavigationBarItem(
                    selected = currentRoute == "bookings",
                    onClick = { navigateToTab("bookings") },
                    icon = {
                        BadgedBox(
                            badge = {
                                if (pendingBookingsCount > 0) {
                                    Badge {
                                        Text(if (pendingBookingsCount > 9) "9+" else "$pendingBookingsCount")
                                    }
                                }
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Filled.List, contentDescription = "Bookings")
                        }
                    },
                    label = { Text("Bookings") }
                )
                if (userRole == "Admin") {
                    NavigationBarItem(
                        selected = currentRoute == "admin",
                        onClick = { navigateToTab("admin") },
                        icon = {
                            Icon(
                                imageVector = if (currentRoute == "admin") Icons.Filled.Security else Icons.Outlined.Security,
                                contentDescription = "Admin"
                            )
                        },
                        label = { Text("Admin") }
                    )
                }
                if (userRole == "Room Lister" || userRole == "Admin") {
                    NavigationBarItem(
                        selected = currentRoute == "add",
                        onClick = { navigateToTab("add") },
                        icon = {
                            Icon(
                                imageVector = if (currentRoute == "add") Icons.Filled.AddCircle else Icons.Outlined.AddCircleOutline,
                                contentDescription = "List"
                            )
                        },
                        label = { Text("List") }
                    )
                }
                NavigationBarItem(
                    selected = currentRoute == "profile",
                    onClick = { navigateToTab("profile") },
                    icon = {
                        Icon(
                            imageVector = if (currentRoute == "profile") Icons.Filled.Person else Icons.Outlined.Person,
                            contentDescription = "Profile"
                        )
                    },
                    label = { Text("Profile") }
                )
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
                            navigateToTab("admin")
                        },
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedVisibilityScope = this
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
                }
                composable(
                    route = "details/{propertyId}",
                    arguments = listOf(navArgument("propertyId") { type = NavType.StringType })
                ) { backStackEntry ->
                    val rawId = backStackEntry.arguments?.getString("propertyId") ?: return@composable
                    val propertyId = Uri.decode(rawId)
                    PropertyDetailsScreen(
                        propertyId = propertyId,
                        viewModel = viewModel,
                        onBack = { navController.navigateUp() },
                        onViewBookings = { navigateToTab("bookings") },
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
                            navigateToTab("admin")
                        },
                        onNavigateToBookings = {
                            navigateToTab("bookings")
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
