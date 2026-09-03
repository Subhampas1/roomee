with open('/app/applet/app/src/main/java/com/example/ui/screens/HomeScreen.kt', 'r') as f:
    content = f.read()

import re
# 1. Remove var showMap ...
content = re.sub(r'\s*var showMap by remember \{ mutableStateOf\(false\) \}', '', content)

# 2. Remove IconButton
toggle_icon = """                    IconButton(onClick = { showMap = !showMap }) {
                        Icon(
                            if (showMap) Icons.AutoMirrored.Filled.List else Icons.Default.Map,
                            contentDescription = "Toggle Map",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }"""
content = content.replace(toggle_icon, "")

# 3. Replace AnimatedContent with Box
animated_block = """            AnimatedContent(
                targetState = showMap,
                label = "MapListToggle",
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) { isMap ->
                if (isMap) {
                    MapViewScreen(
                        listings = listings,
                        modifier = Modifier.fillMaxSize().padding(top = 8.dp)
                    )
                } else {"""
                
box_block = """            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {"""
content = content.replace(animated_block, box_block)

# Remove the extra closing braces.
# Previously it ended with:
#                     }
#                 }
#             }
#         }
#     }
# We need to remove one level of nesting (the "else {" and the "AnimatedContent {")
# But it's easier to just find the exact block end.
end_block = """                        }
                    }
                }
            }
        }
    }
    
    if (showFilters) {"""

new_end_block = """                        }
                    }
                }
            }
        }
    
    if (showFilters) {"""
content = content.replace(end_block, new_end_block)

with open('/app/applet/app/src/main/java/com/example/ui/screens/HomeScreen.kt', 'w') as f:
    f.write(content)

