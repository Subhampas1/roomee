package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.UserProfile
import com.example.viewmodel.RoomeeViewModel
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.launch

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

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
    val suggestedDisplayName by viewModel.currentUserDisplayName.collectAsStateWithLifecycle()
    val unverifiedEmail by viewModel.unverifiedLoginEmail.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var isLoading by remember { mutableStateOf(false) }
    var selectedRole by remember { mutableStateOf("Room Finder") }

    // If both email and profile exist, trigger completion
    LaunchedEffect(email, profile) {
        if (email != null && profile != null) {
            viewModel.clearUnverifiedLoginNotice()
            onAuthComplete()
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            viewModel.clearUnverifiedLoginNotice()
            onDismissRequest()
        },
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
                Surface(
                    modifier = Modifier.size(56.dp),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(28.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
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
                Spacer(modifier = Modifier.height(22.dp))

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
                var passwordVisible by remember { mutableStateOf(false) }

                Spacer(modifier = Modifier.height(22.dp))

                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.padding(16.dp))
                } else {
                    OutlinedButton(
                        onClick = {
                            val clientId = try {
                                context.getString(R.string.default_web_client_id)
                            } catch (_: Exception) {
                                ""
                            }
                            if (clientId.isBlank()) {
                                Toast.makeText(
                                    context,
                                    "Google Sign-In configuration missing.",
                                    Toast.LENGTH_LONG
                                ).show()
                                return@OutlinedButton
                            }
                            isLoading = true
                            coroutineScope.launch {
                                try {
                                    val credentialManager = CredentialManager.create(context)
                                    val signInOption = GetSignInWithGoogleOption.Builder(
                                        serverClientId = clientId
                                    ).build()
                                    val request = GetCredentialRequest.Builder()
                                        .addCredentialOption(signInOption)
                                        .build()
                                    val activityOrContext = context.findActivity() ?: context
                                    val result = credentialManager.getCredential(activityOrContext, request)
                                    val cred = result.credential
                                    if (cred is CustomCredential &&
                                        cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                                    ) {
                                        val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                                        viewModel.loginWithGoogleToken(token) {
                                            isLoading = false
                                        }
                                    } else {
                                        isLoading = false
                                        Toast.makeText(
                                            context,
                                            "Unexpected Google credential type.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                } catch (e: GetCredentialCancellationException) {
                                    Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
                                    isLoading = false
                                } catch (e: NoCredentialException) {
                                    Log.w("Auth", "No Google credentials found on device: ${e.message}", e)
                                    isLoading = false
                                    Toast.makeText(
                                        context,
                                        "No Google account found on this device. Add one in Settings or use email.",
                                        Toast.LENGTH_LONG
                                    ).show()
                                } catch (e: GetCredentialException) {
                                    Log.e("Auth", "Google Sign-In failed", e)
                                    isLoading = false
                                    Toast.makeText(
                                        context,
                                        "Google sign-in failed: ${e.localizedMessage ?: "Please try again"}",
                                        Toast.LENGTH_LONG
                                    ).show()
                                } catch (e: Exception) {
                                    Log.e("Auth", "Google Sign-In error", e)
                                    isLoading = false
                                    Toast.makeText(
                                        context,
                                        "Google sign-in failed: ${e.localizedMessage ?: "Unknown error"}",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        },
                        enabled = !isLoading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("google_sign_in_button"),
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_google_logo),
                            contentDescription = stringResource(R.string.google_logo_cd),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.continue_with_google),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HorizontalDivider(
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        Text(
                            text = stringResource(R.string.or_continue_with_email),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                        HorizontalDivider(
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    OutlinedTextField(
                        value = emailInput.value,
                        onValueChange = {
                            emailInput.value = it
                            if (unverifiedEmail != null) viewModel.clearUnverifiedLoginNotice()
                        },
                        label = { Text("Email Address") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("auth_email_input"),
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = passwordInput.value,
                        onValueChange = { passwordInput.value = it },
                        label = { Text("Password") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("auth_password_input"),
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        visualTransformation = if (passwordVisible) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        trailingIcon = {
                            TextButton(onClick = { passwordVisible = !passwordVisible }) {
                                Text(if (passwordVisible) "Hide" else "Show", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    )
                    if (!unverifiedEmail.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("unverified_email_notice"),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
                            ),
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Email verification required",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = "Verify $unverifiedEmail via your inbox link before signing in. Accounts on non-deliverable domains (such as @roomee.com) must be marked verified in Firebase Console, or sign in with a verified Google account.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                TextButton(
                                    onClick = {
                                        val trimmedEmail = emailInput.value.trim()
                                        val pass = passwordInput.value
                                        if (trimmedEmail.isNotEmpty() && pass.length >= 6) {
                                            isLoading = true
                                            viewModel.resendVerificationEmail(trimmedEmail, pass) {
                                                isLoading = false
                                            }
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                                    modifier = Modifier.testTag("resend_verification_button")
                                ) {
                                    Text("Resend Verification Email", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(18.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val trimmedEmail = emailInput.value.trim()
                                val pass = passwordInput.value
                                when {
                                    trimmedEmail.isEmpty() || !android.util.Patterns.EMAIL_ADDRESS.matcher(trimmedEmail).matches() -> {
                                        Toast.makeText(context, "Please enter a valid email address", Toast.LENGTH_SHORT).show()
                                    }
                                    pass.length < 6 -> {
                                        Toast.makeText(context, "Password must be at least 6 characters", Toast.LENGTH_SHORT).show()
                                    }
                                    else -> {
                                        isLoading = true
                                        viewModel.loginWithEmail(trimmedEmail, pass, context) {
                                            isLoading = false
                                        }
                                    }
                                }
                            },
                            enabled = !isLoading,
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("email_sign_in_button")
                        ) {
                            Text("Sign In")
                        }
                        OutlinedButton(
                            onClick = {
                                val trimmedEmail = emailInput.value.trim()
                                val pass = passwordInput.value
                                when {
                                    trimmedEmail.isEmpty() || !android.util.Patterns.EMAIL_ADDRESS.matcher(trimmedEmail).matches() -> {
                                        Toast.makeText(context, "Please enter a valid email address", Toast.LENGTH_SHORT).show()
                                    }
                                    pass.length < 6 -> {
                                        Toast.makeText(context, "Password must be at least 6 characters", Toast.LENGTH_SHORT).show()
                                    }
                                    else -> {
                                        isLoading = true
                                        viewModel.registerWithEmail(trimmedEmail, pass, context) {
                                            isLoading = false
                                        }
                                    }
                                }
                            },
                            enabled = !isLoading,
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("email_register_button")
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

                var name by remember(email, suggestedDisplayName) {
                    mutableStateOf(suggestedDisplayName.orEmpty())
                }
                var phone by remember { mutableStateOf("") }
                var selectedGender by remember { mutableStateOf("Boys") }
                var workplace by remember { mutableStateOf("") }
                var bio by remember { mutableStateOf("") }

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
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_name_input")
                    )

                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("Phone Number *") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_phone_input")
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
                            val safeEmail = email?.trim()
                            if (safeEmail.isNullOrBlank()) {
                                Toast.makeText(context, "Session expired. Please sign in again.", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            viewModel.saveProfile(
                                UserProfile(
                                    email = safeEmail,
                                    name = name.trim(),
                                    phone = phone.trim(),
                                    role = selectedRole,
                                    bio = bio.trim(),
                                    gender = selectedGender,
                                    universityOrWorkplace = workplace.trim()
                                ),
                                context = context
                            ) { saved ->
                                if (saved) {
                                    onAuthComplete()
                                }
                            }
                        },
                        enabled = name.isNotBlank() && phone.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("save_profile_button"),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Text("Save & Continue", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }
}
