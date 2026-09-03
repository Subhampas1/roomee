package com.example.ui.components

import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialException
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.data.UserProfile
import com.example.viewmodel.RoomeeViewModel
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthBottomSheet(
    viewModel: RoomeeViewModel,
    title: String = "Sign In Required",
    subtitle: String = "Please sign in to continue",
    onDismissRequest: () -> Unit,
    onAuthComplete: () -> Unit
) {
    val email by viewModel.currentUserEmail.collectAsStateWithLifecycle()
    val profile by viewModel.currentUserProfile.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var isLoading by remember { mutableStateOf(false) }
    var selectedRole by remember { mutableStateOf("Room Finder") }

    // If both email and profile exist, trigger completion
    LaunchedEffect(email, profile) {
        if (email != null && profile != null) {
            onAuthComplete()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (email == null) {
                // Step 1: Login
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
                }
                
                val emailInput = remember { mutableStateOf("") }
                val passwordInput = remember { mutableStateOf("") }
                
                Spacer(modifier = Modifier.height(28.dp))

                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.padding(16.dp))
                } else {
                    OutlinedTextField(
                        value = emailInput.value,
                        onValueChange = { emailInput.value = it },
                        label = { Text("Email") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = passwordInput.value,
                        onValueChange = { passwordInput.value = it },
                        label = { Text("Password") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation()
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (emailInput.value.isNotBlank() && passwordInput.value.isNotBlank()) {
                                    isLoading = true
                                    viewModel.loginWithEmail(emailInput.value.trim(), passwordInput.value, context) {
                                        isLoading = false
                                    }
                                } else {
                                    Toast.makeText(context, "Please enter email and password", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.weight(1f).height(52.dp)
                        ) {
                            Text("Sign In")
                        }
                        OutlinedButton(
                            onClick = {
                                if (emailInput.value.isNotBlank() && passwordInput.value.isNotBlank()) {
                                    isLoading = true
                                    viewModel.registerWithEmail(emailInput.value.trim(), passwordInput.value, context) {
                                        isLoading = false
                                    }
                                } else {
                                    Toast.makeText(context, "Please enter email and password", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.weight(1f).height(52.dp)
                        ) {
                            Text("Register")
                        }
                    }
                }
            } else if (profile == null) {
                // Step 2: Complete Profile
                Text(
                    text = "Complete Your Profile",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Enter your details to finish setting up your account",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(20.dp))

                var name by remember { mutableStateOf("") }
                var phone by remember { mutableStateOf("") }
                var selectedGender by remember { mutableStateOf("Boys") }
                var workplace by remember { mutableStateOf("") }
                var bio by remember { mutableStateOf("") }

                val roles = listOf("Room Finder", "Room Lister")
                val genders = listOf("Boys", "Girls", "Other")

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    OutlinedTextField(
                        value = email ?: "",
                        onValueChange = {},
                        label = { Text("Email") },
                        enabled = false,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Full Name *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("Phone Number *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("I want to:", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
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

                    Text("Hostel / Room Preference:", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        genders.forEach { gender ->
                            FilterChip(
                                selected = selectedGender == gender,
                                onClick = { selectedGender = gender },
                                label = { Text(gender) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = workplace,
                        onValueChange = { workplace = it },
                        label = { Text("College / Workplace") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = bio,
                        onValueChange = { bio = it },
                        label = { Text("Short Bio (Optional)") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Button(
                        onClick = {
                            viewModel.saveProfile(
                                UserProfile(
                                    email = email!!,
                                    name = name,
                                    phone = phone,
                                    role = selectedRole,
                                    bio = bio,
                                    gender = selectedGender,
                                    universityOrWorkplace = workplace
                                )
                            )
                            onAuthComplete()
                        },
                        enabled = name.isNotBlank() && phone.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Text("Save & Continue", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }
}
