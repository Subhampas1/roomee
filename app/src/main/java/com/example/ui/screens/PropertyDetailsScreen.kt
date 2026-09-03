@file:OptIn(ExperimentalSharedTransitionApi::class)
package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Bathtub
import androidx.compose.material.icons.filled.Bed
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.LocalLaundryService
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Wc
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.ui.components.AuthBottomSheet
import com.example.viewmodel.RoomeeViewModel
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalSharedTransitionApi::class)
@Composable
fun PropertyDetailsScreen(
    propertyId: String,
    viewModel: RoomeeViewModel,
    onBack: () -> Unit,
    isModal: Boolean = false,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null
) {
    val listings by viewModel.uiState.collectAsStateWithLifecycle()
    val property = listings.find { it.id == propertyId }
    val context = LocalContext.current

    var showBookingSheet by remember { mutableStateOf(false) }
    var showChatSheet by remember { mutableStateOf(false) }
    var showAuthSheet by remember { mutableStateOf(false) }
    var showConfirmationDialog by remember { mutableStateOf(false) }
    var showSuccessAnimation by remember { mutableStateOf(false) }
    var showEditPropertyDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    val currentUserProfile by viewModel.currentUserProfile.collectAsStateWithLifecycle()
    val isAdmin = currentUserProfile?.role == "Admin"

    if (showAuthSheet) {
        AuthBottomSheet(
            viewModel = viewModel,
            title = "Sign In to Book",
            subtitle = "Please sign in to send booking & visit requests",
            onDismissRequest = { showAuthSheet = false },
            onAuthComplete = {
                showAuthSheet = false
                showBookingSheet = true
            }
        )
    }

    if (property == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Property not found")
        }
        return
    }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // Main Scrollable Content
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 100.dp) // Space for bottom bar
        ) {
            // Hero Image
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(320.dp)
            ) {
                if (property.imageUrl.isNotEmpty()) {
                    val baseModifier = Modifier.fillMaxSize()
                    val imageModifier = if (sharedTransitionScope != null && animatedVisibilityScope != null && !isModal) {
                        with(sharedTransitionScope) {
                            baseModifier.sharedElement(
                                rememberSharedContentState(key = "image-${property.id}"),
                                animatedVisibilityScope = animatedVisibilityScope
                            )
                        }
                    } else baseModifier

                    AsyncImage(
                        model = property.imageUrl,
                        contentDescription = "Property Image",
                        modifier = imageModifier,
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Icon(
                            imageVector = Icons.Default.Home,
                            contentDescription = null,
                            modifier = Modifier
                                .size(64.dp)
                                .align(Alignment.Center),
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                        )
                    }
                }
                
                // Gradient overlay at the bottom of the image for smooth transition
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    MaterialTheme.colorScheme.background
                                )
                            )
                        )
                )
            }

            // Admin Control Panel if Admin
            if (isAdmin) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.8f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Verified,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "ADMIN CONTROLS",
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                            Text(
                                text = if (property.isVerified) "Status: Verified" else "Status: Unverified",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = { viewModel.togglePropertyVerification(property.id, !property.isVerified) },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(if (property.isVerified) "Mark Unverified" else "Verify Listing", style = MaterialTheme.typography.labelMedium)
                            }
                            OutlinedButton(
                                onClick = { showEditPropertyDialog = true },
                                modifier = Modifier.weight(0.8f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text("Edit", style = MaterialTheme.typography.labelMedium)
                            }
                            Button(
                                onClick = { showDeleteConfirmDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text("Delete", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }

            // Property Details Content
            Column(modifier = Modifier.padding(horizontal = 24.dp)) {
                
                // Title and Location
                Text(
                    text = property.title,
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 8.dp)
                )
                
                Spacer(modifier = Modifier.height(12.dp))
                
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.LocationOn, 
                        contentDescription = null, 
                        tint = MaterialTheme.colorScheme.primary, 
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = property.locality,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Quick Info Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    QuickInfoItem(
                        icon = Icons.Default.MeetingRoom,
                        label = "Type",
                        value = property.roomType
                    )
                    QuickInfoItem(
                        icon = Icons.Default.Bed,
                        label = "Available",
                        value = "${property.roomsAvailable} Room(s)"
                    )
                    QuickInfoItem(
                        icon = Icons.Default.Wc,
                        label = "Gender",
                        value = property.genderAllowed
                    )
                    QuickInfoItem(
                        icon = Icons.Default.AttachMoney,
                        label = "Deposit",
                        value = "₹${property.deposit}"
                    )
                    if (property.isVerified) {
                        QuickInfoItem(
                            icon = Icons.Default.Verified,
                            label = "Status",
                            value = "Verified",
                            tint = Color(0xFF4CAF50)
                        )
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 32.dp), color = MaterialTheme.colorScheme.outlineVariant)

                // About Section
                Text(
                    text = "About this place", 
                    style = MaterialTheme.typography.titleLarge, 
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = property.description,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = androidx.compose.ui.unit.TextUnit(24f, androidx.compose.ui.unit.TextUnitType.Sp)
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 32.dp), color = MaterialTheme.colorScheme.outlineVariant)

                // Amenities
                Text(
                    text = "Amenities", 
                    style = MaterialTheme.typography.titleLarge, 
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(16.dp))
                
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    val amenitiesList = property.amenities.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    if (amenitiesList.isEmpty()) {
                        Text("No amenities listed", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        amenitiesList.forEach { amenity ->
                            val (icon, tintColor) = getAmenityIconAndColor(amenity, MaterialTheme.colorScheme.primary)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.width(160.dp) // creates a nice grid-like feel
                            ) {
                                Icon(
                                    imageVector = icon, 
                                    contentDescription = null, 
                                    tint = tintColor, 
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = amenity, 
                                    style = MaterialTheme.typography.bodyLarge, 
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 32.dp), color = MaterialTheme.colorScheme.outlineVariant)

                // Host Section
                Text(
                    text = "Hosted by", 
                    style = MaterialTheme.typography.titleLarge, 
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(16.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(56.dp)
                            ) {
                                Icon(
                                    Icons.Default.Person, 
                                    contentDescription = null, 
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer, 
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = property.ownerName, 
                                    style = MaterialTheme.typography.titleMedium, 
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Property Host", 
                                    style = MaterialTheme.typography.bodyMedium, 
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                        Button(
                            onClick = {
                                if (currentUserProfile != null) {
                                    viewModel.submitVisitRequest(property.id, property.title, "Message Request", "")
                                    android.widget.Toast.makeText(context, "Message request sent. Check bookings tab.", android.widget.Toast.LENGTH_SHORT).show()
                                } else {
                                    showAuthSheet = true
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = MaterialTheme.shapes.large
                        ) {
                            Icon(Icons.Default.Message, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Message Host")
                        }
                        
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = {
                                if (currentUserProfile != null) {
                                    viewModel.submitVisitRequest(property.id, property.title, "Call Request", "")
                                    android.widget.Toast.makeText(context, "Call request sent. Check bookings tab.", android.widget.Toast.LENGTH_SHORT).show()
                                } else {
                                    showAuthSheet = true
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = MaterialTheme.shapes.large
                        ) {
                            Icon(Icons.Default.Phone, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Call Host")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(40.dp))
            }
        }

        // Floating Back/Close Button
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
            modifier = Modifier
                .padding(top = 16.dp, start = 16.dp)
                .size(44.dp)
                .clip(CircleShape)
                .clickable { onBack() }
        ) {
            Icon(
                imageVector = if (isModal) Icons.Default.Close else Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Close",
                modifier = Modifier.padding(10.dp),
                tint = MaterialTheme.colorScheme.onSurface
            )
        }

        // Sticky Bottom Booking Bar
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 16.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "₹${property.rentPerMonth}", 
                            style = MaterialTheme.typography.headlineSmall, 
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "/mo", 
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 2.dp)
                        )
                    }
                }
                Button(
                    onClick = {
                        if (currentUserProfile != null) {
                            showBookingSheet = true
                        } else {
                            showAuthSheet = true
                        }
                    },
                    modifier = Modifier.height(52.dp),
                    shape = MaterialTheme.shapes.extraLarge,
                    contentPadding = PaddingValues(horizontal = 24.dp)
                ) {
                    Text("Request to Book", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }

    // Modal Bottom Sheet & Dialogs

    if (showChatSheet) {
        val email = viewModel.currentUserEmail.collectAsStateWithLifecycle().value
        if (email != null) {
            com.example.ui.components.ChatSheet(
                propertyId = property.id,
                finderEmail = email,
                chatTitle = property.ownerName,
                viewModel = viewModel,
                onDismissRequest = { showChatSheet = false }
            )
        } else {
            showChatSheet = false
            showAuthSheet = true
        }
    }

    if (showBookingSheet) {
        var date by remember { mutableStateOf("") }
        val datePickerState = rememberDatePickerState()

        ModalBottomSheet(
            onDismissRequest = { showBookingSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Text(
                    text = "Request to Visit Property",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )

                var showDatePicker by remember { mutableStateOf(false) }

                val selectedMillis = datePickerState.selectedDateMillis

                val dateFormatter = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
                date = if (selectedMillis != null) dateFormatter.format(Date(selectedMillis)) else ""
                
                OutlinedTextField(
                    value = date,
                    onValueChange = {},
                    label = { Text("Select Visit Date") },
                    readOnly = true,
                    enabled = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showDatePicker = true },
                    trailingIcon = {
                        Icon(Icons.Default.DateRange, contentDescription = "Pick Date", modifier = Modifier.clickable { showDatePicker = true })
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        disabledTextColor = MaterialTheme.colorScheme.onSurface,
                        disabledBorderColor = MaterialTheme.colorScheme.outline,
                        disabledLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        disabledTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        disabledPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                    shape = MaterialTheme.shapes.large
                )

                if (showDatePicker) {
                    DatePickerDialog(
                        onDismissRequest = { showDatePicker = false },
                        confirmButton = {
                            TextButton(onClick = { showDatePicker = false }) { Text("OK") }
                        },
                        dismissButton = {
                            TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
                        }
                    ) {
                        DatePicker(
                            state = datePickerState
                        )
                    }
                }

                Button(
                    onClick = { showConfirmationDialog = true },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    enabled = date.isNotBlank(),
                    shape = MaterialTheme.shapes.extraLarge
                ) {
                    Text("Submit Request", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (showConfirmationDialog) {
            AlertDialog(
                onDismissRequest = { showConfirmationDialog = false },
                title = { Text("Confirm Request", fontWeight = FontWeight.Bold) },
                text = { Text("You are requesting to visit ${property.title} on $date. Do you want to proceed?") },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.submitVisitRequest(property.id, property.title, date, "")
                            showConfirmationDialog = false
                            showBookingSheet = false
                            showSuccessAnimation = true
                        }
                    ) {
                        Text("Confirm")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showConfirmationDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }

    if (showSuccessAnimation) {
        Dialog(onDismissRequest = { }) {
            val scale = remember { Animatable(0f) }
            LaunchedEffect(Unit) {
                scale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessLow
                    )
                )
                delay(1500)
                showSuccessAnimation = false
            }
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 8.dp
            ) {
                Column(
                    modifier = Modifier.padding(40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Success",
                        tint = Color(0xFF4CAF50),
                        modifier = Modifier
                            .size(100.dp)
                            .scale(scale.value)
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Text(
                        "Request Sent!",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    // Admin Edit Property Dialog
    if (showEditPropertyDialog) {
        AdminEditPropertyDialog(
            listing = property,
            onDismiss = { showEditPropertyDialog = false },
            onSave = { updated ->
                viewModel.updateListing(updated)
                showEditPropertyDialog = false
            }
        )
    }

    // Admin Delete Confirmation Dialog
    if (showDeleteConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            title = { Text("Delete Property", fontWeight = FontWeight.Bold) },
            text = { Text("Are you sure you want to permanently delete \"${property.title}\"? This action cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteListing(property.id) {
                            showDeleteConfirmDialog = false
                            onBack()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun QuickInfoItem(icon: ImageVector, label: String, value: String, tint: Color = MaterialTheme.colorScheme.primary) {
    Column(horizontalAlignment = Alignment.Start) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(28.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

private fun getAmenityIconAndColor(amenity: String, defaultColor: Color): Pair<ImageVector, Color> {
    val lower = amenity.lowercase()
    return when {
        lower.contains("wifi") || lower.contains("wi-fi") || lower.contains("internet") -> 
            Pair(Icons.Default.Wifi, Color(0xFF2196F3)) // Blue
        lower.contains("laundry") || lower.contains("washing") -> 
            Pair(Icons.Default.LocalLaundryService, Color(0xFF00BCD4)) // Cyan
        lower.contains("bath") || lower.contains("attached") -> 
            Pair(Icons.Default.Bathtub, Color(0xFF009688)) // Teal
        lower.contains("kitchen") || lower.contains("cook") -> 
            Pair(Icons.Default.Kitchen, Color(0xFFFF9800)) // Orange
        lower.contains("tv") || lower.contains("television") -> 
            Pair(Icons.Default.Tv, Color(0xFF9C27B0)) // Purple
        lower.contains("ac") || lower.contains("air condition") || lower.contains("a/c") -> 
            Pair(Icons.Default.AcUnit, Color(0xFF03A9F4)) // Light Blue
        lower.contains("park") || lower.contains("garage") -> 
            Pair(Icons.Default.LocalParking, Color(0xFF795548)) // Brown
        lower.contains("food") || lower.contains("meal") || lower.contains("tiffin") -> 
            Pair(Icons.Default.Restaurant, Color(0xFFE91E63)) // Pink
        else -> Pair(Icons.Default.CheckCircle, defaultColor)
    }
}


