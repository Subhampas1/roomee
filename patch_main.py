with open('/app/applet/app/src/main/java/com/example/MainActivity.kt', 'r') as f:
    content = f.read()

content = content.replace('navArgument("propertyId") { type = NavType.IntType }', 'navArgument("propertyId") { type = NavType.StringType }')
content = content.replace('val propertyId = backStackEntry.arguments?.getInt("propertyId") ?: return@composable', 'val propertyId = backStackEntry.arguments?.getString("propertyId") ?: return@composable')

with open('/app/applet/app/src/main/java/com/example/MainActivity.kt', 'w') as f:
    f.write(content)
