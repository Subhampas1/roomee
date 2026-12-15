@file:OptIn(ExperimentalSharedTransitionApi::class)
package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Bathtub
import androidx.compose.material.icons.filled.Bed
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.LocalLaundryService
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Wc
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.VisitRequest
import com.example.data.isBhkRoomType
import com.example.data.normalizeGenderDisplay
import com.example.data.normalizeRoomTypeDisplay
import com.example.ui.components.AuthBottomSheet
import com.example.ui.components.BookingBottomSheet
import com.example.ui.components.ChatSheet
import com.example.ui.components.FavoriteHeartButton
import com.example.ui.components.MapTileMath
import com.example.ui.components.RoomeeAsyncImage
import com.example.ui.components.RoomeeMapPreview
import com.example.ui.components.iconPressScale
import com.example.ui.components.rememberRoomeeHaptics
import com.example.ui.theme.VerifiedEmerald
import com.example.ui.theme.VerifiedEmeraldContainer
import com.example.utils.JharkhandDistricts
import com.example.utils.LocationUtils
import com.example.viewmodel.RoomeeViewModel
import kotlinx.coroutines.launch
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
    onViewBookings: (() -> Unit)? = null,
    autoOpenChat: Boolean = false,
    initialChatFinderEmail: String = "",
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null
) {
    val listings by viewModel.uiState.collectAsStateWithLifecycle()
    val allListings by viewModel.allListingsRaw.collectAsStateWithLifecycle()
    val property = listings.find { it.id == propertyId } ?: allListings.find { it.id == propertyId }
    val context = LocalContext.current
    val haptics = rememberRoomeeHaptics()

    var showBookingSheet by remember { mutableStateOf(false) }
    var bookingInitialMode by remember { mutableStateOf("Book Room") }
    var showChatSheet by remember { mutableStateOf(false) }
    var showCallbackDialog by remember { mutableStateOf(false) }
    var confirmedCallbackRequest by remember { mutableStateOf<VisitRequest?>(null) }
    var showAuthSheet by remember { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<String?>(null) }
    var showEditPropertyDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var galleryStartPage by remember { mutableStateOf<Int?>(null) }
    val currentUserProfile by viewModel.currentUserProfile.collectAsStateWithLifecycle()
    val currentUserEmail by viewModel.currentUserEmail.collectAsStateWithLifecycle()
    val favoriteIds by viewModel.favoritePropertyIds.collectAsStateWithLifecycle()
    val isFavorite = property != null && property.id.isNotBlank() && property.id in favoriteIds
    val isAdmin = currentUserProfile?.role == "Admin"
    val coroutineScope = rememberCoroutineScope()

    val cleanActiveEmail = currentUserEmail?.trim()?.lowercase().orEmpty()
    val cleanInitialFinder = initialChatFinderEmail.trim().lowercase()
    val canOpenRequestedChatThread = cleanActiveEmail.isNotBlank() && (
        cleanInitialFinder.isBlank() ||
            cleanInitialFinder == cleanActiveEmail ||
            property?.ownerEmail.equals(cleanActiveEmail, ignoreCase = true) ||
            isAdmin
        )

    LaunchedEffect(autoOpenChat, property?.id, cleanActiveEmail, canOpenRequestedChatThread) {
        if (autoOpenChat && property != null && canOpenRequestedChatThread) {
            showChatSheet = true
        }
    }

    if (isModal) {
        BackHandler { onBack() }
    }

    if (showAuthSheet) {
        AuthBottomSheet(
            viewModel = viewModel,
            title = "Sign In to Continue",
            subtitle = "Sign in to reserve rooms, request a callback, or message the host",
            onDismissRequest = {
                showAuthSheet = false
                pendingAction = null
            },
            onAuthComplete = {
                showAuthSheet = false
                when (pendingAction) {
                    "chat" -> showChatSheet = true
                    "book" -> showBookingSheet = true
                    "callback" -> showCallbackDialog = true
                }
                pendingAction = null
            }
        )
    }

    if (property == null) {
        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(16.dp)
                    .align(Alignment.TopStart)
            ) {
                Icon(
                    imageVector = if (isModal) Icons.Default.Close else Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back"
                )
            }
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Property not found", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = onBack) {
                    Text("Go Back")
                }
            }
        }
        return
    }

    val photos = remember(property.imageUrl, property.imageUrls) {
        val list = property.imageUrls
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toMutableList()
        if (property.imageUrl.isNotBlank() && !list.contains(property.imageUrl.trim())) {
            list.add(0, property.imageUrl.trim())
        }
        list.distinct()
    }

    val isBhk = isBhkRoomType(property.roomType)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 16.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = "₹${property.rentPerMonth}",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "/mo",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 2.dp)
                            )
                        }
                        if (isBhk && property.deposit > 0) {
                            Text(
                                text = "${stringResource(R.string.deposit_short)} ₹${property.deposit}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Button(
                        onClick = {
                            haptics.thump()
                            bookingInitialMode = if (property.roomsAvailable > 0) "Book Room" else "Schedule Visit"
                            if (currentUserProfile != null && !currentUserEmail.isNullOrBlank()) {
                                showBookingSheet = true
                            } else {
                                pendingAction = "book"
                                showAuthSheet = true
                            }
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("request_to_book_button"),
                        shape = MaterialTheme.shapes.large,
                        contentPadding = PaddingValues(horizontal = 22.dp)
                    ) {
                        Text(
                            text = stringResource(if (property.roomsAvailable > 0) R.string.book_room else R.string.schedule_visit),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 24.dp)
            ) {
            // Multi-Photo Carousel Hero
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
            ) {
                if (photos.isNotEmpty()) {
                    val pagerState = rememberPagerState(pageCount = { photos.size })
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize()
                    ) { page ->
                        val baseModifier = Modifier.fillMaxSize()
                        val imageModifier = if (
                            page == 0 &&
                            sharedTransitionScope != null &&
                            animatedVisibilityScope != null &&
                            !isModal &&
                            property.id.isNotBlank()
                        ) {
                            with(sharedTransitionScope) {
                                baseModifier.sharedElement(
                                    rememberSharedContentState(key = "image-${property.id}"),
                                    animatedVisibilityScope = animatedVisibilityScope
                                )
                            }
                        } else baseModifier

                        RoomeeAsyncImage(
                            imageUrl = photos[page],
                            contentDescription = "Property photo ${page + 1}",
                            modifier = imageModifier.clickable { galleryStartPage = page },
                            contentScale = ContentScale.Crop
                        )
                    }

                    if (photos.size > 1) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 52.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            repeat(photos.size) { index ->
                                val isCurrent = pagerState.currentPage == index
                                val dotWidth by animateDpAsState(
                                    targetValue = if (isCurrent) 20.dp else 7.dp,
                                    label = "pager_dot"
                                )
                                Box(
                                    modifier = Modifier
                                        .height(7.dp)
                                        .width(dotWidth)
                                        .clip(CircleShape)
                                        .background(
                                            if (isCurrent) Color.White else Color.White.copy(alpha = 0.45f)
                                        )
                                        .clickable {
                                            coroutineScope.launch { pagerState.animateScrollToPage(index) }
                                        }
                                )
                            }
                        }
                        Surface(
                            color = Color.Black.copy(alpha = 0.6f),
                            shape = CircleShape,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 16.dp, bottom = 28.dp)
                                .clickable { galleryStartPage = pagerState.currentPage }
                        ) {
                            Text(
                                text = "${pagerState.currentPage + 1} / ${photos.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }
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

                // Top dark scrim for floating controls
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(96.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent)
                            )
                        )
                )

                // Bottom fade into background
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(80.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, MaterialTheme.colorScheme.background)
                            )
                        )
                )

                // Verification / Availability pill
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 20.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (property.isVerified) {
                        Surface(
                            color = VerifiedEmeraldContainer,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, VerifiedEmerald.copy(alpha = 0.3f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Verified, contentDescription = null, tint = VerifiedEmerald, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.verified_label), style = MaterialTheme.typography.labelSmall, color = VerifiedEmerald)
                            }
                        }
                    }
                    Surface(
                        color = if (property.roomsAvailable > 0) MaterialTheme.colorScheme.surface.copy(alpha = 0.92f) else MaterialTheme.colorScheme.errorContainer,
                        shape = CircleShape
                    ) {
                        Text(
                            text = if (property.roomsAvailable > 0) "${property.roomsAvailable} Left" else "Full",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (property.roomsAvailable > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            if (isAdmin) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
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
                                text = if (property.isVerified) "Verified" else "Unverified",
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
                                onClick = {
                                    if (property.id.isNotBlank()) {
                                        viewModel.togglePropertyVerification(property.id, !property.isVerified)
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(if (property.isVerified) "Mark Unverified" else "Verify", style = MaterialTheme.typography.labelMedium)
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

            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Text(
                    text = property.title,
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 6.dp)
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.LocationOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = property.locality,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    val mapIconInteraction = remember { MutableInteractionSource() }
                    FilledTonalIconButton(
                        onClick = {
                            haptics.tap()
                            LocationUtils.openInMaps(
                                context = context,
                                title = property.title,
                                locality = property.locality,
                                lat = property.lat,
                                lng = property.lng
                            )
                        },
                        interactionSource = mapIconInteraction,
                        modifier = Modifier
                            .size(48.dp)
                            .iconPressScale(mapIconInteraction)
                            .testTag("details_view_in_map_button"),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                            contentColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Map,
                            contentDescription = stringResource(R.string.view_in_map),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                if (JharkhandDistricts.resolveDistrict(property) == "Hazaribagh") {
                    val landmarks = remember(property.lat, property.lng) {
                        listOf(
                            "VBU" to LocationUtils.calculateDistance(24.0110, 85.3620, property.lat, property.lng),
                            "St. Columba's" to LocationUtils.calculateDistance(23.9985, 85.3582, property.lat, property.lng),
                            "Annada College" to LocationUtils.calculateDistance(23.9900, 85.3595, property.lat, property.lng)
                        ).sortedBy { it.second }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        landmarks.forEach { (name, km) ->
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.NearMe,
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp),
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "$name • ${String.format(Locale.US, "%.1f", km)} km",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                RoomeeMapPreview(
                    lat = property.lat,
                    lng = property.lng,
                    label = property.locality.ifBlank { MapTileMath.formatCoordinates(property.lat, property.lng) },
                    actionLabel = stringResource(R.string.open_in_maps),
                    testTagName = "details_map_preview",
                    onClick = {
                        haptics.tap()
                        LocationUtils.openInMaps(
                            context = context,
                            title = property.title,
                            locality = property.locality,
                            lat = property.lat,
                            lng = property.lng
                        )
                    }
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Specs Grid Cards
                val normalizedRoomType = normalizeRoomTypeDisplay(property.roomType)
                val normalizedGender = normalizeGenderDisplay(property.genderAllowed).ifBlank { stringResource(R.string.all_stays) }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SpecTile(
                        icon = Icons.Default.MeetingRoom,
                        label = stringResource(R.string.type_label),
                        value = normalizedRoomType,
                        modifier = Modifier.weight(1f)
                    )
                    SpecTile(
                        icon = Icons.Default.Bed,
                        label = stringResource(R.string.available_label),
                        value = "${property.roomsAvailable}",
                        modifier = Modifier.weight(1f)
                    )
                    SpecTile(
                        icon = Icons.Default.Wc,
                        label = stringResource(R.string.preference_label),
                        value = normalizedGender,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Concise Rent Card (Security Deposit shown for BHKs only)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(stringResource(R.string.monthly_rent), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("₹${property.rentPerMonth}/mo", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        }
                        if (isBhk) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(stringResource(R.string.security_deposit), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("₹${property.deposit}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                if (property.description.isNotBlank()) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)

                    Text(
                        text = stringResource(R.string.about_this_stay),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = property.description,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)

                Text(
                    text = stringResource(R.string.amenities_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(14.dp))

                val amenitiesList = property.amenities.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                if (amenitiesList.isEmpty()) {
                    Text("No amenities listed", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        amenitiesList.forEach { amenity ->
                            val (icon, tintColor) = getAmenityIconAndColor(amenity, MaterialTheme.colorScheme.primary)
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Icon(imageVector = icon, contentDescription = null, tint = tintColor, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(text = amenity, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)

                // Host Section
                Text(
                    text = stringResource(R.string.hosted_by),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(12.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(54.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    val initial = property.ownerName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "H"
                                    Text(
                                        text = initial,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = property.ownerName.ifBlank { stringResource(R.string.verified_host) },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(14.dp), tint = VerifiedEmerald)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(R.string.verified_host),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        val isOwnerViewing = !currentUserEmail.isNullOrBlank() &&
                            property.ownerEmail.equals(currentUserEmail, ignoreCase = true)

                        Spacer(modifier = Modifier.height(14.dp))

                        if (isOwnerViewing && !isAdmin) {
                            FilledTonalButton(
                                onClick = {
                                    if (onViewBookings != null) {
                                        onViewBookings()
                                    } else {
                                        Toast.makeText(
                                            context,
                                            "Open the Bookings tab to chat with or call applicants.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("details_owner_manage_button"),
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Icon(Icons.Default.EventAvailable, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Manage Inquiries & Callbacks")
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        haptics.tap()
                                        if (!currentUserEmail.isNullOrBlank()) {
                                            if (property.id.isNotBlank()) showChatSheet = true
                                        } else {
                                            pendingAction = "chat"
                                            showAuthSheet = true
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("details_message_host_button"),
                                    shape = MaterialTheme.shapes.medium
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Message, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.message_cta),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                OutlinedButton(
                                    onClick = {
                                        haptics.tap()
                                        if (currentUserProfile != null && !currentUserEmail.isNullOrBlank()) {
                                            showCallbackDialog = true
                                        } else {
                                            pendingAction = "callback"
                                            showAuthSheet = true
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("details_request_call_button"),
                                    shape = MaterialTheme.shapes.medium
                                ) {
                                    Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.request_call_cta),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(32.dp))
            }
        }

        // Top Floating Actions (Back + Share)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val backInteraction = remember { MutableInteractionSource() }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                shadowElevation = 4.dp,
                modifier = Modifier
                    .size(48.dp)
                    .iconPressScale(backInteraction)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = backInteraction,
                        indication = LocalIndication.current
                    ) {
                        haptics.tap()
                        onBack()
                    }
            ) {
                Icon(
                    imageVector = if (isModal) Icons.Default.Close else Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    modifier = Modifier.padding(12.dp),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (property.id.isNotBlank()) {
                    FavoriteHeartButton(
                        isFavorite = isFavorite,
                        onToggle = { viewModel.toggleFavorite(property.id) },
                        modifier = Modifier.size(48.dp),
                        testTagName = "details_favorite_button"
                    )
                }

                val shareInteraction = remember { MutableInteractionSource() }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .size(48.dp)
                        .iconPressScale(shareInteraction)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = shareInteraction,
                            indication = LocalIndication.current
                        ) {
                            haptics.tap()
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(
                                    Intent.EXTRA_TEXT,
                                    "Check out ${property.title} in ${property.locality} on Roomee — ₹${property.rentPerMonth}/mo (${property.roomsAvailable} room(s) available)."
                                )
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Share Property"))
                        }
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = "Share Property",
                        modifier = Modifier.padding(12.dp),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
    }

    val chatUserEmail = currentUserEmail
    val resolvedChatFinder = if (
        cleanInitialFinder.isNotBlank() &&
        !chatUserEmail.isNullOrBlank() &&
        (cleanInitialFinder.equals(chatUserEmail, ignoreCase = true) ||
            property.ownerEmail.equals(chatUserEmail, ignoreCase = true) ||
            isAdmin)
    ) {
        cleanInitialFinder
    } else {
        chatUserEmail.orEmpty()
    }
    if (showChatSheet && !chatUserEmail.isNullOrBlank() && resolvedChatFinder.isNotBlank() && property.id.isNotBlank()) {
        val isHostView = !chatUserEmail.equals(resolvedChatFinder, ignoreCase = true)
        ChatSheet(
            propertyId = property.id,
            finderEmail = resolvedChatFinder,
            chatTitle = if (isHostView) "Applicant Chat" else property.ownerName.ifBlank { "Property Host" },
            propertySubtitle = property.title,
            otherPartyLabel = if (isHostView) "Applicant" else "Host",
            viewModel = viewModel,
            onDismissRequest = { showChatSheet = false }
        )
    }

    if (showCallbackDialog) {
        CallbackRequestDialog(
            propertyTitle = property.title,
            hostName = property.ownerName.ifBlank { "the host" },
            initialPhone = currentUserProfile?.phone.orEmpty(),
            onDismiss = { showCallbackDialog = false },
            onSubmit = { phone, timeWindow, note, onDone ->
                val dateFmt = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
                val todayDate = dateFmt.format(Date())
                viewModel.submitVisitRequest(
                    propertyId = property.id,
                    propertyTitle = property.title,
                    date = todayDate,
                    timeSlot = timeWindow,
                    ownerEmail = property.ownerEmail,
                    bookingType = "Callback Request",
                    notes = note,
                    contactPhone = phone
                ) { ok, created ->
                    onDone()
                    if (ok) {
                        showCallbackDialog = false
                        confirmedCallbackRequest = created
                    }
                }
            }
        )
    }

    confirmedCallbackRequest?.let { created ->
        AlertDialog(
            onDismissRequest = { confirmedCallbackRequest = null },
            title = { Text("Callback Request Sent!", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = created.requesterPhone,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (created.bookingCode.isNotBlank()) {
                        Text(
                            text = "#${created.bookingCode} • ${created.timeSlot}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            },
            confirmButton = {
                if (onViewBookings != null) {
                    Button(
                        onClick = {
                            confirmedCallbackRequest = null
                            onViewBookings()
                        }
                    ) {
                        Text("View Bookings")
                    }
                } else {
                    Button(onClick = { confirmedCallbackRequest = null }) {
                        Text("Done")
                    }
                }
            },
            dismissButton = {
                if (onViewBookings != null) {
                    TextButton(onClick = { confirmedCallbackRequest = null }) {
                        Text("Close")
                    }
                }
            }
        )
    }

    if (showBookingSheet) {
        BookingBottomSheet(
            property = property,
            userProfile = currentUserProfile,
            viewModel = viewModel,
            initialMode = bookingInitialMode,
            onDismissRequest = { showBookingSheet = false },
            onViewBookings = onViewBookings
        )
    }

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

    if (showDeleteConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            title = { Text("Delete Property", fontWeight = FontWeight.Bold) },
            text = { Text("Are you sure you want to permanently delete \"${property.title}\"? This action cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = {
                        if (property.id.isNotBlank()) {
                            viewModel.deleteListing(property.id) {
                                showDeleteConfirmDialog = false
                                onBack()
                            }
                        } else {
                            showDeleteConfirmDialog = false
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

    galleryStartPage?.let { initialPage ->
        if (photos.isNotEmpty()) {
            FullScreenPhotoGalleryDialog(
                photos = photos,
                initialPage = initialPage.coerceIn(0, photos.lastIndex),
                title = property.title,
                onDismiss = { galleryStartPage = null }
            )
        }
    }
}

@Composable
private fun FullScreenPhotoGalleryDialog(
    photos: List<String>,
    initialPage: Int,
    title: String,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { photos.size })
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .testTag("photo_gallery_dialog"),
            color = Color.Black
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    var scale by remember(page) { mutableFloatStateOf(1f) }
                    var offsetX by remember(page) { mutableFloatStateOf(0f) }
                    var offsetY by remember(page) { mutableFloatStateOf(0f) }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(page) {
                                detectTapGestures(
                                    onDoubleTap = {
                                        if (scale > 1.05f) {
                                            scale = 1f
                                            offsetX = 0f
                                            offsetY = 0f
                                        } else {
                                            scale = 2.2f
                                        }
                                    }
                                )
                            }
                            .pointerInput(page) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    val nextScale = (scale * zoom).coerceIn(1f, 4f)
                                    scale = nextScale
                                    if (nextScale > 1f) {
                                        offsetX += pan.x
                                        offsetY += pan.y
                                    } else {
                                        offsetX = 0f
                                        offsetY = 0f
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        RoomeeAsyncImage(
                            imageUrl = photos[page],
                            contentDescription = "$title photo ${page + 1}",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                    translationX = offsetX
                                    translationY = offsetY
                                }
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.6f),
                        shape = CircleShape
                    ) {
                        Text(
                            text = "${pagerState.currentPage + 1} / ${photos.size} • Double-tap to zoom",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                            .testTag("close_gallery_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close Gallery", tint = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun SpecTile(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun getAmenityIconAndColor(amenity: String, defaultColor: Color): Pair<ImageVector, Color> {
    val isDark = com.example.ui.theme.LocalRoomeeDarkTheme.current
    val lower = amenity.lowercase()
    return when {
        lower.contains("wifi") || lower.contains("wi-fi") || lower.contains("internet") ->
            Pair(Icons.Default.Wifi, if (isDark) Color(0xFF7CC0FF) else Color(0xFF155FA8))
        lower.contains("laundry") || lower.contains("washing") ->
            Pair(Icons.Default.LocalLaundryService, if (isDark) Color(0xFF5EEAD4) else Color(0xFF007A85))
        lower.contains("bath") || lower.contains("attached") ->
            Pair(Icons.Default.Bathtub, if (isDark) Color(0xFF6EE7B7) else Color(0xFF0E7458))
        lower.contains("kitchen") || lower.contains("cook") ->
            Pair(Icons.Default.Kitchen, if (isDark) Color(0xFFFDBA74) else Color(0xFFD94F1C))
        lower.contains("tv") || lower.contains("television") ->
            Pair(Icons.Default.Tv, if (isDark) Color(0xFFD8B4FE) else Color(0xFF6B21A8))
        lower.contains("ac") || lower.contains("air condition") || lower.contains("a/c") ->
            Pair(Icons.Default.AcUnit, if (isDark) Color(0xFF7DD3FC) else Color(0xFF0369A1))
        lower.contains("park") || lower.contains("garage") ->
            Pair(Icons.Default.LocalParking, if (isDark) Color(0xFFFCD34D) else Color(0xFF6D4C41))
        lower.contains("food") || lower.contains("meal") || lower.contains("tiffin") ->
            Pair(Icons.Default.Restaurant, if (isDark) Color(0xFFF9A8D4) else Color(0xFFBE185D))
        else -> Pair(Icons.Default.CheckCircle, defaultColor)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CallbackRequestDialog(
    propertyTitle: String,
    hostName: String,
    initialPhone: String,
    onDismiss: () -> Unit,
    onSubmit: (phone: String, timeWindow: String, note: String, onDone: () -> Unit) -> Unit
) {
    var phone by remember(initialPhone) { mutableStateOf(initialPhone) }
    val timeWindows = remember {
        listOf("Anytime Today", "Morning (9–12)", "Afternoon (12–4)", "Evening (4–8)")
    }
    var selectedWindow by remember { mutableStateOf("Anytime Today") }
    var note by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }

    val digitCount = phone.count { it.isDigit() }
    val isPhoneValid = digitCount >= 10

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = {
            Column {
                Text(stringResource(R.string.callback_request_title), fontWeight = FontWeight.ExtraBold)
                Text(
                    text = propertyTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {

                OutlinedTextField(
                    value = phone,
                    onValueChange = { if (it.length <= 15) phone = it },
                    label = { Text("Your Mobile Number *") },
                    placeholder = { Text("10-digit mobile number") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    isError = phone.isNotBlank() && !isPhoneValid,
                    supportingText = {
                        if (phone.isNotBlank() && !isPhoneValid) {
                            Text("Enter a valid 10-digit mobile number")
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("callback_phone_input")
                )

                Text(
                    text = "Preferred Call Time",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    timeWindows.forEach { window ->
                        FilterChip(
                            selected = selectedWindow == window,
                            onClick = { selectedWindow = window },
                            label = { Text(window, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.length <= 300) note = it },
                    label = { Text("Short Note (Optional)") },
                    placeholder = { Text("e.g. Interested in Single Bed for next month") },
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("callback_note_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    isSubmitting = true
                    onSubmit(phone.trim(), selectedWindow, note.trim()) {
                        isSubmitting = false
                    }
                },
                enabled = isPhoneValid && !isSubmitting,
                modifier = Modifier.testTag("callback_submit_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text("Send Call Request")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) {
                Text("Cancel")
            }
        }
    )
}
