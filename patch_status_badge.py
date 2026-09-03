import re

def replace_in_file(filepath):
    with open(filepath, 'r') as f:
        content = f.read()

    # Import StatusBadge
    if 'import com.example.ui.components.StatusBadge' not in content:
        content = content.replace('import androidx.compose.material3.*', 'import androidx.compose.material3.*\nimport com.example.ui.components.StatusBadge')

    # Target block in both files
    target_block = """                val statusColor = when (request.status) {
                    "Accepted" -> androidx.compose.ui.graphics.Color(0xFF4CAF50)
                    "Rejected" -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                
                Text(
                    text = request.status,
                    style = MaterialTheme.typography.labelMedium,
                    color = statusColor,
                    fontWeight = FontWeight.Bold
                )"""

    new_block = """                StatusBadge(status = request.status)"""
    
    # Let's handle different possible whitespace formatting using regex, or just exact replace.
    content = re.sub(
        r'val statusColor = when \(request\.status\) \{.*?Text\(\s*text = request\.status,\s*style = MaterialTheme\.typography\.labelMedium,\s*color = statusColor,\s*fontWeight = FontWeight\.Bold\s*\)',
        'StatusBadge(status = request.status)',
        content,
        flags=re.DOTALL
    )

    with open(filepath, 'w') as f:
        f.write(content)

replace_in_file('/app/applet/app/src/main/java/com/example/ui/screens/ProfileScreen.kt')
replace_in_file('/app/applet/app/src/main/java/com/example/ui/screens/BookingsScreen.kt')

print("Status badge replaced in files.")
