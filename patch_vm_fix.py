import re

with open('/app/applet/app/src/main/java/com/example/viewmodel/RoomeeViewModel.kt', 'r') as f:
    content = f.read()

# Remove seed data logic
seed_data_logic = r'\s*// Seed data if empty\s*viewModelScope\.launch \{\s*repository\.allListings\.collect \{ current ->\s*if \(current\.isEmpty\(\)\) \{\s*repository\.insertSeedData\(mockListings\)\s*\}\s*\}\s*\}'
content = re.sub(seed_data_logic, '', content)

# Add await import if not present
if 'import kotlinx.coroutines.tasks.await' not in content:
    content = content.replace('import kotlinx.coroutines.launch\n', 'import kotlinx.coroutines.launch\nimport kotlinx.coroutines.tasks.await\n')

# Fix kotlinx.coroutines.tasks.await() syntax since await is an extension function
# Wait, fileRef.putFile(uri).await() is the correct syntax if await is imported.
# It currently has fileRef.putFile(uri).kotlinx.coroutines.tasks.await() which is invalid kotlin syntax for extension functions.
# I will fix it by replacing `.kotlinx.coroutines.tasks.await()` with `.await()`
content = content.replace('.kotlinx.coroutines.tasks.await()', '.await()')

with open('/app/applet/app/src/main/java/com/example/viewmodel/RoomeeViewModel.kt', 'w') as f:
    f.write(content)
