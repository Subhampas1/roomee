package com.example.ui.screens

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.notifications.RoomeeNotificationHelper
import com.example.ui.components.AuthBottomSheet
import com.example.ui.components.rememberRoomeeHaptics
import com.example.ui.theme.DarkPrimaryContainer
import com.example.ui.theme.DarkVerifiedEmerald
import com.example.ui.theme.LocalRoomeeDarkTheme
import com.example.ui.theme.Primary
import com.example.ui.theme.VerifiedEmerald
import com.example.utils.AppLanguages
import com.example.utils.ThemePreference
import com.example.viewmodel.RoomeeViewModel
import com.google.firebase.auth.FirebaseAuth
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    viewModel: RoomeeViewModel,
    onLogout: () -> Unit,
    onNavigateToAdmin: () -> Unit = {},
    onNavigateToBookings: () -> Unit = {},
    onNavigateToNotifications: () -> Unit = {}
) {
    val userProfile by viewModel.currentUserProfile.collectAsStateWithLifecycle()
    val visitRequests by viewModel.visitRequests.collectAsStateWithLifecycle()
    val allListings by viewModel.allListingsRaw.collectAsStateWithLifecycle()
    val favoriteIds by viewModel.favoritePropertyIds.collectAsStateWithLifecycle()
    val themePref by viewModel.themePreference.collectAsStateWithLifecycle()
    val emailNotifs by viewModel.emailNotificationsEnabled.collectAsStateWithLifecycle()
    val pushNotifs by viewModel.bookingAlertsEnabled.collectAsStateWithLifecycle()
    val newListingNotifs by viewModel.newListingAlertsEnabled.collectAsStateWithLifecycle()
    val messageNotifs by viewModel.messageAlertsEnabled.collectAsStateWithLifecycle()
    val periodicNotifs by viewModel.periodicUpdatesEnabled.collectAsStateWithLifecycle()
    val unreadNotificationsCount by viewModel.unreadNotificationsCount.collectAsStateWithLifecycle()
    val preferredLanguage by viewModel.preferredLanguage.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptics = rememberRoomeeHaptics()
    var hasPushPermission by remember {
        mutableStateOf(RoomeeNotificationHelper.hasNotificationPermission(context))
    }
    val pushPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPushPermission = granted || RoomeeNotificationHelper.hasNotificationPermission(context)
    }
    var showAuthSheet by remember { mutableStateOf(false) }
    var showSupportDialog by remember { mutableStateOf(false) }
    var showTermsDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }

    if (showAuthSheet) {
        AuthBottomSheet(
            viewModel = viewModel,
            title = "Sign In to Roomee",
            subtitle = "Access bookings, room listings, and verified host chats",
            onDismissRequest = { showAuthSheet = false },
            onAuthComplete = { showAuthSheet = false }
        )
    }

    val profile = userProfile
    if (profile == null) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.profile_title), fontWeight = FontWeight.ExtraBold) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
                )
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    val isDarkHero = LocalRoomeeDarkTheme.current
                    val heroContainer = if (isDarkHero) DarkPrimaryContainer else Primary
                    val heroContent = androidx.compose.ui.graphics.Color.White
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.extraLarge,
                        colors = CardDefaults.cardColors(containerColor = heroContainer)
                    ) {
                        Column(
                            modifier = Modifier
                                .padding(24.dp)
                                .fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                modifier = Modifier.size(80.dp),
                                shape = CircleShape,
                                color = heroContent.copy(alpha = 0.16f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = null,
                                    modifier = Modifier.padding(20.dp),
                                    tint = heroContent
                                )
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = stringResource(R.string.welcome_to_roomee),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = heroContent
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Find curated student stays, book verified rooms, or manage your listings.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = heroContent.copy(alpha = 0.85f),
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(20.dp))
                            Button(
                                onClick = {
                                    haptics.tap()
                                    showAuthSheet = true
                                },
                                modifier = Modifier.fillMaxWidth().height(50.dp),
                                shape = MaterialTheme.shapes.large,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    contentColor = MaterialTheme.colorScheme.primary
                                )
                            ) {
                                Icon(Icons.Default.AccountCircle, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.sign_in_or_register), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.extraLarge,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column {
                            ProfileActionRow(
                                icon = Icons.Default.Notifications,
                                title = if (unreadNotificationsCount > 0) "${stringResource(R.string.notifications_title)} ($unreadNotificationsCount)" else stringResource(R.string.notifications_title),
                                onClick = onNavigateToNotifications
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                            ProfileActionRow(
                                icon = Icons.Default.Language,
                                title = "${stringResource(R.string.language_label)} (${AppLanguages.displayLabel(preferredLanguage)})",
                                modifier = Modifier.testTag("profile_language_row"),
                                onClick = { showLanguageDialog = true }
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                            ProfileActionRow(
                                icon = Icons.Default.DarkMode,
                                title = "${stringResource(R.string.theme_mode_label)} (${themePref.label})",
                                onClick = { showThemeDialog = true }
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                            ProfileActionRow(
                                icon = Icons.AutoMirrored.Filled.HelpOutline,
                                title = stringResource(R.string.help_and_support),
                                onClick = { showSupportDialog = true }
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                            ProfileActionRow(
                                icon = Icons.Default.PrivacyTip,
                                title = stringResource(R.string.terms_and_privacy),
                                onClick = { showTermsDialog = true }
                            )
                        }
                    }
                }
            }
        }
    } else {
        val userName = profile.name.ifBlank { profile.email }
        val userEmail = profile.email
        val userPhone = profile.phone
        val userRole = profile.role
        val initial = userName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "R"
        val myListingsCount = remember(allListings, userEmail) {
            allListings.count { it.ownerEmail.equals(userEmail, ignoreCase = true) }
        }
        val pendingCount = remember(visitRequests) {
            visitRequests.count { it.status.equals("Pending", ignoreCase = true) }
        }

        var showAccountDialog by remember { mutableStateOf(false) }
        var showNotificationsDialog by remember { mutableStateOf(false) }
        var showPrivacyDialog by remember { mutableStateOf(false) }

        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.my_profile_title), fontWeight = FontWeight.ExtraBold) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
                )
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Hero Profile Card
                item {
                    val isDarkHero = LocalRoomeeDarkTheme.current
                    val heroContainer = if (isDarkHero) DarkPrimaryContainer else Primary
                    val heroContent = androidx.compose.ui.graphics.Color.White
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.extraLarge,
                        colors = CardDefaults.cardColors(containerColor = heroContainer)
                    ) {
                        Column(
                            modifier = Modifier
                                .padding(24.dp)
                                .fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                modifier = Modifier.size(88.dp),
                                shape = CircleShape,
                                color = heroContent.copy(alpha = 0.18f)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = initial,
                                        style = MaterialTheme.typography.displaySmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = heroContent
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = userName,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = heroContent
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Default.Verified,
                                    contentDescription = "Verified Email",
                                    tint = DarkVerifiedEmerald,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Surface(
                                color = if (userRole == "Admin") MaterialTheme.colorScheme.secondary else heroContent.copy(alpha = 0.16f),
                                shape = CircleShape,
                                modifier = Modifier.padding(top = 8.dp)
                            ) {
                                Text(
                                    text = userRole,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (userRole == "Admin") MaterialTheme.colorScheme.onSecondary else heroContent,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                                )
                            }

                            if (profile.bio.isNotBlank()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = profile.bio,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                // Activity Stats Row
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ProfileStatCard(
                            value = "${visitRequests.size}",
                            label = "Total Bookings",
                            modifier = Modifier.weight(1f),
                            onClick = onNavigateToBookings
                        )
                        ProfileStatCard(
                            value = "$pendingCount",
                            label = "Pending",
                            modifier = Modifier.weight(1f),
                            onClick = onNavigateToBookings
                        )
                        if (userRole == "Room Lister" || userRole == "Admin") {
                            ProfileStatCard(
                                value = "$myListingsCount",
                                label = "My Stays",
                                modifier = Modifier.weight(1f),
                                onClick = onNavigateToBookings
                            )
                        } else {
                            ProfileStatCard(
                                value = "${favoriteIds.size}",
                                label = "Saved Stays",
                                modifier = Modifier.weight(1f),
                                onClick = onNavigateToBookings
                            )
                        }
                    }
                }

                if (userRole == "Admin") {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.extraLarge,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = "Admin Management Console",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = "Manage listings, user roles, and booking moderation",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(
                                    onClick = onNavigateToAdmin,
                                    modifier = Modifier.fillMaxWidth().height(48.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError
                                    )
                                ) {
                                    Icon(Icons.Default.Security, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Open Admin Console", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // Contact Info
                item {
                    Text(
                        text = "Personal Information",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                    )
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.extraLarge,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column {
                            ProfileInfoRow(icon = Icons.Default.Email, label = "Email", value = userEmail)
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                            ProfileInfoRow(icon = Icons.Default.Phone, label = "Phone", value = userPhone.ifBlank { "Not added yet" })
                            if (profile.universityOrWorkplace.isNotBlank()) {
                                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                                ProfileInfoRow(icon = Icons.Default.School, label = "College / Workplace", value = profile.universityOrWorkplace)
                            }
                        }
                    }
                }

                // Settings
                item {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                    )
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.extraLarge,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column {
                            ProfileActionRow(icon = Icons.Default.AccountCircle, title = "Edit Profile Details", onClick = { showAccountDialog = true })
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                            ProfileActionRow(
                                icon = Icons.Default.DarkMode,
                                title = "${stringResource(R.string.theme_mode_label)} (${themePref.label})",
                                onClick = { showThemeDialog = true }
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                            ProfileActionRow(
                                icon = Icons.Default.Notifications,
                                title = if (unreadNotificationsCount > 0) "Updates & Alerts ($unreadNotificationsCount new)" else "Updates & Alerts",
                                onClick = onNavigateToNotifications
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                            ProfileActionRow(icon = Icons.Default.Notifications, title = "Notification Preferences", onClick = { showNotificationsDialog = true })
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                            ProfileActionRow(icon = Icons.Default.Security, title = "Privacy & Security", onClick = { showPrivacyDialog = true })
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                            ProfileActionRow(
                                icon = Icons.Default.Language,
                                title = "${stringResource(R.string.language_label)} (${AppLanguages.displayLabel(preferredLanguage)})",
                                modifier = Modifier.testTag("profile_language_row"),
                                onClick = { showLanguageDialog = true }
                            )
                        }
                    }
                }

                // Support & About
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.extraLarge,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column {
                            ProfileActionRow(icon = Icons.AutoMirrored.Filled.HelpOutline, title = stringResource(R.string.help_and_support), onClick = { showSupportDialog = true })
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                            ProfileActionRow(icon = Icons.Default.PrivacyTip, title = stringResource(R.string.terms_and_privacy), onClick = { showTermsDialog = true })
                        }
                    }
                }

                item {
                    Button(
                        onClick = {
                            haptics.thump()
                            onLogout()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        shape = MaterialTheme.shapes.large
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.sign_out), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }

            if (showAccountDialog) {
                var editName by remember { mutableStateOf(profile.name) }
                var editPhone by remember { mutableStateOf(profile.phone) }
                var editWorkplace by remember { mutableStateOf(profile.universityOrWorkplace) }
                var editBio by remember { mutableStateOf(profile.bio) }

                AlertDialog(
                    onDismissRequest = { showAccountDialog = false },
                    title = { Text("Edit Profile", fontWeight = FontWeight.Bold) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = editName,
                                onValueChange = { editName = it },
                                label = { Text("Full Name") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = editPhone,
                                onValueChange = { editPhone = it },
                                label = { Text("Phone Number") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = editWorkplace,
                                onValueChange = { editWorkplace = it },
                                label = { Text("College / Workplace") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = editBio,
                                onValueChange = { editBio = it },
                                label = { Text("Bio") },
                                modifier = Modifier.fillMaxWidth(),
                                maxLines = 3
                            )
                        }
                    },
                    confirmButton = {
                        Button(onClick = {
                            val updatedProfile = profile.copy(
                                name = editName.trim(),
                                phone = editPhone.trim(),
                                universityOrWorkplace = editWorkplace.trim(),
                                bio = editBio.trim()
                            )
                            viewModel.saveProfile(updatedProfile)
                            showAccountDialog = false
                        }) { Text("Save") }
                    },
                    dismissButton = {
                        TextButton(onClick = { showAccountDialog = false }) { Text("Cancel") }
                    }
                )
            }

            if (showNotificationsDialog) {
                AlertDialog(
                    onDismissRequest = { showNotificationsDialog = false },
                    title = { Text("Notification Preferences", fontWeight = FontWeight.Bold) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasPushPermission) {
                                Button(
                                    onClick = { pushPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                    modifier = Modifier.fillMaxWidth().testTag("profile_enable_push_button")
                                ) {
                                    Text(stringResource(R.string.notifications_enable_push_cta))
                                }
                            }
                            NotificationPrefRow(
                                label = stringResource(R.string.notif_pref_bookings),
                                checked = pushNotifs,
                                testTag = "pref_switch_bookings",
                                onCheckedChange = { viewModel.setBookingAlertsEnabled(it) }
                            )
                            NotificationPrefRow(
                                label = stringResource(R.string.notif_pref_new_stays),
                                checked = newListingNotifs,
                                testTag = "pref_switch_new_stays",
                                onCheckedChange = { viewModel.setNewListingAlertsEnabled(it) }
                            )
                            NotificationPrefRow(
                                label = stringResource(R.string.notif_pref_messages),
                                checked = messageNotifs,
                                testTag = "pref_switch_messages",
                                onCheckedChange = { viewModel.setMessageAlertsEnabled(it) }
                            )
                            NotificationPrefRow(
                                label = stringResource(R.string.notif_pref_periodic),
                                checked = periodicNotifs,
                                testTag = "pref_switch_periodic",
                                onCheckedChange = { viewModel.setPeriodicUpdatesEnabled(it) }
                            )
                            NotificationPrefRow(
                                label = stringResource(R.string.notif_pref_email),
                                checked = emailNotifs,
                                testTag = "pref_switch_email",
                                onCheckedChange = { viewModel.setEmailNotificationsEnabled(it) }
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Button(
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasPushPermission) {
                                        pushPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        viewModel.sendTestMobilePush()
                                        Toast.makeText(context, context.getString(R.string.notif_test_push_sent), Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().testTag("profile_send_test_push_button")
                            ) {
                                Text(stringResource(R.string.notif_test_push_cta))
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { showNotificationsDialog = false }) { Text("Done") }
                    }
                )
            }

            if (showPrivacyDialog) {
                AlertDialog(
                    onDismissRequest = { showPrivacyDialog = false },
                    title = { Text("Privacy & Security", fontWeight = FontWeight.Bold) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Your bookings and chat threads are visible only to you and the property host.")
                            Button(
                                onClick = {
                                    if (userEmail.isNotBlank()) {
                                        try {
                                            FirebaseAuth.getInstance().sendPasswordResetEmail(userEmail)
                                                .addOnSuccessListener {
                                                    Toast.makeText(context, "Password reset email sent to $userEmail", Toast.LENGTH_LONG).show()
                                                }
                                                .addOnFailureListener { e ->
                                                    Toast.makeText(context, "Failed: ${e.localizedMessage ?: "Unknown error"}", Toast.LENGTH_LONG).show()
                                                }
                                        } catch (e: Exception) {
                                            Toast.makeText(context, "Failed: ${e.localizedMessage ?: "Unknown error"}", Toast.LENGTH_LONG).show()
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Send Password Reset Email")
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { showPrivacyDialog = false }) { Text("Close") }
                    }
                )
            }

        }
    }

    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            title = { Text(stringResource(R.string.language_and_region), fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    AppLanguages.supported.forEach { (langKey, langLabel) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.setPreferredLanguage(langKey)
                                    showLanguageDialog = false
                                }
                                .padding(vertical = 8.dp)
                                .testTag("language_option_$langKey"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = preferredLanguage.equals(langKey, ignoreCase = true),
                                onClick = {
                                    viewModel.setPreferredLanguage(langKey)
                                    showLanguageDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(langLabel)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) { Text(stringResource(R.string.apply_cta)) }
            }
        )
    }

    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            title = { Text(stringResource(R.string.theme_mode_label), fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    ThemePreference.entries.forEach { pref ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.setThemePreference(pref)
                                    showThemeDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = (themePref == pref),
                                onClick = {
                                    viewModel.setThemePreference(pref)
                                    showThemeDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(pref.label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThemeDialog = false }) { Text("Done") }
            }
        )
    }

    if (showSupportDialog) {
        AlertDialog(
            onDismissRequest = { showSupportDialog = false },
            title = { Text("Help & Support", fontWeight = FontWeight.Bold) },
            text = {
                Text("Need assistance with a booking or property listing? Reach out via in-app chat or email support@roomee.example.com.")
            },
            confirmButton = {
                TextButton(onClick = { showSupportDialog = false }) { Text("OK") }
            }
        )
    }

    if (showTermsDialog) {
        AlertDialog(
            onDismissRequest = { showTermsDialog = false },
            title = { Text("Terms & Policies", fontWeight = FontWeight.Bold) },
            text = {
                Text("By using Roomee, you agree to our Terms of Service and Privacy Policy. Listings undergo verification and bookings are private between student and host.")
            },
            confirmButton = {
                TextButton(onClick = { showTermsDialog = false }) { Text("OK") }
            }
        )
    }
}

@Composable
private fun ProfileStatCard(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val haptics = rememberRoomeeHaptics()
    Card(
        modifier = modifier.clickable {
            haptics.tap()
            onClick()
        },
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun ProfileInfoRow(icon: ImageVector, label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(text = value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
fun ProfileActionRow(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {}
) {
    val haptics = rememberRoomeeHaptics()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable {
                haptics.tap()
                onClick()
            }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun NotificationPrefRow(
    label: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    val haptics = rememberRoomeeHaptics()
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = { next ->
                haptics.tick()
                onCheckedChange(next)
            },
            modifier = Modifier.testTag(testTag)
        )
    }
}
