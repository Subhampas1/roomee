import re

with open('/app/applet/app/src/main/java/com/example/viewmodel/RoomeeViewModel.kt', 'r') as f:
    content = f.read()

content = content.replace('kotlinx.coroutines.flow.callbackFlow {', 'kotlinx.coroutines.flow.callbackFlow<UserProfile?> {')
if 'import kotlinx.coroutines.channels.awaitClose' not in content:
    content = content.replace('import kotlinx.coroutines.flow.flatMapLatest', 'import kotlinx.coroutines.flow.flatMapLatest\nimport kotlinx.coroutines.channels.awaitClose')

with open('/app/applet/app/src/main/java/com/example/viewmodel/RoomeeViewModel.kt', 'w') as f:
    f.write(content)
