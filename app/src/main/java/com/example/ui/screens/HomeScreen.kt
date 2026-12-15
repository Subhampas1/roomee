@file:OptIn(ExperimentalSharedTransitionApi::class)
package com.example.ui.screens

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Bed
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.yield
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.PropertyListing
import com.example.data.normalizeGenderDisplay
import com.example.data.normalizeRoomTypeDisplay
import com.example.ui.components.AnimatedActionIcon
import com.example.ui.components.AuthBottomSheet
import com.example.ui.components.FavoriteHeartButton
import com.example.ui.components.RoomeeAsyncImage
import com.example.ui.components.ScrollToTopFab
import com.example.ui.components.iconPressScale
import com.example.ui.components.pressScale
import com.example.ui.components.rememberRoomeeHaptics
import com.example.ui.components.shimmerEffect
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceContainer
import com.example.ui.theme.DarkVerifiedEmerald
import com.example.ui.theme.DarkVerifiedEmeraldContainer
import com.example.ui.theme.LocalRoomeeDarkTheme
import com.example.ui.theme.Primary
import com.example.ui.theme.VerifiedEmerald
import com.example.ui.theme.VerifiedEmeraldContainer
import com.example.utils.JharkhandDistricts
import com.example.utils.LocationUtils
import com.example.viewmodel.RoomeeViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@Composable
fun SkeletonPropertyCard() {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(242.dp),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(182.dp)
                    .shimmerEffect()
            )
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.7f)
                        .height(14.dp)
                        .clip(MaterialTheme.shapes.small)
                        .shimmerEffect()
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.45f)
                        .height(12.dp)
                        .clip(MaterialTheme.shapes.small)
                        .shimmerEffect()
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    viewModel: RoomeeViewModel,
    onPropertyClick: (String) -> Unit,
    onAddPropertyClick: () -> Unit,
    onNavigateToAdmin: () -> Unit = {},
    onNavigateToNotifications: () -> Unit = {},
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null
) {
    val listings by viewModel.uiState.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val isLoadingMore by viewModel.isLoadingMore.collectAsStateWithLifecycle()
    val pageLimit by viewModel.listingsPageLimit.collectAsStateWithLifecycle()
    val filterState by viewModel.filterState.collectAsStateWithLifecycle()
    val allListingsRaw by viewModel.allListingsRaw.collectAsStateWithLifecycle()
    val favoriteIds by viewModel.favoritePropertyIds.collectAsStateWithLifecycle()
    val unreadNotificationsCount by viewModel.unreadNotificationsCount.collectAsStateWithLifecycle()
    val isDetectingLocation by viewModel.isDetectingLocation.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val genderOptions = listOf("All", "Boys", "Girls")
    val roomTypeOptions = listOf("All", "Single Bed", "Double Bed", "1BHK", "2BHK")
    val budgetPresets = remember {
        listOf(
            Triple("Any", 0f, 25000f),
            Triple("Under ₹4k", 0f, 4000f),
            Triple("₹4k–₹7k", 4000f, 7000f),
            Triple("₹7k–₹12k", 7000f, 12000f),
            Triple("₹12k+", 12000f, 25000f)
        )
    }

    val focusManager = LocalFocusManager.current
    val haptics = rememberRoomeeHaptics()
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var showFilters by remember { mutableStateOf(false) }
    var showDistrictSheet by remember { mutableStateOf(false) }
    var showQuickBudgetBar by remember { mutableStateOf(false) }
    var selectedPropertyId by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var isSearchActive by remember { mutableStateOf(false) }
    var verifiedOnly by remember { mutableStateOf(false) }
    var savedOnly by remember { mutableStateOf(false) }
    var availableOnly by remember { mutableStateOf(false) }

    val filteredListings = remember(listings, searchQuery, verifiedOnly, savedOnly, availableOnly, favoriteIds) {
        listings.filter { property ->
            val matchesVerified = !verifiedOnly || property.isVerified
            val matchesSaved = !savedOnly || property.id in favoriteIds
            val matchesAvailable = !availableOnly || property.roomsAvailable > 0
            val matchesSearch = if (searchQuery.isBlank()) {
                true
            } else {
                property.title.contains(searchQuery, ignoreCase = true) ||
                    property.locality.contains(searchQuery, ignoreCase = true) ||
                    JharkhandDistricts.resolveDistrict(property).contains(searchQuery, ignoreCase = true) ||
                    property.description.contains(searchQuery, ignoreCase = true) ||
                    property.roomType.contains(searchQuery, ignoreCase = true) ||
                    property.amenities.contains(searchQuery, ignoreCase = true)
            }
            matchesVerified && matchesSaved && matchesAvailable && matchesSearch
        }
    }

    val pagedListings = remember(filteredListings, pageLimit) {
        filteredListings.take(pageLimit)
    }
    val hasMoreListings = pagedListings.size < filteredListings.size

    val activeFilterCount = remember(filterState, verifiedOnly, savedOnly, availableOnly) {
        var count = 0
        if (filterState.gender != "All") count++
        if (filterState.locality != "All") count++
        if (filterState.accommodationType != "All") count++
        if (filterState.landmark != "None") count++
        if (filterState.sortOrder != "Default") count++
        if (filterState.minPrice > 0f || filterState.maxPrice < 25000f) count++
        if (verifiedOnly) count++
        if (savedOnly) count++
        if (availableOnly) count++
        count
    }

    val showScrollToTop by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 1 }
    }

    LaunchedEffect(searchQuery, verifiedOnly, savedOnly, availableOnly) {
        viewModel.resetListingsPagination()
    }

    LaunchedEffect(listState, hasMoreListings, filteredListings.size) {
        snapshotFlow {
            val layoutInfo = listState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            totalItems > 0 && lastVisible >= (totalItems - 2).coerceAtLeast(0)
        }
            .distinctUntilChanged()
            .collect { nearBottom ->
                if (nearBottom && hasMoreListings) {
                    viewModel.loadMoreListings(filteredListings.size)
                }
            }
    }

    var showAuthSheet by remember { mutableStateOf(false) }
    val userRole by viewModel.userRole.collectAsStateWithLifecycle()

    BackHandler(enabled = selectedPropertyId != null) {
        selectedPropertyId = null
    }

    if (showAuthSheet) {
        AuthBottomSheet(
            viewModel = viewModel,
            title = "List Your Property",
            subtitle = "Sign in to add and manage your room listings",
            onDismissRequest = { showAuthSheet = false },
            onAuthComplete = {
                showAuthSheet = false
                onAddPropertyClick()
            }
        )
    }

    val isDarkTheme = LocalRoomeeDarkTheme.current
    val headerBgColors = if (isDarkTheme) {
        listOf(DarkSurfaceContainer, DarkSurface)
    } else {
        listOf(Primary, Primary.copy(alpha = 0.93f))
    }
    val headerContentColor = if (isDarkTheme) MaterialTheme.colorScheme.onSurface else Color.White

    Scaffold(
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(colors = headerBgColors))
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = headerContentColor
                            )
                            if (userRole == "Admin") {
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    color = MaterialTheme.colorScheme.secondary,
                                    shape = CircleShape,
                                    modifier = Modifier.clickable { onNavigateToAdmin() }
                                ) {
                                    Text(
                                        text = "ADMIN",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        val districtChevronRotation by animateFloatAsState(
                            targetValue = if (showDistrictSheet) 180f else 0f,
                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                            label = "district_chevron_rotation"
                        )
                        val districtInteraction = remember { MutableInteractionSource() }
                        Row(
                            modifier = Modifier
                                .clip(MaterialTheme.shapes.small)
                                .iconPressScale(districtInteraction, pressedScale = 0.94f)
                                .clickable(
                                    interactionSource = districtInteraction,
                                    indication = LocalIndication.current
                                ) {
                                    haptics.tap()
                                    showDistrictSheet = true
                                }
                                .padding(horizontal = 2.dp, vertical = 3.dp)
                                .testTag("home_district_selector"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = stringResource(R.string.select_jharkhand_district),
                                tint = headerContentColor.copy(alpha = 0.85f),
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = JharkhandDistricts.findByNameOrAlias(filterState.district)?.name
                                    ?: JharkhandDistricts.DEFAULT_DISTRICT,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = headerContentColor.copy(alpha = 0.9f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                tint = headerContentColor.copy(alpha = 0.85f),
                                modifier = Modifier
                                    .size(14.dp)
                                    .graphicsLayer { rotationZ = districtChevronRotation }
                            )
                        }
                    }

                    val notifInteraction = remember { MutableInteractionSource() }
                    IconButton(
                        onClick = {
                            haptics.tap()
                            onNavigateToNotifications()
                        },
                        interactionSource = notifInteraction,
                        modifier = Modifier
                            .size(48.dp)
                            .iconPressScale(notifInteraction)
                            .clip(CircleShape)
                            .background(headerContentColor.copy(alpha = 0.12f))
                            .testTag("home_notifications_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (unreadNotificationsCount > 0) {
                                    Badge {
                                        Text(
                                            text = if (unreadNotificationsCount > 9) "9+" else "$unreadNotificationsCount"
                                        )
                                    }
                                }
                            }
                        ) {
                            AnimatedActionIcon(
                                triggerKey = unreadNotificationsCount,
                                tiltDegrees = 14f
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Notifications,
                                    contentDescription = "Notifications and Updates",
                                    tint = headerContentColor
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Search & Filter Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    TextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(stringResource(R.string.search_stays_placeholder)) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty() || isSearchActive) {
                                val clearInteraction = remember { MutableInteractionSource() }
                                IconButton(
                                    onClick = {
                                        haptics.tick()
                                        if (searchQuery.isNotEmpty()) {
                                            searchQuery = ""
                                        } else {
                                            isSearchActive = false
                                            focusManager.clearFocus()
                                        }
                                    },
                                    interactionSource = clearInteraction,
                                    modifier = Modifier.iconPressScale(clearInteraction)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear")
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .onFocusChanged { isSearchActive = it.isFocused }
                            .testTag("home_search_input"),
                        shape = CircleShape,
                        singleLine = true,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        )
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                BadgedBox(
                    badge = {
                        if (activeFilterCount > 0) {
                            Badge(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary
                            ) {
                                Text("$activeFilterCount")
                            }
                        }
                    }
                ) {
                    val filterInteraction = remember { MutableInteractionSource() }
                    val tuneRotation by animateFloatAsState(
                        targetValue = if (showFilters) 90f else 0f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                        label = "tune_rotation"
                    )
                    FilledIconButton(
                        onClick = {
                            haptics.tap()
                            showFilters = true
                        },
                        interactionSource = filterInteraction,
                        modifier = Modifier
                            .size(50.dp)
                            .iconPressScale(filterInteraction)
                            .testTag("home_filters_button"),
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = "Advanced Filters",
                            modifier = Modifier.graphicsLayer { rotationZ = tuneRotation }
                        )
                    }
                }
            }

            val isBudgetActive = filterState.minPrice > 0f || filterState.maxPrice < 25000f
            val budgetLabelDefault = stringResource(R.string.budget_label)
            val budgetChipLabel = if (!isBudgetActive) {
                budgetLabelDefault
            } else {
                "₹${filterState.minPrice.toInt()}–₹${filterState.maxPrice.toInt()}"
            }

            // Quick Filter Chips Strip
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_quick_filters_row"),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(listOf("All", "Boys", "Girls")) { gender ->
                    val labelText = when (gender) {
                        "Boys" -> stringResource(R.string.boys)
                        "Girls" -> stringResource(R.string.girls)
                        else -> stringResource(R.string.all_stays)
                    }
                    FilterChip(
                        selected = filterState.gender == gender,
                        onClick = {
                            haptics.tick()
                            viewModel.updateFilter { it.copy(gender = gender) }
                        },
                        label = { Text(labelText) }
                    )
                }
                item {
                    FilterChip(
                        selected = isBudgetActive || showQuickBudgetBar,
                        onClick = {
                            haptics.tick()
                            showQuickBudgetBar = !showQuickBudgetBar
                        },
                        leadingIcon = {
                            Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text(budgetChipLabel) },
                        modifier = Modifier.testTag("chip_budget_filter")
                    )
                }
                items(listOf("Single Bed", "Double Bed", "1BHK", "2BHK")) { roomOpt ->
                    FilterChip(
                        selected = filterState.accommodationType == roomOpt,
                        onClick = {
                            haptics.tick()
                            val next = if (filterState.accommodationType == roomOpt) "All" else roomOpt
                            viewModel.updateFilter { it.copy(accommodationType = next) }
                        },
                        label = { Text(roomOpt) }
                    )
                }
                item {
                    FilterChip(
                        selected = verifiedOnly,
                        onClick = {
                            haptics.tick()
                            verifiedOnly = !verifiedOnly
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text(stringResource(R.string.verified_label)) }
                    )
                }
                item {
                    val savedLabel = stringResource(R.string.saved_label)
                    FilterChip(
                        selected = savedOnly,
                        onClick = {
                            haptics.tick()
                            savedOnly = !savedOnly
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = if (savedOnly) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(if (favoriteIds.isNotEmpty()) "$savedLabel (${favoriteIds.size})" else savedLabel)
                        },
                        modifier = Modifier.testTag("chip_saved_stays")
                    )
                }
                item {
                    FilterChip(
                        selected = availableOnly,
                        onClick = {
                            haptics.tick()
                            availableOnly = !availableOnly
                        },
                        leadingIcon = {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text(stringResource(R.string.available_label)) }
                    )
                }
            }

            // Collapsible Quick Expenses / Rent Budget Panel
            AnimatedVisibility(
                visible = showQuickBudgetBar,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                val safeMin = filterState.minPrice.coerceIn(0f, 25000f)
                val safeMax = filterState.maxPrice.coerceIn(safeMin, 25000f)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag("quick_budget_panel"),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    tonalElevation = 2.dp
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Rent Budget",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (!isBudgetActive) "Any Budget" else "₹${safeMin.toInt()}–₹${safeMax.toInt()}/mo",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (isBudgetActive) {
                                    Text(
                                        text = "Reset",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable {
                                                viewModel.updateFilter { it.copy(minPrice = 0f, maxPrice = 25000f) }
                                            }
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(budgetPresets) { (label, minP, maxP) ->
                                val selected = safeMin.toInt() == minP.toInt() && safeMax.toInt() == maxP.toInt()
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        viewModel.updateFilter { it.copy(minPrice = minP, maxPrice = maxP) }
                                    },
                                    label = { Text(label) }
                                )
                            }
                        }
                        RangeSlider(
                            value = safeMin..safeMax,
                            onValueChange = { range ->
                                val s = range.start.coerceIn(0f, 25000f)
                                val e = range.endInclusive.coerceIn(s, 25000f)
                                viewModel.updateFilter { it.copy(minPrice = s, maxPrice = e) }
                            },
                            valueRange = 0f..25000f,
                            steps = 49,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            if (!showQuickBudgetBar) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (activeFilterCount > 0) {
                            "$activeFilterCount filter(s) active • ${filteredListings.size} stay(s) shown"
                        } else {
                            "${filteredListings.size} Stays available"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("home_stays_count_label")
                    )
                    if (activeFilterCount > 0) {
                        Text(
                            text = "Clear All",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    searchQuery = ""
                                    verifiedOnly = false
                                    savedOnly = false
                                    availableOnly = false
                                    showQuickBudgetBar = false
                                    viewModel.clearFilters()
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(4.dp))
            }

            // Listings Feed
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

                if (isLoading) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(4) {
                            SkeletonPropertyCard()
                        }
                    }
                } else {
                    PullToRefreshBox(
                        isRefreshing = isRefreshing,
                        onRefresh = {
                            refreshRequestCount++
                            viewModel.refreshListings()
                        },
                        state = pullToRefreshState,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (filteredListings.isEmpty()) {
                            val isSavedEmpty = savedOnly && favoriteIds.isEmpty()
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 24.dp, vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        modifier = Modifier.size(54.dp),
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surfaceVariant
                                    ) {
                                        Icon(
                                            imageVector = if (isSavedEmpty) Icons.Default.FavoriteBorder else Icons.Default.SearchOff,
                                            contentDescription = null,
                                            modifier = Modifier.padding(14.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Text(
                                        text = if (isSavedEmpty) {
                                            stringResource(R.string.saved_stays_empty_title)
                                        } else {
                                            stringResource(R.string.no_matching_stays)
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = if (isSavedEmpty) {
                                            stringResource(R.string.saved_stays_empty_subtitle)
                                        } else {
                                            stringResource(R.string.try_clearing_filters)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            searchQuery = ""
                                            verifiedOnly = false
                                            savedOnly = false
                                            availableOnly = false
                                            showQuickBudgetBar = false
                                            viewModel.clearFilters()
                                        },
                                        shape = MaterialTheme.shapes.large
                                    ) {
                                        Text(
                                            if (isSavedEmpty) {
                                                stringResource(R.string.all_stays)
                                            } else {
                                                stringResource(R.string.reset_all_filters)
                                            }
                                        )
                                    }
                                }
                            }
                        } else {
                            LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("home_listings_list"),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 84.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            itemsIndexed(
                                items = pagedListings,
                                key = { index, property ->
                                    if (property.id.isNotBlank()) "${property.id}_$index" else "blank_$index"
                                }
                            ) { _, property ->
                                val isFavorite = property.id.isNotBlank() && property.id in favoriteIds
                                PropertyCard(
                                    property = property,
                                    isFavorite = isFavorite,
                                    onToggleFavorite = {
                                        if (property.id.isNotBlank()) {
                                            viewModel.toggleFavorite(property.id)
                                        }
                                    },
                                    onClick = {
                                        if (property.id.isNotBlank()) {
                                            haptics.tap()
                                            onPropertyClick(property.id)
                                        }
                                    },
                                    modifier = Modifier.animateItem(
                                        fadeInSpec = tween(220),
                                        fadeOutSpec = tween(180),
                                        placementSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                    ),
                                    sharedTransitionScope = sharedTransitionScope,
                                    animatedVisibilityScope = animatedVisibilityScope
                                )
                            }

                            if (hasMoreListings) {
                                item(key = "load_more_footer") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp)
                                            .testTag("load_more_footer"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isLoadingMore) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(20.dp),
                                                    strokeWidth = 2.5.dp
                                                )
                                                Text(
                                                    text = stringResource(R.string.loading_more_stays),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        } else {
                                            OutlinedButton(
                                                onClick = { viewModel.loadMoreListings(filteredListings.size) },
                                                shape = MaterialTheme.shapes.large
                                            ) {
                                                Text(
                                                    text = "${stringResource(R.string.load_more_stays)} (${filteredListings.size - pagedListings.size})"
                                                )
                                            }
                                        }
                                    }
                                }
                            } else if (filteredListings.size > RoomeeViewModel.DEFAULT_PAGE_SIZE) {
                                item(key = "end_of_list") {
                                    Text(
                                        text = "Showing all ${filteredListings.size} stays",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp)
                                    )
                                }
                            }
                        }
                        }
                    }

                    ScrollToTopFab(
                        visible = showScrollToTop,
                        onClick = {
                            coroutineScope.launch {
                                listState.animateScrollToItem(0)
                            }
                        },
                        modifier = Modifier.align(Alignment.BottomEnd),
                        testTagName = "home_scroll_to_top_fab"
                    )
                }
            }
        }
    }

    if (showFilters) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val localities = remember(allListingsRaw, filterState.district) {
            val fromListings = allListingsRaw
                .filter {
                    JharkhandDistricts.resolveDistrict(it).equals(filterState.district, ignoreCase = true)
                }
                .map { it.locality.substringBefore(",").trim() }
                .filter { it.isNotBlank() }
                .distinct()
            val defaults = if (filterState.district.equals("Hazaribagh", ignoreCase = true)) {
                listOf("Matwari", "Korrah Chowk", "VBU Road", "Babu Gaon", "Boddom Bazar")
            } else {
                emptyList()
            }
            (listOf("All") + (fromListings + defaults).distinct())
        }
        val landmarks = listOf("None", "St. Columba's College", "VBU", "Annada College")
        val sortOptions = listOf("Default", "Price: Low to High", "Price: High to Low")

        val safeMin = filterState.minPrice.coerceIn(0f, 25000f)
        val safeMax = filterState.maxPrice.coerceIn(safeMin, 25000f)
        val isCustomBudget = safeMin > 0f || safeMax < 25000f

        ModalBottomSheet(
            onDismissRequest = { showFilters = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.88f)
                    .navigationBarsPadding()
            ) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Filter Stays",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = if (activeFilterCount == 0) "Showing all ${filteredListings.size} stays" else "$activeFilterCount filter(s) active • ${filteredListings.size} match(es)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { showFilters = false },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close Filters")
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Scrollable Filter Sections
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    // 1. Expenses / Monthly Rent Budget Card
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("expanded_budget_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Monthly Rent Budget",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = CircleShape
                                ) {
                                    Text(
                                        text = if (!isCustomBudget) "Any Budget" else "₹${safeMin.toInt()} – ₹${safeMax.toInt()}/mo",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                budgetPresets.forEach { (label, minP, maxP) ->
                                    val selected = safeMin.toInt() == minP.toInt() && safeMax.toInt() == maxP.toInt()
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            viewModel.updateFilter { it.copy(minPrice = minP, maxPrice = maxP) }
                                        },
                                        label = { Text(label) }
                                    )
                                }
                            }

                            RangeSlider(
                                value = safeMin..safeMax,
                                onValueChange = { range ->
                                    val s = range.start.coerceIn(0f, 25000f)
                                    val e = range.endInclusive.coerceIn(s, 25000f)
                                    viewModel.updateFilter { it.copy(minPrice = s, maxPrice = e) }
                                },
                                valueRange = 0f..25000f,
                                steps = 49,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Min: ₹${safeMin.toInt()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = if (safeMax >= 25000f) "Max: ₹25,000+" else "Max: ₹${safeMax.toInt()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // 2. Room Type (Single Bed / Double Bed / 1BHK / 2BHK)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Room Type",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            roomTypeOptions.forEach { accType ->
                                FilterChip(
                                    selected = filterState.accommodationType == accType,
                                    onClick = { viewModel.updateFilter { it.copy(accommodationType = accType) } },
                                    label = { Text(accType) }
                                )
                            }
                        }
                    }

                    // 3. Tenant Preference (Boys / Girls only)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Tenant Preference",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            genderOptions.forEach { gender ->
                                FilterChip(
                                    selected = filterState.gender == gender,
                                    onClick = { viewModel.updateFilter { it.copy(gender = gender) } },
                                    label = { Text(if (gender == "All") "All" else gender) }
                                )
                            }
                        }
                    }

                    // 4. Locality
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Locality",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            localities.forEach { locality ->
                                FilterChip(
                                    selected = filterState.locality == locality,
                                    onClick = { viewModel.updateFilter { it.copy(locality = locality) } },
                                    label = { Text(locality) }
                                )
                            }
                        }
                    }

                    // 5. Stay Highlights
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Stay Highlights",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = verifiedOnly,
                                onClick = { verifiedOnly = !verifiedOnly },
                                leadingIcon = { Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Verified Only") }
                            )
                            FilterChip(
                                selected = availableOnly,
                                onClick = { availableOnly = !availableOnly },
                                leadingIcon = { Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Available Now") }
                            )
                            FilterChip(
                                selected = savedOnly,
                                onClick = { savedOnly = !savedOnly },
                                leadingIcon = { Icon(Icons.Default.Favorite, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Saved Shortlist") }
                            )
                        }
                    }

                    // 6. Distance from Campus / Landmark
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Distance from Landmark",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (filterState.landmark != "None") {
                                Text(
                                    text = "Within ${filterState.maxDistanceKm.toInt()} km",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            landmarks.forEach { lm ->
                                FilterChip(
                                    selected = filterState.landmark == lm,
                                    onClick = { viewModel.updateFilter { it.copy(landmark = lm) } },
                                    label = { Text(if (lm == "None") "Any Distance" else lm) }
                                )
                            }
                        }
                        if (filterState.landmark != "None") {
                            Slider(
                                value = filterState.maxDistanceKm.coerceIn(1f, 10f),
                                onValueChange = { dist -> viewModel.updateFilter { it.copy(maxDistanceKm = dist.coerceIn(1f, 10f)) } },
                                valueRange = 1f..10f,
                                steps = 8,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    // 7. Sort Order
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Sort Results",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            sortOptions.forEach { sortOpt ->
                                FilterChip(
                                    selected = filterState.sortOrder == sortOpt,
                                    onClick = { viewModel.updateFilter { it.copy(sortOrder = sortOpt) } },
                                    label = { Text(if (sortOpt == "Default") "Recommended" else sortOpt) }
                                )
                            }
                        }
                    }
                }

                // Sticky Bottom Action Bar
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            viewModel.clearFilters()
                            verifiedOnly = false
                            savedOnly = false
                            availableOnly = false
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("clear_filters_button"),
                        shape = MaterialTheme.shapes.large
                    ) {
                        Text("Clear All")
                    }
                    Button(
                        onClick = { showFilters = false },
                        modifier = Modifier
                            .weight(1.4f)
                            .height(50.dp)
                            .testTag("apply_filters_button"),
                        shape = MaterialTheme.shapes.large
                    ) {
                        Text("Show ${filteredListings.size} Stays", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    var activePropertyId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(selectedPropertyId) {
        if (selectedPropertyId != null) {
            activePropertyId = selectedPropertyId
        }
    }

    AnimatedVisibility(
        visible = selectedPropertyId != null,
        enter = slideInVertically(
            initialOffsetY = { it },
            animationSpec = spring(
                dampingRatio = 0.8f,
                stiffness = Spring.StiffnessMediumLow
            )
        ),
        exit = slideOutVertically(
            targetOffsetY = { it },
            animationSpec = spring(
                dampingRatio = 0.8f,
                stiffness = Spring.StiffnessMediumLow
            )
        ),
        modifier = Modifier.fillMaxSize().zIndex(10f)
    ) {
        activePropertyId?.let { propId ->
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
                tonalElevation = 2.dp
            ) {
                PropertyDetailsScreen(
                    propertyId = propId,
                    viewModel = viewModel,
                    onBack = { selectedPropertyId = null },
                    isModal = true
                )
            }
        }
    }

    if (showDistrictSheet) {
        var districtQuery by remember { mutableStateOf("") }
        val matchingDistricts = remember(districtQuery) {
            val q = districtQuery.trim().lowercase()
            if (q.isEmpty()) {
                JharkhandDistricts.all
            } else {
                JharkhandDistricts.all.filter { d ->
                    d.name.lowercase().contains(q) || d.aliases.any { it.contains(q) }
                }
            }
        }
        val locationPermissionLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
        ) { granted ->
            if (granted) {
                viewModel.autoSelectDistrictFromLocation(force = true) { detected ->
                    if (detected != null) {
                        showDistrictSheet = false
                    }
                }
            } else {
                Toast.makeText(
                    context,
                    context.getString(R.string.location_permission_manual_note),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        AlertDialog(
            onDismissRequest = { showDistrictSheet = false },
            title = {
                Text(
                    text = stringResource(R.string.select_jharkhand_district),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = districtQuery,
                        onValueChange = { districtQuery = it },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.search_district_placeholder),
                                style = MaterialTheme.typography.bodySmall
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        trailingIcon = {
                            if (districtQuery.isNotEmpty()) {
                                IconButton(onClick = { districtQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear", modifier = Modifier.size(16.dp))
                                }
                            }
                        },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        textStyle = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("district_search_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
                            .clickable(enabled = !isDetectingLocation) {
                                if (LocationUtils.hasLocationPermission(context)) {
                                    viewModel.autoSelectDistrictFromLocation(force = true) { detected ->
                                        if (detected != null) {
                                            showDistrictSheet = false
                                        }
                                    }
                                } else {
                                    runCatching {
                                        locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                                    }
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 9.dp)
                            .testTag("district_use_location_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isDetectingLocation) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.MyLocation,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = stringResource(
                                if (isDetectingLocation) R.string.detecting_location else R.string.use_current_location
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (matchingDistricts.isEmpty()) {
                            item(key = "district_empty") {
                                Text(
                                    text = stringResource(R.string.no_district_match),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 16.dp, horizontal = 4.dp)
                                )
                            }
                        } else {
                            items(matchingDistricts, key = { it.name }) { district ->
                                val selected = filterState.district.equals(district.name, ignoreCase = true)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(MaterialTheme.shapes.small)
                                        .background(
                                            if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                                            else Color.Transparent
                                        )
                                        .clickable {
                                            viewModel.selectDistrict(district.name)
                                            showDistrictSheet = false
                                        }
                                        .padding(horizontal = 10.dp, vertical = 10.dp)
                                        .testTag("district_option_${district.name}"),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = district.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                    )
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDistrictSheet = false }) {
                    Text(stringResource(R.string.action_dismiss))
                }
            }
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun PropertyCard(
    property: PropertyListing,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null
) {
    val interactionSource = remember { MutableInteractionSource() }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .pressScale(interactionSource)
            .clip(MaterialTheme.shapes.large)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick
            ),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(182.dp)
            ) {
                val baseModifier = Modifier.fillMaxSize()
                val imageModifier = if (
                    property.imageUrl.isNotEmpty() &&
                    sharedTransitionScope != null &&
                    animatedVisibilityScope != null &&
                    property.id.isNotBlank()
                ) {
                    with(sharedTransitionScope) {
                        baseModifier.sharedElement(
                            rememberSharedContentState(key = "image-${property.id}"),
                            animatedVisibilityScope = animatedVisibilityScope
                        )
                    }
                } else {
                    baseModifier
                }

                RoomeeAsyncImage(
                    imageUrl = property.imageUrl,
                    contentDescription = "Property Image",
                    modifier = imageModifier,
                    contentScale = ContentScale.Crop
                )

                // Bottom photo gradient scrim
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.56f))
                            )
                        )
                )

                // Top-left Verified pill
                if (property.isVerified) {
                    val isDark = LocalRoomeeDarkTheme.current
                    val verifiedBg = if (isDark) DarkVerifiedEmeraldContainer else VerifiedEmeraldContainer
                    val verifiedFg = if (isDark) DarkVerifiedEmerald else VerifiedEmerald
                    Surface(
                        color = verifiedBg,
                        shape = CircleShape,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Verified, contentDescription = null, tint = verifiedFg, modifier = Modifier.size(12.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("Verified", style = MaterialTheme.typography.labelSmall, color = verifiedFg)
                        }
                    }
                }

                // Top-right Rooms Left badge
                Surface(
                    color = if (property.roomsAvailable > 0) Color.Black.copy(alpha = 0.65f) else MaterialTheme.colorScheme.error,
                    shape = CircleShape,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Bed, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = if (property.roomsAvailable > 0) "${property.roomsAvailable} Left" else "Full",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }

                // Bottom-left quick room type pill
                val displayRoomType = normalizeRoomTypeDisplay(property.roomType)
                val displayGender = normalizeGenderDisplay(property.genderAllowed)
                val pillText = if (displayGender.isNotBlank()) "$displayRoomType • $displayGender" else displayRoomType
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    shape = CircleShape,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp)
                ) {
                    Text(
                        text = pillText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }

                // Bottom-right interactive favorite shortlist button
                if (onToggleFavorite != null) {
                    FavoriteHeartButton(
                        isFavorite = isFavorite,
                        onToggle = onToggleFavorite,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp),
                        testTagName = if (property.id.isNotBlank()) "favorite_button_${property.id}" else "favorite_button"
                    )
                }
            }

            val cardContext = LocalContext.current
            val cardHaptics = rememberRoomeeHaptics()
            val mapButtonInteraction = remember { MutableInteractionSource() }
            val compactMeta = remember(property.locality, property.amenities) {
                val amenitySnippet = property.amenities
                    .split(",")
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .take(2)
                    .joinToString(" • ")
                if (amenitySnippet.isNotBlank()) "${property.locality} • $amenitySnippet" else property.locality
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = property.title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = "₹${property.rentPerMonth}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "/mo",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.LocationOn,
                            contentDescription = null,
                            modifier = Modifier.size(12.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = compactMeta,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = {
                        cardHaptics.tap()
                        LocationUtils.openInMaps(
                            context = cardContext,
                            title = property.title,
                            locality = property.locality,
                            lat = property.lat,
                            lng = property.lng
                        )
                    },
                    interactionSource = mapButtonInteraction,
                    modifier = Modifier
                        .size(48.dp)
                        .iconPressScale(mapButtonInteraction)
                        .testTag(if (property.id.isNotBlank()) "card_view_in_map_${property.id}" else "card_view_in_map")
                ) {
                    Icon(
                        imageVector = Icons.Default.Map,
                        contentDescription = stringResource(R.string.view_in_map),
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}
