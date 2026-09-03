@file:OptIn(ExperimentalSharedTransitionApi::class)
package com.example.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox



import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.ui.zIndex
import androidx.compose.foundation.clickable

import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.PropertyListing
import com.example.ui.components.AuthBottomSheet
import com.example.viewmodel.RoomeeViewModel

fun Modifier.shimmerEffect(): Modifier = composed {
    var size by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    val transition = rememberInfiniteTransition(label = "shimmer")
    val startOffsetX by transition.animateFloat(
        initialValue = -1000f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_x"
    )

    background(
        brush = Brush.linearGradient(
            colors = listOf(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f),
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            ),
            start = Offset(startOffsetX, 0f),
            end = Offset(startOffsetX + 500f, 500f)
        )
    )
}

@Composable
fun SkeletonPropertyCard() {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(280.dp),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column {
            // Image placeholder
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .shimmerEffect()
            )
            
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Title placeholder
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.7f)
                        .height(20.dp)
                        .clip(MaterialTheme.shapes.small)
                        .shimmerEffect()
                )
                // Location placeholder
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.5f)
                        .height(16.dp)
                        .clip(MaterialTheme.shapes.small)
                        .shimmerEffect()
                )
                
                Spacer(modifier = Modifier.weight(1f))
                
                // Rent placeholder
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.4f)
                        .height(24.dp)
                        .clip(MaterialTheme.shapes.small)
                        .shimmerEffect()
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
@Composable
fun HomeScreen(
    viewModel: RoomeeViewModel,
    onPropertyClick: (String) -> Unit,
    onAddPropertyClick: () -> Unit,
    onNavigateToAdmin: () -> Unit = {},
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null
) {
    val listings by viewModel.uiState.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val filterState by viewModel.filterState.collectAsStateWithLifecycle()
    
    val genderOptions = listOf("All", "Boys", "Girls")
    
        val focusManager = LocalFocusManager.current
    var showFilters by remember { mutableStateOf(false) }
    var selectedPropertyId by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var isSearchActive by remember { mutableStateOf(false) }
    
    val filteredListings = remember(listings, searchQuery) {
        if (searchQuery.isBlank()) {
            listings
        } else {
            listings.filter { 
                it.title.contains(searchQuery, ignoreCase = true) || 
                it.locality.contains(searchQuery, ignoreCase = true) ||
                it.description.contains(searchQuery, ignoreCase = true) ||
                it.roomType.contains(searchQuery, ignoreCase = true)
            }
        }
    }
    var showAuthSheet by remember { mutableStateOf(false) }
    val currentUserProfile by viewModel.currentUserProfile.collectAsStateWithLifecycle()
    val userRole by viewModel.userRole.collectAsStateWithLifecycle()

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

    Scaffold(
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Roomee",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    if (userRole == "Admin") {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.clickable { onNavigateToAdmin() }
                        ) {
                            Text(
                                text = "ADMIN",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (userRole == "Admin") {
                        IconButton(onClick = onNavigateToAdmin) {
                            Icon(
                                Icons.Default.Tune,
                                contentDescription = "Admin Console",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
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
            // Search Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search near VBU, Matwari...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty() || isSearchActive) {
                            IconButton(onClick = { 
                                if (searchQuery.isNotEmpty()) {
                                    searchQuery = ""
                                } else {
                                    isSearchActive = false
                                    focusManager.clearFocus()
                                }
                            }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear")
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                        .onFocusChanged { isSearchActive = it.isFocused },
                    shape = MaterialTheme.shapes.extraLarge,
                    singleLine = true,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                        unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent
                    )
                )
                Spacer(modifier = Modifier.width(8.dp))
                FilledIconButton(
                    onClick = { showFilters = true },
                    modifier = Modifier.size(56.dp),
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                ) {
                    Icon(Icons.Default.Tune, contentDescription = "Advanced Filters")
                }
            }
            


            // Content
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (isLoading) {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            items(4) {
                                SkeletonPropertyCard()
                            }
                        }
                    } else if (filteredListings.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("No rooms found for this filter.", style = MaterialTheme.typography.bodyLarge)
                        }
                    } else {
                        @OptIn(ExperimentalMaterial3Api::class)
                        PullToRefreshBox(
                            isRefreshing = isRefreshing,
                            onRefresh = { viewModel.refreshListings() },
                            modifier = Modifier.fillMaxSize()
                        ) {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                items(items = filteredListings, key = { it.id }) { property ->
                                    PropertyCard(
                                        property = property,
                                        onClick = { selectedPropertyId = property.id },
                                        modifier = Modifier.animateItem(),
                                        sharedTransitionScope = sharedTransitionScope,
                                        animatedVisibilityScope = animatedVisibilityScope
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    
    if (showFilters) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
        val localities = listOf("All", "Matwari", "Korrah Chowk", "VBU Road", "Babu Gaon", "Boddom Bazar")
        val accommodationTypes = listOf("All", "Hostels & PGs", "Private Rooms")
        val landmarks = listOf("None", "St. Columba's College", "VBU", "Annada College")
        var sortExpanded by remember { mutableStateOf(false) }
        var landmarkExpanded by remember { mutableStateOf(false) }
        
        ModalBottomSheet(
            onDismissRequest = { showFilters = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxHeight(0.9f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .padding(bottom = 32.dp)
            ) {
                Text(
                    text = "Advanced Filters",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 16.dp)
                )

                // 1. Gender
                Text("Gender", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 16.dp)) {
                    items(genderOptions) { gender ->
                        FilterChip(
                            selected = filterState.gender == gender,
                            onClick = { viewModel.updateFilter { it.copy(gender = gender) } },
                            label = { Text(gender) }
                        )
                    }
                }


                // Price Range
                Text("Price Range (₹)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 8.dp))
                RangeSlider(
                    value = filterState.minPrice..filterState.maxPrice,
                    onValueChange = { range -> viewModel.updateFilter { it.copy(minPrice = range.start, maxPrice = range.endInclusive) } },
                    valueRange = 1000f..7000f,
                    steps = 6,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                )
                Text(
                    text = "₹${filterState.minPrice.toInt()} - ₹${filterState.maxPrice.toInt()}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 16.dp).align(Alignment.CenterHorizontally)
                )

                // 2. Accommodation Type
                Text("Accommodation Type", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 16.dp)) {
                    items(accommodationTypes) { accType ->
                        FilterChip(
                            selected = filterState.accommodationType == accType,
                            onClick = { viewModel.updateFilter { it.copy(accommodationType = accType) } },
                            label = { Text(accType) }
                        )
                    }
                }

                // 3. Location
                Text("Locality", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 16.dp)) {
                    items(localities) { locality ->
                        FilterChip(
                            selected = filterState.locality == locality,
                            onClick = { viewModel.updateFilter { it.copy(locality = locality) } },
                            label = { Text(locality) }
                        )
                    }
                }
                
                // 4. Distance from Landmark
                Text("Distance from Landmark", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
                    Box {
                        FilterChip(
                            selected = filterState.landmark != "None",
                            onClick = { landmarkExpanded = true },
                            label = { Text(if (filterState.landmark == "None") "Select Landmark" else filterState.landmark) },
                            trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null) }
                        )
                        DropdownMenu(expanded = landmarkExpanded, onDismissRequest = { landmarkExpanded = false }) {
                            landmarks.forEach { lm ->
                                DropdownMenuItem(
                                    text = { Text(lm) },
                                    onClick = { viewModel.updateFilter { it.copy(landmark = lm) }; landmarkExpanded = false }
                                )
                            }
                        }
                    }
                    if (filterState.landmark != "None") {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Within ${filterState.maxDistanceKm.toInt()} km",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (filterState.landmark != "None") {
                    Slider(
                        value = filterState.maxDistanceKm,
                        onValueChange = { dist -> viewModel.updateFilter { it.copy(maxDistanceKm = dist) } },
                        valueRange = 1f..10f,
                        steps = 8,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))



                // 6. Sort
                Text("Sort By", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 8.dp))
                Box(modifier = Modifier.padding(bottom = 16.dp)) {
                    FilterChip(
                        selected = filterState.sortOrder != "Default",
                        onClick = { sortExpanded = true },
                        label = { Text(if (filterState.sortOrder == "Default") "Default Sort" else filterState.sortOrder) },
                        trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null) }
                    )
                    DropdownMenu(expanded = sortExpanded, onDismissRequest = { sortExpanded = false }) {
                        listOf("Default", "Price: Low to High", "Price: High to Low").forEach { sortOpt ->
                            DropdownMenuItem(
                                text = { Text(sortOpt) },
                                onClick = { viewModel.updateFilter { it.copy(sortOrder = sortOpt) }; sortExpanded = false }
                            )
                        }
                    }
                }
                
                Spacer(modifier = Modifier.height(16.dp))
                
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { viewModel.clearFilters() }, modifier = Modifier.weight(1f).height(48.dp)) {
                        Text("Clear All")
                    }
                    Button(onClick = { showFilters = false }, modifier = Modifier.weight(1f).height(48.dp)) {
                        Text("Show results")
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
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun PropertyCard(
    property: PropertyListing, 
    onClick: () -> Unit, 
    modifier: Modifier = Modifier,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
            ) {
                if (property.imageUrl.isNotEmpty()) {
                    val baseModifier = Modifier.fillMaxSize()
                    val imageModifier = if (sharedTransitionScope != null && animatedVisibilityScope != null) {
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
                            imageVector = Icons.Default.LocationOn,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp).align(Alignment.Center),
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                        )
                    }
                }
            }
            
            Column(
                modifier = Modifier.padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = property.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = null,
                                modifier = Modifier.size(12.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = property.locality,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }
                    
                    Spacer(modifier = Modifier.width(8.dp))
                    
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "₹${property.rentPerMonth}",
                            style = MaterialTheme.typography.titleMedium,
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
            }
        }
    }
}
