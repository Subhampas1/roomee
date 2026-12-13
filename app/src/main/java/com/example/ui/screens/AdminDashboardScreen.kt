package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.PropertyListing
import com.example.data.UserProfile
import com.example.data.VisitRequest
import com.example.data.effectiveDeposit
import com.example.data.isBhkRoomType
import com.example.data.normalizeGenderDisplay
import com.example.data.normalizeRoomTypeDisplay
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.example.R
import com.example.ui.components.RoomeeAsyncImage
import com.example.ui.components.StatusBadge
import com.example.utils.JharkhandDistricts
import com.example.viewmodel.RoomeeViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardScreen(
    viewModel: RoomeeViewModel,
    onBack: () -> Unit,
    onNavigateToAddProperty: () -> Unit,
    onNavigateToPropertyDetails: (String) -> Unit
) {
    val listings by viewModel.allListingsRaw.collectAsStateWithLifecycle()
    val users by viewModel.allUsers.collectAsStateWithLifecycle()
    val visitRequests by viewModel.visitRequests.collectAsStateWithLifecycle()
    val currentUserProfile by viewModel.currentUserProfile.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Overview", "Properties", "Users", "Bookings")

    // State for Edit Property Dialog
    var editingListing by remember { mutableStateOf<PropertyListing?>(null) }
    // State for Edit User Dialog
    var editingUser by remember { mutableStateOf<UserProfile?>(null) }
    // State for Delete Confirmation
    var deleteItemType by remember { mutableStateOf<String?>(null) }
    var deleteItemId by remember { mutableStateOf<String?>(null) }
    var deleteItemTitle by remember { mutableStateOf<String?>(null) }
    var showBroadcastDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Admin Console", fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "SUPER ADMIN",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "Full system management & moderation",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            PrimaryTabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = {
                            Text(
                                text = title,
                                fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        icon = {
                            when (index) {
                                0 -> Icon(Icons.Default.Dashboard, contentDescription = null)
                                1 -> Icon(Icons.Default.HomeWork, contentDescription = null)
                                2 -> Icon(Icons.Default.People, contentDescription = null)
                                else -> Icon(Icons.AutoMirrored.Filled.Assignment, contentDescription = null)
                            }
                        }
                    )
                }
            }

            when (selectedTab) {
                0 -> AdminOverviewTab(
                    listings = listings,
                    users = users,
                    visitRequests = visitRequests,
                    onNavigateToTab = { selectedTab = it },
                    onSeedData = { viewModel.seedDefaultListings() },
                    onAddProperty = onNavigateToAddProperty,
                    onOpenBroadcastDialog = { showBroadcastDialog = true }
                )
                1 -> AdminPropertiesTab(
                    listings = listings,
                    onToggleVerify = { id, verified -> viewModel.togglePropertyVerification(id, verified) },
                    onEditListing = { editingListing = it },
                    onDeleteListing = { id, title ->
                        deleteItemType = "Listing"
                        deleteItemId = id
                        deleteItemTitle = title
                    },
                    onAddProperty = onNavigateToAddProperty,
                    onViewDetails = onNavigateToPropertyDetails
                )
                2 -> AdminUsersTab(
                    users = users,
                    onChangeRole = { email, newRole -> viewModel.updateUserRole(email, newRole) },
                    onEditUser = { editingUser = it },
                    onDeleteUser = { email, name ->
                        deleteItemType = "User"
                        deleteItemId = email
                        deleteItemTitle = name.ifBlank { email }
                    }
                )
                3 -> AdminBookingsTab(
                    requests = visitRequests,
                    onUpdateStatus = { id, status -> viewModel.updateVisitStatus(id, status) },
                    onDeleteRequest = { id, title ->
                        deleteItemType = "Booking"
                        deleteItemId = id
                        deleteItemTitle = title
                    }
                )
            }
        }
    }

    // Edit Property Dialog
    editingListing?.let { listingToEdit ->
        AdminEditPropertyDialog(
            listing = listingToEdit,
            onDismiss = { editingListing = null },
            onSave = { updated ->
                viewModel.updateListing(updated)
                editingListing = null
            }
        )
    }

    // Edit User Dialog
    editingUser?.let { userToEdit ->
        AdminEditUserDialog(
            user = userToEdit,
            onDismiss = { editingUser = null },
            onSave = { updated ->
                viewModel.updateUserProfile(updated)
                editingUser = null
            }
        )
    }

    // Delete Confirmation Dialog
    deleteItemId?.let { idToDelete ->
        AlertDialog(
            onDismissRequest = {
                deleteItemId = null
                deleteItemType = null
                deleteItemTitle = null
            },
            icon = { Icon(Icons.Default.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Confirm Deletion") },
            text = {
                Text("Are you sure you want to delete this $deleteItemType: \"${deleteItemTitle ?: ""}\"? This action is permanent.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (idToDelete.isNotBlank()) {
                            when (deleteItemType) {
                                "Listing" -> viewModel.deleteListing(idToDelete)
                                "User" -> viewModel.deleteUser(idToDelete)
                                "Booking" -> viewModel.deleteVisitRequest(idToDelete)
                            }
                        }
                        deleteItemId = null
                        deleteItemType = null
                        deleteItemTitle = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    deleteItemId = null
                    deleteItemType = null
                    deleteItemTitle = null
                }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showBroadcastDialog) {
        var broadcastTitle by remember { mutableStateOf("") }
        var broadcastMessage by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showBroadcastDialog = false },
            title = { Text(stringResource(R.string.admin_broadcast_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.admin_broadcast_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = broadcastTitle,
                        onValueChange = { broadcastTitle = it },
                        label = { Text("Update Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_broadcast_title_input")
                    )
                    OutlinedTextField(
                        value = broadcastMessage,
                        onValueChange = { broadcastMessage = it },
                        label = { Text("Update Message") },
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth().testTag("admin_broadcast_message_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.publishAnnouncement(
                            title = broadcastTitle,
                            message = broadcastMessage
                        ) { ok ->
                            if (ok) showBroadcastDialog = false
                        }
                    },
                    modifier = Modifier.testTag("admin_broadcast_send_button")
                ) {
                    Text("Publish Update")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBroadcastDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

// ---------------- OVERVIEW TAB ----------------

@Composable
fun AdminOverviewTab(
    listings: List<PropertyListing>,
    users: List<UserProfile>,
    visitRequests: List<VisitRequest>,
    onNavigateToTab: (Int) -> Unit,
    onSeedData: () -> Unit,
    onAddProperty: () -> Unit,
    onOpenBroadcastDialog: () -> Unit = {}
) {
    val verifiedCount = listings.count { it.isVerified }
    val unverifiedCount = listings.count { !it.isVerified }
    val listerCount = users.count { it.role.equals("Room Lister", ignoreCase = true) }
    val finderCount = users.count { it.role.equals("Room Finder", ignoreCase = true) }
    val adminCount = users.count { it.role.equals("Admin", ignoreCase = true) }
    val pendingBookings = visitRequests.count { it.status.equals("Pending", ignoreCase = true) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Platform Summary",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )

        // Metrics Grid
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MetricCard(
                title = "Total Properties",
                value = listings.size.toString(),
                subtitle = "$verifiedCount Verified • $unverifiedCount Unverified",
                icon = Icons.Default.HomeWork,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f),
                onClick = { onNavigateToTab(1) }
            )
            MetricCard(
                title = "Total Users",
                value = users.size.toString(),
                subtitle = "$finderCount Finders • $listerCount Listers",
                icon = Icons.Default.People,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f),
                onClick = { onNavigateToTab(2) }
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MetricCard(
                title = "Visit Requests",
                value = visitRequests.size.toString(),
                subtitle = "$pendingBookings Pending Approval",
                icon = Icons.Default.Event,
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.weight(1f),
                onClick = { onNavigateToTab(3) }
            )
            MetricCard(
                title = "System Admins",
                value = adminCount.toString(),
                subtitle = "Active privilege holders",
                icon = Icons.Default.Shield,
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
                onClick = { onNavigateToTab(2) }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Quick Administrative Actions",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onAddProperty,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.AddHome, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Add New Property Listing")
                }

                OutlinedButton(
                    onClick = onSeedData,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.CloudSync, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Seed / Restore Default Hazaribagh Properties")
                }

                OutlinedButton(
                    onClick = onOpenBroadcastDialog,
                    modifier = Modifier.fillMaxWidth().testTag("admin_publish_update_button")
                ) {
                    Icon(Icons.Default.Campaign, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.admin_broadcast_title))
                }
            }
        }

        // Verification Queue Alert
        if (unverifiedCount > 0) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "$unverifiedCount Unverified Listing${if (unverifiedCount > 1) "s" else ""}",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = "Review and verify property submissions to maintain quality.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                    TextButton(onClick = { onNavigateToTab(1) }) {
                        Text("Review", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun MetricCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = title, style = MaterialTheme.typography.labelMedium, color = contentColor)
                Icon(imageVector = icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color = contentColor
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// ---------------- PROPERTIES TAB ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminPropertiesTab(
    listings: List<PropertyListing>,
    onToggleVerify: (id: String, verified: Boolean) -> Unit,
    onEditListing: (PropertyListing) -> Unit,
    onDeleteListing: (id: String, title: String) -> Unit,
    onAddProperty: () -> Unit,
    onViewDetails: (id: String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var filterVerifiedOnly by remember { mutableStateOf<Boolean?>(null) } // null = all, true = verified, false = unverified

    val filteredListings = listings.filter { listing ->
        val matchesSearch = listing.title.contains(searchQuery, ignoreCase = true) ||
                listing.locality.contains(searchQuery, ignoreCase = true) ||
                listing.ownerName.contains(searchQuery, ignoreCase = true)
        val matchesVerified = when (filterVerifiedOnly) {
            true -> listing.isVerified
            false -> !listing.isVerified
            null -> true
        }
        matchesSearch && matchesVerified
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddProperty,
                containerColor = MaterialTheme.colorScheme.primary
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Property")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Search properties, locality, host...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear")
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            // Filter Chips
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = filterVerifiedOnly == null,
                        onClick = { filterVerifiedOnly = null },
                        label = { Text("All (${listings.size})") }
                    )
                }
                item {
                    FilterChip(
                        selected = filterVerifiedOnly == true,
                        onClick = { filterVerifiedOnly = true },
                        label = { Text("Verified (${listings.count { it.isVerified }})") }
                    )
                }
                item {
                    FilterChip(
                        selected = filterVerifiedOnly == false,
                        onClick = { filterVerifiedOnly = false },
                        label = { Text("Unverified (${listings.count { !it.isVerified }})") }
                    )
                }
            }

            if (filteredListings.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No matching properties found", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 80.dp)
                ) {
                    itemsIndexed(
                        items = filteredListings,
                        key = { index, listing -> if (listing.id.isNotBlank()) "${listing.id}_$index" else "listing_$index" }
                    ) { _, listing ->
                        AdminPropertyCard(
                            listing = listing,
                            onToggleVerify = {
                                if (listing.id.isNotBlank()) onToggleVerify(listing.id, !listing.isVerified)
                            },
                            onEdit = { onEditListing(listing) },
                            onDelete = {
                                if (listing.id.isNotBlank()) onDeleteListing(listing.id, listing.title)
                            },
                            onView = {
                                if (listing.id.isNotBlank()) onViewDetails(listing.id)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AdminPropertyCard(
    listing: PropertyListing,
    onToggleVerify: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onView: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Thumbnail
                RoomeeAsyncImage(
                    imageUrl = listing.imageUrl.ifEmpty { "https://images.unsplash.com/photo-1522708323590-d24dbb6b0267?q=80&w=300" },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(10.dp))
                )

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = listing.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (listing.isVerified) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.primary)
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text("Verified", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        } else {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    "Unverified",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${listing.locality} • ₹${listing.rentPerMonth}/mo • ${normalizeRoomTypeDisplay(listing.roomType)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Host: ${listing.ownerName} (${listing.ownerPhone})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(8.dp))

            // Action Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Verify/Unverify Toggle Button
                FilledTonalButton(
                    onClick = onToggleVerify,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Icon(
                        if (listing.isVerified) Icons.Default.Cancel else Icons.Default.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (listing.isVerified) "Unverify" else "Verify",
                        style = MaterialTheme.typography.labelMedium
                    )
                }

                // Edit Button
                OutlinedButton(
                    onClick = onEdit,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit", modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Edit", style = MaterialTheme.typography.labelMedium)
                }

                // Delete Button
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Delete",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // View Details
                IconButton(
                    onClick = onView,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = "View",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

// ---------------- USERS TAB ----------------

@Composable
fun AdminUsersTab(
    users: List<UserProfile>,
    onChangeRole: (email: String, newRole: String) -> Unit,
    onEditUser: (UserProfile) -> Unit,
    onDeleteUser: (email: String, name: String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedRoleFilter by remember { mutableStateOf("All") }
    val roles = listOf("All", "Admin", "Room Lister", "Room Finder")

    val filteredUsers = users.filter { user ->
        val matchesSearch = user.name.contains(searchQuery, ignoreCase = true) ||
                user.email.contains(searchQuery, ignoreCase = true) ||
                user.phone.contains(searchQuery, ignoreCase = true) ||
                user.universityOrWorkplace.contains(searchQuery, ignoreCase = true)
        val matchesRole = if (selectedRoleFilter == "All") true else user.role.equals(selectedRoleFilter, ignoreCase = true)
        matchesSearch && matchesRole
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            label = { Text("Search users by name, email, phone...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear")
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(12.dp)
        )

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(roles) { role ->
                FilterChip(
                    selected = selectedRoleFilter == role,
                    onClick = { selectedRoleFilter = role },
                    label = { Text(role) }
                )
            }
        }

        if (filteredUsers.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text("No users found matching search criteria", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    items = filteredUsers,
                    key = { index, user -> if (user.email.isNotBlank()) "${user.email}_$index" else "user_$index" }
                ) { _, user ->
                    AdminUserCard(
                        user = user,
                        onChangeRole = { newRole ->
                            if (user.email.isNotBlank()) onChangeRole(user.email, newRole)
                        },
                        onEdit = { onEditUser(user) },
                        onDelete = {
                            if (user.email.isNotBlank()) onDeleteUser(user.email, user.name)
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun AdminUserCard(
    user: UserProfile,
    onChangeRole: (String) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    var roleDropdownExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Avatar Circle
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = user.name.take(1).ifEmpty { user.email.take(1).uppercase() },
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = user.name.ifBlank { "Unnamed User" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = user.email,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (user.phone.isNotBlank()) {
                        Text(
                            text = "Phone: ${user.phone}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Role Badge with Dropdown Trigger
                Box {
                    AssistChip(
                        onClick = { roleDropdownExpanded = true },
                        label = { Text(user.role.ifBlank { "Room Finder" }, fontWeight = FontWeight.Bold) },
                        trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = when (user.role) {
                                "Admin" -> MaterialTheme.colorScheme.errorContainer
                                "Room Lister" -> MaterialTheme.colorScheme.primaryContainer
                                else -> MaterialTheme.colorScheme.secondaryContainer
                            }
                        )
                    )

                    DropdownMenu(
                        expanded = roleDropdownExpanded,
                        onDismissRequest = { roleDropdownExpanded = false }
                    ) {
                        listOf("Admin", "Room Lister", "Room Finder").forEach { roleOption ->
                            DropdownMenuItem(
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (user.role == roleOption) {
                                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                        }
                                        Text(roleOption, fontWeight = if (user.role == roleOption) FontWeight.Bold else FontWeight.Normal)
                                    }
                                },
                                onClick = {
                                    onChangeRole(roleOption)
                                    roleDropdownExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            if (user.universityOrWorkplace.isNotBlank() || user.bio.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                if (user.universityOrWorkplace.isNotBlank()) {
                    Text(
                        text = "Work/College: ${user.universityOrWorkplace}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (user.bio.isNotBlank()) {
                    Text(
                        text = "Bio: ${user.bio}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Edit User Details")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

// ---------------- BOOKINGS TAB ----------------

@Composable
fun AdminBookingsTab(
    requests: List<VisitRequest>,
    onUpdateStatus: (id: String, status: String) -> Unit,
    onDeleteRequest: (id: String, title: String) -> Unit
) {
    var filterStatus by remember { mutableStateOf("All") }
    val statuses = listOf("All", "Pending", "Accepted", "Rejected")

    val filtered = requests.filter {
        if (filterStatus == "All") true else it.status.equals(filterStatus, ignoreCase = true)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(statuses) { status ->
                FilterChip(
                    selected = filterStatus == status,
                    onClick = { filterStatus = status },
                    label = { Text(status) }
                )
            }
        }

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text("No booking / visit requests found", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    items = filtered,
                    key = { index, req -> if (req.id.isNotBlank()) "${req.id}_$index" else "req_$index" }
                ) { _, request ->
                    AdminBookingCard(
                        request = request,
                        onAccept = { if (request.id.isNotBlank()) onUpdateStatus(request.id, "Accepted") },
                        onReject = { if (request.id.isNotBlank()) onUpdateStatus(request.id, "Rejected") },
                        onResetPending = { if (request.id.isNotBlank()) onUpdateStatus(request.id, "Pending") },
                        onDelete = { if (request.id.isNotBlank()) onDeleteRequest(request.id, request.propertyTitle) }
                    )
                }
            }
        }
    }
}

@Composable
fun AdminBookingCard(
    request: VisitRequest,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    onResetPending: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    if (request.bookingCode.isNotBlank() || request.bookingType.isNotBlank()) {
                        Text(
                            text = listOfNotNull(
                                request.bookingType.takeIf { it.isNotBlank() },
                                request.bookingCode.takeIf { it.isNotBlank() }?.let { "#$it" }
                            ).joinToString(" • "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = request.propertyTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                StatusBadge(status = request.status)
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Applicant: ${request.requesterName.ifBlank { request.requesterEmail }}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Date: ${request.date} ${if (request.timeSlot.isNotBlank()) "(${request.timeSlot})" else if (request.bookingType == "Book Room") "(${request.roomsRequested} room(s))" else ""}",
                style = MaterialTheme.typography.bodyMedium
            )

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (request.status != "Accepted") {
                    Button(
                        onClick = onAccept,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.tertiary,
                            contentColor = MaterialTheme.colorScheme.onTertiary
                        ),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Accept")
                    }
                }

                if (request.status != "Rejected") {
                    OutlinedButton(
                        onClick = onReject,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reject")
                    }
                }

                if (request.status != "Pending") {
                    TextButton(onClick = onResetPending) {
                        Text("Reset")
                    }
                }

                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

// ---------------- EDIT DIALOGS ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminEditPropertyDialog(
    listing: PropertyListing,
    onDismiss: () -> Unit,
    onSave: (PropertyListing) -> Unit
) {
    var title by remember { mutableStateOf(listing.title) }
    val initialDistrict = remember(listing) { JharkhandDistricts.resolveDistrict(listing) }
    var selectedDistrict by remember { mutableStateOf(initialDistrict) }
    var districtExpanded by remember { mutableStateOf(false) }
    var locality by remember { mutableStateOf(listing.locality) }
    var rent by remember { mutableStateOf(listing.rentPerMonth.toString()) }
    var deposit by remember { mutableStateOf(listing.deposit.toString()) }
    var roomsAvailable by remember { mutableStateOf(listing.roomsAvailable.toString()) }
    var roomType by remember { mutableStateOf(normalizeRoomTypeDisplay(listing.roomType)) }
    var roomTypeExpanded by remember { mutableStateOf(false) }
    val showDepositInput = isBhkRoomType(roomType)
    var genderAllowed by remember {
        mutableStateOf(normalizeGenderDisplay(listing.genderAllowed).ifBlank { "Boys" })
    }
    var genderExpanded by remember { mutableStateOf(false) }
    var amenities by remember { mutableStateOf(listing.amenities) }
    var ownerName by remember { mutableStateOf(listing.ownerName) }
    var ownerPhone by remember { mutableStateOf(listing.ownerPhone) }
    var description by remember { mutableStateOf(listing.description) }
    var isVerified by remember { mutableStateOf(listing.isVerified) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Property", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Property Title") },
                    modifier = Modifier.fillMaxWidth()
                )
                ExposedDropdownMenuBox(
                    expanded = districtExpanded,
                    onExpandedChange = { districtExpanded = it },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = selectedDistrict,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("District (Jharkhand)") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = districtExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true)
                    )
                    ExposedDropdownMenu(
                        expanded = districtExpanded,
                        onDismissRequest = { districtExpanded = false }
                    ) {
                        JharkhandDistricts.names.forEach { dName ->
                            DropdownMenuItem(
                                text = { Text(dName) },
                                onClick = {
                                    selectedDistrict = dName
                                    districtExpanded = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = locality,
                    onValueChange = { locality = it },
                    label = { Text("Locality") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = rent,
                        onValueChange = { rent = it },
                        label = { Text("Rent (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    if (showDepositInput) {
                        OutlinedTextField(
                            value = deposit,
                            onValueChange = { deposit = it },
                            label = { Text("Deposit (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                OutlinedTextField(
                    value = roomsAvailable,
                    onValueChange = { roomsAvailable = it },
                    label = { Text("Rooms Available") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExposedDropdownMenuBox(
                        expanded = roomTypeExpanded,
                        onExpandedChange = { roomTypeExpanded = it },
                        modifier = Modifier.weight(1f)
                    ) {
                        OutlinedTextField(
                            value = roomType,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Room Type") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = roomTypeExpanded) },
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true)
                        )
                        ExposedDropdownMenu(
                            expanded = roomTypeExpanded,
                            onDismissRequest = { roomTypeExpanded = false }
                        ) {
                            listOf("Single Bed", "Double Bed", "1BHK", "2BHK", "3BHK").forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option) },
                                    onClick = {
                                        roomType = option
                                        if (!isBhkRoomType(option)) {
                                            deposit = "0"
                                        }
                                        roomTypeExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    ExposedDropdownMenuBox(
                        expanded = genderExpanded,
                        onExpandedChange = { genderExpanded = it },
                        modifier = Modifier.weight(1f)
                    ) {
                        OutlinedTextField(
                            value = genderAllowed,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Tenant Allowed") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = genderExpanded) },
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true)
                        )
                        ExposedDropdownMenu(
                            expanded = genderExpanded,
                            onDismissRequest = { genderExpanded = false }
                        ) {
                            listOf("Boys", "Girls").forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option) },
                                    onClick = {
                                        genderAllowed = option
                                        genderExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = amenities,
                    onValueChange = { amenities = it },
                    label = { Text("Amenities (comma separated)") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = ownerName,
                    onValueChange = { ownerName = it },
                    label = { Text("Host Name") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = ownerPhone,
                    onValueChange = { ownerPhone = it },
                    label = { Text("Host Phone") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = isVerified,
                        onCheckedChange = { isVerified = it }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Mark as Verified Listing")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val districtChanged = !selectedDistrict.equals(initialDistrict, ignoreCase = true)
                    val districtMeta = JharkhandDistricts.findByNameOrAlias(selectedDistrict)
                    val updated = listing.copy(
                        title = title.trim(),
                        locality = JharkhandDistricts.buildLocalityWithDistrict(locality, selectedDistrict),
                        rentPerMonth = rent.toIntOrNull()?.coerceAtLeast(0) ?: listing.rentPerMonth,
                        deposit = effectiveDeposit(roomType, deposit.toIntOrNull() ?: listing.deposit),
                        roomsAvailable = roomsAvailable.toIntOrNull()?.coerceAtLeast(1) ?: listing.roomsAvailable,
                        roomType = roomType.trim(),
                        genderAllowed = genderAllowed.trim(),
                        amenities = amenities.trim(),
                        lat = if (districtChanged) (districtMeta?.lat ?: listing.lat) else listing.lat,
                        lng = if (districtChanged) (districtMeta?.lng ?: listing.lng) else listing.lng,
                        ownerName = ownerName.trim(),
                        ownerPhone = ownerPhone.trim(),
                        description = description.trim(),
                        isVerified = isVerified
                    )
                    onSave(updated)
                },
                enabled = title.isNotBlank() && locality.isNotBlank()
            ) {
                Text("Save Changes")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun AdminEditUserDialog(
    user: UserProfile,
    onDismiss: () -> Unit,
    onSave: (UserProfile) -> Unit
) {
    var name by remember { mutableStateOf(user.name) }
    var phone by remember { mutableStateOf(user.phone) }
    var role by remember { mutableStateOf(user.role) }
    var workplace by remember { mutableStateOf(user.universityOrWorkplace) }
    var bio by remember { mutableStateOf(user.bio) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit User Account", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Email: ${user.email}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Full Name") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone Number") },
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Role:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("Admin", "Room Lister", "Room Finder")) { r ->
                        FilterChip(
                            selected = role == r,
                            onClick = { role = r },
                            label = { Text(r) }
                        )
                    }
                }
                OutlinedTextField(
                    value = workplace,
                    onValueChange = { workplace = it },
                    label = { Text("College / Workplace") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it },
                    label = { Text("Bio") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val updated = user.copy(
                        name = name,
                        phone = phone,
                        role = role,
                        universityOrWorkplace = workplace,
                        bio = bio
                    )
                    onSave(updated)
                }
            ) {
                Text("Save User")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
