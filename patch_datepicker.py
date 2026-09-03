import re

with open('/app/applet/app/src/main/java/com/example/ui/screens/PropertyDetailsScreen.kt', 'r') as f:
    content = f.read()

# Add necessary imports
imports = """import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.TextButton
import androidx.compose.foundation.clickable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
"""

# add imports near the top
content = content.replace("import androidx.compose.material3.*", imports + "import androidx.compose.material3.*")

# Replace OutlinedTextField with DateRangePicker logic
target_start = 'OutlinedTextField('
target_end = 'singleLine = true\n                )'
start_idx = content.find(target_start, content.find('if (showBookingSheet) {'))
end_idx = content.find(target_end, start_idx) + len(target_end)

new_picker_logic = """
                var showDatePicker by remember { mutableStateOf(false) }
                val dateRangePickerState = rememberDateRangePickerState()
                
                // Read from State
                val startMillis = dateRangePickerState.selectedStartDateMillis
                val endMillis = dateRangePickerState.selectedEndDateMillis
                
                val dateFormatter = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
                val formattedStart = if (startMillis != null) dateFormatter.format(Date(startMillis)) else "Start Date"
                val formattedEnd = if (endMillis != null) dateFormatter.format(Date(endMillis)) else "End Date"
                
                date = if (startMillis != null && endMillis != null) "$formattedStart - $formattedEnd" else ""

                OutlinedTextField(
                    value = date,
                    onValueChange = {},
                    label = { Text("Select Check-In & Check-Out") },
                    readOnly = true,
                    enabled = false, // disable to force using the picker
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showDatePicker = true },
                    trailingIcon = {
                        Icon(Icons.Default.Event, contentDescription = "Pick Date", modifier = Modifier.clickable { showDatePicker = true })
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        disabledTextColor = MaterialTheme.colorScheme.onSurface,
                        disabledBorderColor = MaterialTheme.colorScheme.outline,
                        disabledLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        disabledTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        disabledPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                )

                if (showDatePicker) {
                    DatePickerDialog(
                        onDismissRequest = { showDatePicker = false },
                        confirmButton = {
                            TextButton(onClick = { showDatePicker = false }) {
                                Text("OK")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showDatePicker = false }) {
                                Text("Cancel")
                            }
                        }
                    ) {
                        DateRangePicker(
                            state = dateRangePickerState,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
"""

if start_idx != -1 and end_idx != -1:
    content = content[:start_idx] + new_picker_logic.strip() + content[end_idx:]
    with open('/app/applet/app/src/main/java/com/example/ui/screens/PropertyDetailsScreen.kt', 'w') as f:
        f.write(content)
    print("Patched successfully")
else:
    print("Could not find OutlinedTextField for date")

