import re

with open('/app/applet/app/src/main/java/com/example/ui/screens/PropertyDetailsScreen.kt', 'r') as f:
    content = f.read()

if 'import coil.compose.AsyncImage' not in content:
    content = content.replace("import androidx.compose.ui.graphics.Color", "import androidx.compose.ui.graphics.Color\nimport coil.compose.AsyncImage\nimport androidx.compose.ui.layout.ContentScale")

target = """            // Multiple Scrollable Photos using HorizontalPager
            val pagerState = androidx.compose.foundation.pager.rememberPagerState(pageCount = { 4 })
            Box(modifier = Modifier.fillMaxWidth().height(260.dp)) {
                androidx.compose.foundation.pager.HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    val color = when (page) {
                        0 -> MaterialTheme.colorScheme.primaryContainer
                        1 -> MaterialTheme.colorScheme.secondaryContainer
                        2 -> MaterialTheme.colorScheme.tertiaryContainer
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    }
                    val icon = when (page) {
                        0 -> Icons.Default.Home
                        1 -> Icons.Default.Bed
                        2 -> Icons.Default.Bathtub
                        else -> Icons.Default.Kitchen
                    }
                    val label = when (page) {
                        0 -> "Living Area"
                        1 -> "Bedroom"
                        2 -> "Bathroom"
                        else -> "Kitchen"
                    }
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = color
                    ) {
                        Column(
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(icon, contentDescription = null, modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                        }
                    }
                }"""

new_code = """            // Multiple Scrollable Photos using HorizontalPager
            val images = property.imageUrls.split(",").filter { it.isNotBlank() }
            val pageCount = if (images.isNotEmpty()) images.size else 4
            val pagerState = androidx.compose.foundation.pager.rememberPagerState(pageCount = { pageCount })
            Box(modifier = Modifier.fillMaxWidth().height(260.dp)) {
                androidx.compose.foundation.pager.HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    if (images.isNotEmpty() && page < images.size) {
                        AsyncImage(
                            model = images[page],
                            contentDescription = "Property Photo ${page + 1}",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        val color = when (page) {
                            0 -> MaterialTheme.colorScheme.primaryContainer
                            1 -> MaterialTheme.colorScheme.secondaryContainer
                            2 -> MaterialTheme.colorScheme.tertiaryContainer
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        }
                        val icon = when (page) {
                            0 -> Icons.Default.Home
                            1 -> Icons.Default.Bed
                            2 -> Icons.Default.Bathtub
                            else -> Icons.Default.Kitchen
                        }
                        val label = when (page) {
                            0 -> "Living Area"
                            1 -> "Bedroom"
                            2 -> "Bathroom"
                            else -> "Kitchen"
                        }
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = color
                        ) {
                            Column(
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(icon, contentDescription = null, modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                            }
                        }
                    }
                }"""

content = content.replace(target, new_code)

with open('/app/applet/app/src/main/java/com/example/ui/screens/PropertyDetailsScreen.kt', 'w') as f:
    f.write(content)
