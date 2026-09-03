import re

with open('/app/applet/app/src/main/java/com/example/ui/components/AuthBottomSheet.kt', 'r') as f:
    content = f.read()

target = """                Spacer(modifier = Modifier.height(28.dp))
                
                if (isLoading) {"""

replacement = """                Spacer(modifier = Modifier.height(28.dp))
                
                Text("I am a:", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(8.dp))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = selectedRole == "Room Finder",
                        onClick = { selectedRole = "Room Finder" },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                    ) {
                        Text("Room Finder")
                    }
                    SegmentedButton(
                        selected = selectedRole == "Room Lister",
                        onClick = { selectedRole = "Room Lister" },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                    ) {
                        Text("Room Lister")
                    }
                }
                
                Spacer(modifier = Modifier.height(28.dp))

                if (isLoading) {"""

# Replace in content (handling multiple spaces / newlines slightly more robustly)
content = re.sub(r'Spacer\(modifier = Modifier\.height\(28\.dp\)\)\s*if \(isLoading\) \{', replacement, content)

# But if regex is tricky, let's just do exact string replacement if we know the exact string, or use a more robust regex
import re
content = re.sub(
    r'Spacer\(modifier = Modifier\.height\(28\.dp\)\)\s*if \(isLoading\) \{',
    r'''Spacer(modifier = Modifier.height(28.dp))
                
                Text("I am a:", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(8.dp))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = selectedRole == "Room Finder",
                        onClick = { selectedRole = "Room Finder" },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                    ) {
                        Text("Room Finder")
                    }
                    SegmentedButton(
                        selected = selectedRole == "Room Lister",
                        onClick = { selectedRole = "Room Lister" },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                    ) {
                        Text("Room Lister")
                    }
                }
                
                Spacer(modifier = Modifier.height(28.dp))

                if (isLoading) {''',
    content
)

with open('/app/applet/app/src/main/java/com/example/ui/components/AuthBottomSheet.kt', 'w') as f:
    f.write(content)

print("Auth sheet patched 2.")
