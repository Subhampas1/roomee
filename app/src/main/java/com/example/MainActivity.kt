@file:OptIn(ExperimentalSharedTransitionApi::class)
package com.example

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.screens.AddPropertyScreen
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.PropertyDetailsScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.viewmodel.RoomeeViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

import com.example.ui.screens.CreateProfileScreen
import com.example.data.UserProfile

class MainActivity : ComponentActivity() {
    private val viewModel: RoomeeViewModel by viewModels()

    @OptIn(ExperimentalSharedTransitionApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Add FLAG_SECURE to prevent screenshots, screen recording, and tapjacking
        // This is a professional security measure against unauthorized access and external threats
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )
        
        android.util.Log.d("MainActivity", "App started - Roomee with Email/Password Auth")
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                RoomeeApp(viewModel)
            }
        }
    }
}

@Composable
fun RoomeeApp(viewModel: RoomeeViewModel) {
    val navController = rememberNavController()
    var selectedTab by remember { mutableIntStateOf(0) }
    val userRole by viewModel.userRole.collectAsStateWithLifecycle()

    Scaffold(
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            ) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = {
                        selectedTab = 0
                        navController.navigate("home") { popUpTo("home") { inclusive = true } }
                    },
                    icon = { Icon(Icons.Default.Home, contentDescription = "Home") },
                    label = { Text("Home") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { 
                        selectedTab = 1
                        navController.navigate("bookings") { popUpTo("home") } 
                    },
                    icon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = "Bookings") },
                    label = { Text("Bookings") }
                )
                if (userRole == "Admin") {
                    NavigationBarItem(
                        selected = selectedTab == 2,
                        onClick = { 
                            selectedTab = 2 
                            navController.navigate("admin") { popUpTo("home") } 
                        },
                        icon = { Icon(Icons.Default.Security, contentDescription = "Admin") },
                        label = { Text("Admin") }
                    )
                }
                if (userRole == "Room Lister" || userRole == "Admin") {
                    NavigationBarItem(
                        selected = selectedTab == 3,
                        onClick = { 
                            selectedTab = 3 
                            navController.navigate("add") { popUpTo("home") } 
                        },
                        icon = { Icon(Icons.Default.AddCircle, contentDescription = "List") },
                        label = { Text("List") }
                    )
                }
                NavigationBarItem(
                    selected = selectedTab == 4,
                    onClick = { 
                        selectedTab = 4 
                        navController.navigate("profile") { popUpTo("home") } 
                    },
                    icon = { Icon(Icons.Default.Person, contentDescription = "Profile") },
                    label = { Text("Profile") }
                )
            }
        }
    ) { innerPadding ->
        SharedTransitionLayout {
            NavHost(
                navController = navController, 
                startDestination = "home",
                modifier = Modifier
                    .padding(bottom = innerPadding.calculateBottomPadding())
                    .consumeWindowInsets(PaddingValues(bottom = innerPadding.calculateBottomPadding()))
            ) {
                composable("home") {
                    HomeScreen(
                        viewModel = viewModel,
                        onPropertyClick = { propertyId ->
                            navController.navigate("details/$propertyId")
                        },
                        onAddPropertyClick = {
                            navController.navigate("add")
                        },
                        onNavigateToAdmin = {
                            selectedTab = 2
                            navController.navigate("admin")
                        },
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedVisibilityScope = this
                    )
                }
                composable("bookings") {
                    com.example.ui.screens.BookingsScreen(viewModel = viewModel)
                }
                composable("admin") {
                    AdminDashboardScreen(
                        viewModel = viewModel,
                        onBack = { 
                            selectedTab = 0
                            navController.navigate("home")
                        },
                        onNavigateToAddProperty = {
                            navController.navigate("add")
                        },
                        onNavigateToPropertyDetails = { propertyId ->
                            navController.navigate("details/$propertyId")
                        }
                    )
                }
                composable(
                    route = "details/{propertyId}",
                    arguments = listOf(navArgument("propertyId") { type = NavType.StringType })
                ) { backStackEntry ->
                    val propertyId = backStackEntry.arguments?.getString("propertyId") ?: return@composable
                    PropertyDetailsScreen(
                        propertyId = propertyId,
                        viewModel = viewModel,
                        onBack = { navController.navigateUp() },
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
                            selectedTab = 2
                            navController.navigate("admin")
                        },
                        onNavigateToBookings = {
                            selectedTab = 1
                            navController.navigate("bookings")
                        }
                    )
                }
            }
        }
    }
}
// Refresh
