import re

with open('/app/applet/app/src/main/java/com/example/ui/components/AuthBottomSheet.kt', 'r') as f:
    content = f.read()

# We have duplicated blocks.
# Let's find:
dup_block = """                Spacer(modifier = Modifier.height(28.dp))
                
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
                }"""

# Replace two occurrences of dup_block that are separated by something, or just replace dup_block with itself but limit to 1?
# Let's just find the exact duplicate string from the file output and replace it.
exact_dup = """                Spacer(modifier = Modifier.height(28.dp))
                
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
                }"""

single_block = """                Spacer(modifier = Modifier.height(28.dp))
                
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
                }"""

content = content.replace(exact_dup, single_block)

# Actually my exact string might have a slight indentation difference. Let's do regex.
content = re.sub(
    r'(Spacer\(modifier = Modifier\.height\(28\.dp\)\)\s*Text\("I am a:".*?)\s*Spacer\(modifier = Modifier\.height\(28\.dp\)\)\s*Text\("I am a:".*?\}\s*\}\s*',
    r'\1',
    content,
    flags=re.DOTALL
)

with open('/app/applet/app/src/main/java/com/example/ui/components/AuthBottomSheet.kt', 'w') as f:
    f.write(content)

