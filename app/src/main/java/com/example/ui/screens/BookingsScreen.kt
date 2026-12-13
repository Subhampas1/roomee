package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Hotel
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.PropertyListing
import com.example.data.VisitRequest
import com.example.data.isBhkRoomType
import com.example.ui.components.AuthBottomSheet
import com.example.ui.components.ChatSheet
import com.example.ui.components.RoomeeAsyncImage
import com.example.ui.components.ScrollToTopFab
import com.example.ui.components.StatusBadge
import com.example.ui.theme.RejectedCrimson
import com.example.ui.theme.VerifiedEmerald
import com.example.viewmodel.RoomeeViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookingsScreen(
    viewModel: RoomeeViewModel,
    onExploreClick: (() -> Unit)? = null,
    onPropertyClick: ((String) -> Unit)? = null
) {
    val visitRequests by viewModel.visitRequests.collectAsStateWithLifecycle()
    val userRole by viewModel.userRole.collectAsStateWithLifecycle()
    val currentUserEmail by viewModel.currentUserEmail.collectAsStateWithLifecycle()
    val currentUserProfile by viewModel.currentUserProfile.collectAsStateWithLifecycle()
    val allListings by viewModel.allListingsRaw.collectAsStateWithLifecycle()
    val allUsers by viewModel.allUsers.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var showAuthSheet by remember { mutableStateOf(false) }
    var selectedRequestForChat by remember { mutableStateOf<VisitRequest?>(null) }
    var statusFilter by remember { mutableStateOf("All") }
    var searchQuery by remember { mutableStateOf("") }
    var showSearchBar by remember { mutableStateOf(false) }
    var visibleLimit by remember { mutableIntStateOf(8) }
    var listerScope by remember { mutableStateOf("Incoming") } // "Incoming" vs "My Sent"
    var requestPendingHostAction by remember { mutableStateOf<Pair<VisitRequest, String>?>(null) }
    var requestToCancel by remember { mutableStateOf<VisitRequest?>(null) }

    selectedRequestForChat?.let { request ->
        if (request.propertyId.isNotBlank() && request.requesterEmail.isNotBlank()) {
            val listing = allListings.find { it.id == request.propertyId }
            val isRequester = request.requesterEmail.equals(currentUserEmail.orEmpty(), ignoreCase = true)
            val isOwner = request.ownerEmail.equals(currentUserEmail.orEmpty(), ignoreCase = true) ||
                listing?.ownerEmail?.equals(currentUserEmail.orEmpty(), ignoreCase = true) == true
            val isHostOrAdmin = userRole == "Admin" || (!isRequester && isOwner)
            val chatParticipantTitle = if (isHostOrAdmin) {
                request.requesterName.ifBlank { request.requesterEmail }
            } else {
                listing?.ownerName?.ifBlank { "Property Host" } ?: "Property Host"
            }

            ChatSheet(
                propertyId = request.propertyId,
                finderEmail = request.requesterEmail,
                chatTitle = chatParticipantTitle,
                propertySubtitle = request.propertyTitle.ifBlank { "Booking Inquiry" },
                otherPartyLabel = if (isHostOrAdmin) "Applicant" else "Host",
                viewModel = viewModel,
                onDismissRequest = { selectedRequestForChat = null }
            )
        } else {
            selectedRequestForChat = null
        }
    }

    if (showAuthSheet) {
        AuthBottomSheet(
            viewModel = viewModel,
            title = "Sign In to View Bookings",
            subtitle = "Track your reservations, visit passes, and host approvals",
            onDismissRequest = { showAuthSheet = false },
            onAuthComplete = { showAuthSheet = false }
        )
    }

    requestPendingHostAction?.let { (request, targetStatus) ->
        var hostNote by remember {
            mutableStateOf(
                if (targetStatus == "Accepted") "Approved! Please reach out before arrival."
                else "Unable to accommodate this request at the moment."
            )
        }
        AlertDialog(
            onDismissRequest = { requestPendingHostAction = null },
            title = {
                Text(
                    text = if (targetStatus == "Accepted") "Confirm Booking Request" else "Decline Booking Request",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "${request.bookingType} by ${request.requesterName.ifBlank { request.requesterEmail }} for ${request.propertyTitle} (${request.date}).",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = hostNote,
                        onValueChange = { hostNote = it },
                        label = { Text("Message to Applicant (Optional)") },
                        minLines = 2,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (request.id.isNotBlank()) {
                            viewModel.updateVisitStatus(request.id, targetStatus, hostNote)
                        }
                        requestPendingHostAction = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (targetStatus == "Accepted") VerifiedEmerald else RejectedCrimson
                    )
                ) {
                    Text(if (targetStatus == "Accepted") "Confirm" else "Decline")
                }
            },
            dismissButton = {
                TextButton(onClick = { requestPendingHostAction = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    requestToCancel?.let { request ->
        AlertDialog(
            onDismissRequest = { requestToCancel = null },
            title = { Text("Cancel Booking Request?", fontWeight = FontWeight.Bold) },
            text = {
                Text("Cancel your ${request.bookingType.lowercase()} request for ${request.propertyTitle} on ${request.date}?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (request.id.isNotBlank()) {
                            viewModel.updateVisitStatus(request.id, "Cancelled")
                        }
                        requestToCancel = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Yes, Cancel")
                }
            },
            dismissButton = {
                TextButton(onClick = { requestToCancel = null }) {
                    Text("Keep Request")
                }
            }
        )
    }

    if (currentUserProfile == null) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Bookings & Visits", fontWeight = FontWeight.ExtraBold) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
                )
            }
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .padding(28.dp)
                            .fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Surface(
                            modifier = Modifier.size(72.dp),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Assignment,
                                contentDescription = null,
                                modifier = Modifier.padding(18.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            text = "Your Booking Passes",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Sign in to reserve rooms, schedule verified property visits, and track host confirmations in real time.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = { showAuthSheet = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("bookings_signin_button"),
                            shape = MaterialTheme.shapes.large
                        ) {
                            Text("Sign In to Continue", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        return
    }

    val role = userRole ?: "Room Finder"
    val myEmail = currentUserEmail.orEmpty()

    val roleScopedRequests = remember(visitRequests, role, listerScope, myEmail) {
        if (role == "Room Lister") {
            if (listerScope == "Incoming") {
                visitRequests.filter {
                    it.ownerEmail.equals(myEmail, ignoreCase = true) ||
                        !it.requesterEmail.equals(myEmail, ignoreCase = true)
                }
            } else {
                visitRequests.filter { it.requesterEmail.equals(myEmail, ignoreCase = true) }
            }
        } else {
            visitRequests
        }
    }

    val filteredRequests = remember(roleScopedRequests, statusFilter, searchQuery) {
        val byStatus = when (statusFilter) {
            "Pending" -> roleScopedRequests.filter { it.status.equals("Pending", ignoreCase = true) }
            "Accepted" -> roleScopedRequests.filter { it.status.equals("Accepted", ignoreCase = true) }
            "Closed" -> roleScopedRequests.filter {
                it.status.equals("Rejected", ignoreCase = true) || it.status.equals("Cancelled", ignoreCase = true)
            }
            else -> roleScopedRequests
        }
        if (searchQuery.isBlank()) {
            byStatus
        } else {
            val q = searchQuery.trim()
            byStatus.filter { req ->
                req.propertyTitle.contains(q, ignoreCase = true) ||
                    req.locality.contains(q, ignoreCase = true) ||
                    req.bookingCode.contains(q, ignoreCase = true) ||
                    req.requesterName.contains(q, ignoreCase = true) ||
                    req.requesterEmail.contains(q, ignoreCase = true)
            }
        }
    }

    val pagedRequests = remember(filteredRequests, visibleLimit) {
        filteredRequests.take(visibleLimit)
    }
    val hasMoreRequests = pagedRequests.size < filteredRequests.size
    val showScrollToTop by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 1 }
    }

    LaunchedEffect(statusFilter, searchQuery, listerScope) {
        visibleLimit = 8
    }

    LaunchedEffect(listState, hasMoreRequests, filteredRequests.size) {
        snapshotFlow {
            val info = listState.layoutInfo
            val total = info.totalItemsCount
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            total > 0 && lastVisible >= (total - 2).coerceAtLeast(0)
        }
            .distinctUntilChanged()
            .collect { nearEnd ->
                if (nearEnd && hasMoreRequests) {
                    visibleLimit = (visibleLimit + 8).coerceAtMost(filteredRequests.size)
                }
            }
    }

    val pendingCount = roleScopedRequests.count { it.status.equals("Pending", ignoreCase = true) }
    val acceptedCount = roleScopedRequests.count { it.status.equals("Accepted", ignoreCase = true) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (role == "Room Lister") "Booking Desk" else "My Bookings",
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "${roleScopedRequests.size} total • $pendingCount pending • $acceptedCount confirmed",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            if (showSearchBar) {
                                searchQuery = ""
                                showSearchBar = false
                            } else {
                                showSearchBar = true
                            }
                        },
                        modifier = Modifier.testTag("bookings_search_toggle")
                    ) {
                        Icon(
                            imageVector = if (showSearchBar) Icons.Default.Close else Icons.Default.Search,
                            contentDescription = if (showSearchBar) "Close Search" else "Search Bookings"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (role == "Room Lister") {
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    SegmentedButton(
                        selected = listerScope == "Incoming",
                        onClick = { listerScope = "Incoming" },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                    ) {
                        Text("Incoming Requests")
                    }
                    SegmentedButton(
                        selected = listerScope == "My Sent",
                        onClick = { listerScope = "My Sent" },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                    ) {
                        Text("My Sent Bookings")
                    }
                }
            }

            val filterChips = listOf(
                "All" to roleScopedRequests.size,
                "Pending" to pendingCount,
                "Accepted" to acceptedCount,
                "Closed" to roleScopedRequests.count { it.status == "Rejected" || it.status == "Cancelled" }
            )

            AnimatedVisibility(
                visible = showSearchBar || searchQuery.isNotEmpty(),
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                TextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search booking code, property, or applicant...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear")
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("bookings_search_input"),
                    shape = CircleShape,
                    singleLine = true,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    )
                )
            }

            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filterChips) { (label, count) ->
                    FilterChip(
                        selected = statusFilter == label,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            statusFilter = label
                        },
                        label = { Text("$label ($count)") }
                    )
                }
            }

            if (filteredRequests.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            modifier = Modifier.size(72.dp),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Icon(
                                imageVector = Icons.Default.EventAvailable,
                                contentDescription = null,
                                modifier = Modifier.padding(18.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            text = if (statusFilter == "All") "No bookings yet" else "No $statusFilter bookings",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (role == "Room Lister" && listerScope == "Incoming") {
                                "Incoming visit schedules and room reservations for your listings will appear here."
                            } else {
                                "Browse verified rooms and send a visit or reservation request to get started."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        if (onExploreClick != null && (role != "Room Lister" || listerScope != "Incoming")) {
                            Button(
                                onClick = onExploreClick,
                                shape = MaterialTheme.shapes.large
                            ) {
                                Icon(Icons.Default.Explore, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Explore Rooms")
                            }
                        }
                    }
                }
            } else {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    val pullToRefreshState = rememberPullToRefreshState()
                    var refreshRequestCount by remember { mutableIntStateOf(0) }
                    LaunchedEffect(isRefreshing, refreshRequestCount) {
                        if (!isRefreshing) {
                            yield()
                            if (!isRefreshing && pullToRefreshState.distanceFraction > 0f) {
                                pullToRefreshState.animateToHidden()
                            }
                        }
                    }
                    PullToRefreshBox(
                        isRefreshing = isRefreshing,
                        onRefresh = {
                            refreshRequestCount++
                            viewModel.refreshListings()
                        },
                        state = pullToRefreshState,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("bookings_list"),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 84.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            itemsIndexed(
                                items = pagedRequests,
                                key = { index, req -> if (req.id.isNotBlank()) "${req.id}_$index" else "req_$index" }
                            ) { _, request ->
                                val listing = allListings.find { it.id == request.propertyId }
                                val isRequester = request.requesterEmail.equals(myEmail, ignoreCase = true)
                                val isOwner = request.ownerEmail.equals(myEmail, ignoreCase = true) ||
                                    listing?.ownerEmail?.equals(myEmail, ignoreCase = true) == true
                                val isHostOrAdmin = role == "Admin" || (!isRequester && isOwner)
                                // Strict privacy: only owners/admins can see or call the applicant's mobile number;
                                // regular users NEVER receive or see ownerPhone.
                                val applicantPhone = if (isHostOrAdmin) {
                                    request.requesterPhone.ifBlank {
                                        allUsers.find { it.email.equals(request.requesterEmail, ignoreCase = true) }?.phone.orEmpty()
                                    }.trim()
                                } else {
                                    ""
                                }

                                BookingPassCard(
                                    request = request,
                                    listing = listing,
                                    isHostOrAdmin = isHostOrAdmin,
                                    isRequester = isRequester,
                                    applicantPhone = applicantPhone,
                                    modifier = Modifier.animateItem(
                                        fadeInSpec = tween(220),
                                        fadeOutSpec = tween(180),
                                        placementSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                    ),
                                    onCopyCode = { code ->
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        clipboardManager.setText(AnnotatedString(code))
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.booking_code_copied, code),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    onOpenProperty = {
                                        if (request.propertyId.isNotBlank()) onPropertyClick?.invoke(request.propertyId)
                                    },
                                    onAccept = { requestPendingHostAction = request to "Accepted" },
                                    onReject = { requestPendingHostAction = request to "Rejected" },
                                    onCancel = { requestToCancel = request },
                                    onMessage = {
                                        if (request.propertyId.isNotBlank() && request.requesterEmail.isNotBlank()) {
                                            selectedRequestForChat = request
                                        } else {
                                            Toast.makeText(context, "Chat unavailable for this booking", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    onCallApplicant = {
                                        if (isHostOrAdmin && applicantPhone.isNotBlank()) {
                                            try {
                                                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$applicantPhone")))
                                            } catch (_: Exception) {
                                                Toast.makeText(context, "Unable to open phone dialer", Toast.LENGTH_SHORT).show()
                                            }
                                        } else {
                                            Toast.makeText(context, "Applicant phone number not available", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                )
                            }

                            if (hasMoreRequests) {
                                item(key = "load_more_bookings") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                visibleLimit = (visibleLimit + 8).coerceAtMost(filteredRequests.size)
                                            },
                                            shape = MaterialTheme.shapes.large
                                        ) {
                                            Text("Load More (${filteredRequests.size - pagedRequests.size} left)")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    ScrollToTopFab(
                        visible = showScrollToTop,
                        onClick = {
                            coroutineScope.launch { listState.animateScrollToItem(0) }
                        },
                        modifier = Modifier.align(Alignment.BottomEnd),
                        testTagName = "bookings_scroll_to_top_fab"
                    )
                }
            }
        }
    }
}

@Composable
fun BookingPassCard(
    request: VisitRequest,
    listing: PropertyListing?,
    isHostOrAdmin: Boolean,
    isRequester: Boolean,
    onOpenProperty: () -> Unit,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    onCancel: () -> Unit,
    onMessage: () -> Unit,
    onCallApplicant: () -> Unit,
    modifier: Modifier = Modifier,
    applicantPhone: String = "",
    onCopyCode: ((String) -> Unit)? = null
) {
    val thumbUrl = request.propertyImageUrl.ifBlank { listing?.imageUrl.orEmpty() }
    val locality = request.locality.ifBlank { listing?.locality.orEmpty() }
    val rent = if (request.monthlyRent > 0) request.monthlyRent else (listing?.rentPerMonth ?: 0)
    val deposit = if (request.securityDeposit > 0) request.securityDeposit else (listing?.deposit ?: 0)
    val isRoomBooking = request.bookingType == "Book Room"
    val isCallbackRequest = request.bookingType == "Callback Request" ||
        request.notes.startsWith("[Callback Request")
    val displayNote = remember(request.notes) {
        if (request.notes.startsWith("[Callback Request")) {
            request.notes.substringAfter("]", "").trim()
        } else {
            request.notes
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Reference & Status Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val badgeContainer = when {
                        isRoomBooking -> MaterialTheme.colorScheme.primaryContainer
                        isCallbackRequest -> MaterialTheme.colorScheme.tertiaryContainer
                        else -> MaterialTheme.colorScheme.secondaryContainer
                    }
                    val badgeContent = when {
                        isRoomBooking -> MaterialTheme.colorScheme.onPrimaryContainer
                        isCallbackRequest -> MaterialTheme.colorScheme.onTertiaryContainer
                        else -> MaterialTheme.colorScheme.onSecondaryContainer
                    }
                    Surface(
                        color = badgeContainer,
                        shape = CircleShape
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = when {
                                    isRoomBooking -> Icons.Default.Hotel
                                    isCallbackRequest -> Icons.Default.Phone
                                    else -> Icons.Default.EventAvailable
                                },
                                contentDescription = null,
                                modifier = Modifier.size(13.dp),
                                tint = badgeContent
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = when {
                                    isRoomBooking -> "Room Reservation"
                                    isCallbackRequest -> "Callback Request"
                                    else -> "Property Visit"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeContent
                            )
                        }
                    }

                    if (request.bookingCode.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(enabled = onCopyCode != null) {
                                    onCopyCode?.invoke("#${request.bookingCode}")
                                }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "#${request.bookingCode}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold
                            )
                            if (onCopyCode != null) {
                                Spacer(modifier = Modifier.width(3.dp))
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copy booking code",
                                    modifier = Modifier.size(11.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                StatusBadge(status = request.status)
            }

            // Property Header Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(onClick = onOpenProperty),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RoomeeAsyncImage(
                    imageUrl = thumbUrl,
                    contentDescription = request.propertyTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(60.dp)
                        .clip(MaterialTheme.shapes.medium)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = request.propertyTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (locality.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.LocationOn,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = locality,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (isHostOrAdmin && request.requesterName.isNotBlank()) {
                        Text(
                            text = "Applicant: ${request.requesterName}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // 3-Step Visual Progress Timeline
            BookingStatusTimeline(status = request.status)

            // Structured Metadata Surface
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                shape = MaterialTheme.shapes.medium
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = when {
                                    isRoomBooking -> "Move-in: ${request.date}"
                                    isCallbackRequest -> "Requested: ${request.date}"
                                    else -> "Visit: ${request.date}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (!isRoomBooking && request.timeSlot.isNotBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(request.timeSlot, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            }
                        } else if (isRoomBooking) {
                            Text(
                                text = "${request.roomsRequested} Room(s) • ${request.stayDurationMonths} Mo",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    if (isRoomBooking && rent > 0) {
                        val showDepositLine = (listing == null && deposit > 0) ||
                            (listing != null && isBhkRoomType(listing.roomType) && deposit > 0)
                        val effectiveDeposit = if (showDepositLine) deposit else 0
                        val totalMoveIn = rent * request.roomsRequested + effectiveDeposit
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (showDepositLine) {
                                    "Rent ₹${rent * request.roomsRequested}/mo + Deposit ₹$effectiveDeposit"
                                } else {
                                    "Rent ₹${rent * request.roomsRequested}/mo"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Move-in ₹$totalMoveIn",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    if (isHostOrAdmin) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Phone,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Applicant Mobile:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = applicantPhone.ifBlank { "Not provided" },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (applicantPhone.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("applicant_phone_text")
                            )
                        }
                    } else if (isCallbackRequest) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Host will call you on ${request.requesterPhone.ifBlank { "your number" }} • Owner number private",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (displayNote.isNotBlank()) {
                Text(
                    text = "Note: \"$displayNote\"",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (request.hostResponseNote.isNotBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = "Host reply: ${request.hostResponseNote}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }

            // Communication & Action Controls (Owners can directly call applicants; users never see owner phone)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onMessage,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("booking_message_button"),
                    shape = MaterialTheme.shapes.medium,
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Message")
                }

                if (isHostOrAdmin) {
                    Button(
                        onClick = onCallApplicant,
                        enabled = applicantPhone.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("booking_call_applicant_button"),
                        shape = MaterialTheme.shapes.medium,
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.call_applicant_cta),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (isRequester && request.status == "Pending") {
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Cancel")
                    }
                }
            }

            if (request.status == "Pending" && isHostOrAdmin) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onReject,
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = RejectedCrimson)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Decline", fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = onAccept,
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(containerColor = VerifiedEmerald)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Confirm", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun BookingStatusTimeline(status: String) {
    val normalized = status.lowercase()
    val stepIndex = when (normalized) {
        "accepted", "confirmed", "rejected", "cancelled" -> 2
        else -> 1
    }
    val terminalLabel = when (normalized) {
        "accepted", "confirmed" -> "Confirmed"
        "rejected" -> "Declined"
        "cancelled" -> "Cancelled"
        else -> "Confirmation"
    }
    val terminalColor = when (normalized) {
        "accepted", "confirmed" -> VerifiedEmerald
        "rejected", "cancelled" -> RejectedCrimson
        else -> MaterialTheme.colorScheme.outline
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TimelineNode(label = "Requested", active = true, color = MaterialTheme.colorScheme.primary)
        HorizontalDivider(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 4.dp),
            thickness = 2.dp,
            color = MaterialTheme.colorScheme.primary
        )
        TimelineNode(
            label = "Host Review",
            active = stepIndex >= 1,
            color = if (stepIndex == 1) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
        )
        HorizontalDivider(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 4.dp),
            thickness = 2.dp,
            color = if (stepIndex >= 2) terminalColor else MaterialTheme.colorScheme.outlineVariant
        )
        TimelineNode(
            label = terminalLabel,
            active = stepIndex >= 2,
            color = if (stepIndex >= 2) terminalColor else MaterialTheme.colorScheme.outlineVariant
        )
    }
}

@Composable
private fun TimelineNode(label: String, active: Boolean, color: androidx.compose.ui.graphics.Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(if (active) color else MaterialTheme.colorScheme.outlineVariant, CircleShape)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
        )
    }
}
