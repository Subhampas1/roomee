import re

with open('/app/applet/app/src/main/java/com/example/ui/screens/ProfileScreen.kt', 'r') as f:
    content = f.read()

# Add missing imports
if 'import com.example.data.VisitRequest' not in content:
    content = content.replace('import com.example.viewmodel.StayFinderViewModel', 'import com.example.viewmodel.StayFinderViewModel\nimport com.example.data.VisitRequest')

if 'import androidx.compose.foundation.lazy.items' not in content:
    content = content.replace('import androidx.compose.foundation.lazy.LazyColumn', 'import androidx.compose.foundation.lazy.LazyColumn\nimport androidx.compose.foundation.lazy.items')

# Inject visitRequests to ProfileScreen
sig_old = 'fun ProfileScreen(viewModel: StayFinderViewModel, onLogout: () -> Unit) {'
sig_new = 'fun ProfileScreen(viewModel: StayFinderViewModel, onLogout: () -> Unit) {\n    val visitRequests by viewModel.visitRequests.collectAsStateWithLifecycle()'
content = content.replace(sig_old, sig_new)

# Insert the "Recent Bookings" section in the LazyColumn for logged-in users
# We'll put it right after Contact Info (item)
target_contact_end = """                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column {
                        ProfileInfoRow(icon = Icons.Default.Email, label = "Email", value = userEmail)
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        ProfileInfoRow(icon = Icons.Default.Phone, label = "Phone", value = userPhone)
                    }
                }
            }"""

bookings_section = """
            // Recent Bookings
            if (visitRequests.isNotEmpty()) {
                item {
                    Text(
                        text = "Recent Bookings",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                items(visitRequests.take(3)) { request ->
                    VisitRequestSummaryCard(request = request)
                }
                if (visitRequests.size > 3) {
                    item {
                        Text(
                            text = "View all bookings in the Bookings tab",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    }
                }
            }
"""

if target_contact_end in content:
    content = content.replace(target_contact_end, target_contact_end + "\n" + bookings_section)
else:
    print("Could not find target_contact_end block!")

# Add VisitRequestSummaryCard Composable
summary_card = """
@Composable
fun VisitRequestSummaryCard(request: VisitRequest) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = request.propertyTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                
                val statusColor = when (request.status) {
                    "Accepted" -> androidx.compose.ui.graphics.Color(0xFF4CAF50)
                    "Rejected" -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                
                Text(
                    text = request.status,
                    style = MaterialTheme.typography.labelMedium,
                    color = statusColor,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "Date: ${request.date}",
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}
"""

content = content + "\n" + summary_card

with open('/app/applet/app/src/main/java/com/example/ui/screens/ProfileScreen.kt', 'w') as f:
    f.write(content)

print("Profile patched!")
