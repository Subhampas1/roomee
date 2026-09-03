import re

with open('/app/applet/app/src/main/java/com/example/MainActivity.kt', 'r') as f:
    content = f.read()

# Add import for AddCircle
content = content.replace(
    'import androidx.compose.material.icons.filled.Home',
    'import androidx.compose.material.icons.filled.Home\nimport androidx.compose.material.icons.filled.AddCircle'
)

# Insert userRole
target_nav = "val navController = rememberNavController()\n    var selectedTab by remember { mutableIntStateOf(0) }"
new_nav = "val navController = rememberNavController()\n    var selectedTab by remember { mutableIntStateOf(0) }\n    val userRole by viewModel.userRole.collectAsStateWithLifecycle()"
content = content.replace(target_nav, new_nav)

# Insert new NavigationBarItem
nav_items = """                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { 
                        selectedTab = 2 
                        navController.navigate("profile") { popUpTo("home") } 
                    },
                    icon = { Icon(Icons.Default.Person, contentDescription = "Profile") },
                    label = { Text("Profile") }
                )"""

new_nav_items = """                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { 
                        selectedTab = 2 
                        navController.navigate("profile") { popUpTo("home") } 
                    },
                    icon = { Icon(Icons.Default.Person, contentDescription = "Profile") },
                    label = { Text("Profile") }
                )
                if (userRole == "Room Lister") {
                    NavigationBarItem(
                        selected = selectedTab == 3,
                        onClick = { 
                            selectedTab = 3 
                            navController.navigate("add") { popUpTo("home") } 
                        },
                        icon = { Icon(Icons.Default.AddCircle, contentDescription = "List Property") },
                        label = { Text("List Property") }
                    )
                }"""
content = content.replace(nav_items, new_nav_items)

with open('/app/applet/app/src/main/java/com/example/MainActivity.kt', 'w') as f:
    f.write(content)

print("MainActivity patched.")
