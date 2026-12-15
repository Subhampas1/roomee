package com.example.ui.screens

import android.Manifest
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.PropertyListing
import com.example.data.isBhkRoomType
import com.example.ui.components.AuthBottomSheet
import com.example.ui.components.LocationMapPickerDialog
import com.example.ui.components.MapTileMath
import com.example.ui.components.RoomeeMapPreview
import com.example.ui.components.iconPressScale
import com.example.ui.components.rememberRoomeeHaptics
import com.example.utils.JharkhandDistricts
import com.example.utils.LocationUtils
import com.example.viewmodel.RoomeeViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddPropertyScreen(
    viewModel: RoomeeViewModel,
    onBack: () -> Unit
) {
    val currentUserProfile by viewModel.currentUserProfile.collectAsStateWithLifecycle()
    val savedDistrict by viewModel.selectedDistrict.collectAsStateWithLifecycle()
    val isDetectingLocation by viewModel.isDetectingLocation.collectAsStateWithLifecycle()
    var showAuthSheet by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val haptics = rememberRoomeeHaptics()

    val initialDistrictMeta = remember {
        JharkhandDistricts.findByNameOrAlias(savedDistrict)
            ?: JharkhandDistricts.findByNameOrAlias(JharkhandDistricts.DEFAULT_DISTRICT)!!
    }

    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedDistrict by remember { mutableStateOf(initialDistrictMeta.name) }
    var showDistrictDialog by remember { mutableStateOf(false) }
    var showMapPicker by remember { mutableStateOf(false) }
    var pinnedLat by remember { mutableDoubleStateOf(initialDistrictMeta.lat) }
    var pinnedLng by remember { mutableDoubleStateOf(initialDistrictMeta.lng) }
    var hasCustomPin by remember { mutableStateOf(false) }
    var locality by remember { mutableStateOf("") }
    var rent by remember { mutableStateOf("") }
    var deposit by remember { mutableStateOf("") }
    var roomsCount by remember { mutableIntStateOf(1) }

    var pendingPinCallback by remember { mutableStateOf<((Double, Double) -> Unit)?>(null) }

    val detectAndApplyPin: (((Double, Double) -> Unit)?) -> Unit = { onLocated ->
        viewModel.detectCurrentPinLocation { lat, lng, detectedDistrict, detectedLocality ->
            if (lat != null && lng != null) {
                pinnedLat = lat
                pinnedLng = lng
                hasCustomPin = true
                if (!detectedDistrict.isNullOrBlank()) {
                    selectedDistrict = detectedDistrict
                }
                if (locality.isBlank() && !detectedLocality.isNullOrBlank()) {
                    locality = detectedLocality
                }
                onLocated?.invoke(lat, lng)
            }
        }
    }

    val pinLocationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val callback = pendingPinCallback
        pendingPinCallback = null
        if (granted || LocationUtils.hasLocationPermission(context)) {
            detectAndApplyPin(callback)
        } else {
            Toast.makeText(
                context,
                context.getString(R.string.location_permission_manual_note),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    var roomType by remember { mutableStateOf("Single Bed") }
    var roomTypeExpanded by remember { mutableStateOf(false) }
    val showDepositInput = isBhkRoomType(roomType)

    var genderAllowed by remember { mutableStateOf("Boys") }
    var genderExpanded by remember { mutableStateOf(false) }

    val presetAmenities = remember {
        listOf("Wi-Fi", "RO Water", "Power Backup", "Attached Bath", "Food / Tiffin", "Laundry", "AC", "Parking", "CCTV")
    }
    var amenities by remember { mutableStateOf("") }
    var ownerName by remember { mutableStateOf("") }
    var ownerPhone by remember { mutableStateOf("") }

    var selectedImageUris by remember { mutableStateOf<List<Uri>>(emptyList()) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 5)
    ) { uris ->
        if (uris.isNotEmpty()) {
            selectedImageUris = (selectedImageUris + uris).take(5)
        }
    }

    var isUploading by remember { mutableStateOf(false) }

    LaunchedEffect(currentUserProfile) {
        currentUserProfile?.let { profile ->
            if (ownerName.isBlank()) ownerName = profile.name
            if (ownerPhone.isBlank()) ownerPhone = profile.phone
        }
    }

    if (showAuthSheet) {
        AuthBottomSheet(
            viewModel = viewModel,
            title = "Sign In to List",
            subtitle = "Sign in to publish and manage your room listings",
            onDismissRequest = { showAuthSheet = false },
            onAuthComplete = { showAuthSheet = false }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("List Your Stay", fontWeight = FontWeight.ExtraBold)
                        Text(
                            text = "Publish verified rooms for students",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    val backInteraction = remember { MutableInteractionSource() }
                    IconButton(
                        onClick = {
                            haptics.tap()
                            onBack()
                        },
                        interactionSource = backInteraction,
                        modifier = Modifier.iconPressScale(backInteraction)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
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
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Section 1: Photos
            SectionCard(title = "Property Photos (${selectedImageUris.size}/5)") {
                if (selectedImageUris.isEmpty()) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(144.dp)
                            .clickable {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Default.AddPhotoAlternate,
                                contentDescription = "Add Photo",
                                modifier = Modifier.size(44.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Tap to upload up to 5 photos", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(selectedImageUris) { uri ->
                                Box(
                                    modifier = Modifier
                                        .size(116.dp)
                                        .clip(MaterialTheme.shapes.medium)
                                ) {
                                    AsyncImage(
                                        model = uri,
                                        contentDescription = "Selected Image",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    IconButton(
                                        onClick = { selectedImageUris = selectedImageUris.filter { it != uri } },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .size(28.dp)
                                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f), CircleShape)
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "Remove", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                        if (selectedImageUris.size < 5) {
                            TextButton(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                            ) {
                                Text("Add More Photos")
                            }
                        }
                    }
                }
            }

            // Section 2: Basics & Pricing
            SectionCard(title = "Basics & Pricing") {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Property Title *") },
                    placeholder = { Text("e.g. Scholar Haven Boys PG") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showDistrictDialog = true }
                        .testTag("add_property_district_field")
                ) {
                    OutlinedTextField(
                        value = selectedDistrict,
                        onValueChange = {},
                        readOnly = true,
                        enabled = false,
                        label = { Text(stringResource(R.string.district_jharkhand_label)) },
                        leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null) },
                        trailingIcon = { Icon(Icons.Default.KeyboardArrowDown, contentDescription = null) },
                        colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(
                            disabledTextColor = MaterialTheme.colorScheme.onSurface,
                            disabledBorderColor = MaterialTheme.colorScheme.outline,
                            disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            disabledLeadingIconColor = MaterialTheme.colorScheme.primary,
                            disabledTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium
                    )
                }

                OutlinedTextField(
                    value = locality,
                    onValueChange = { locality = it },
                    label = { Text(stringResource(R.string.locality_area_label)) },
                    placeholder = { Text("e.g. Lalpur, Matwari") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium
                )

                // Exact Property Map Location Pinning
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.property_location_pin_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (hasCustomPin) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = stringResource(R.string.location_tagged_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    RoomeeMapPreview(
                        lat = pinnedLat,
                        lng = pinnedLng,
                        label = "$selectedDistrict • ${MapTileMath.formatCoordinates(pinnedLat, pinnedLng)}",
                        actionLabel = stringResource(R.string.tag_location_on_map),
                        testTagName = "add_property_map_preview",
                        onClick = { showMapPicker = true }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                haptics.tap()
                                showMapPicker = true
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .testTag("add_property_tag_map_button"),
                            shape = MaterialTheme.shapes.medium,
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.tag_location_on_map),
                                maxLines = 1
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                haptics.tap()
                                if (LocationUtils.hasLocationPermission(context)) {
                                    detectAndApplyPin(null)
                                } else {
                                    pendingPinCallback = null
                                    runCatching {
                                        pinLocationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                                    }
                                }
                            },
                            enabled = !isDetectingLocation,
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .testTag("add_property_use_my_location_button"),
                            shape = MaterialTheme.shapes.medium,
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            if (isDetectingLocation) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(15.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(
                                    if (isDetectingLocation) R.string.detecting_location else R.string.use_my_location
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = rent,
                        onValueChange = { rent = it },
                        label = { Text(stringResource(R.string.rent_per_month_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium
                    )

                    if (showDepositInput) {
                        OutlinedTextField(
                            value = deposit,
                            onValueChange = { deposit = it },
                            label = { Text(stringResource(R.string.deposit_label)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("property_deposit_input"),
                            singleLine = true,
                            shape = MaterialTheme.shapes.medium
                        )
                    }
                }

                // Rooms Available Stepper
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Rooms Available", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("Live inventory shown to finders", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val decInteraction = remember { MutableInteractionSource() }
                            val incInteraction = remember { MutableInteractionSource() }
                            IconButton(
                                onClick = {
                                    if (roomsCount > 1) {
                                        haptics.tick()
                                        roomsCount--
                                    }
                                },
                                enabled = roomsCount > 1,
                                interactionSource = decInteraction,
                                modifier = Modifier
                                    .size(48.dp)
                                    .iconPressScale(decInteraction)
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "Decrease")
                            }
                            Text(
                                text = "$roomsCount",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )
                            IconButton(
                                onClick = {
                                    if (roomsCount < 50) {
                                        haptics.tick()
                                        roomsCount++
                                    }
                                },
                                interactionSource = incInteraction,
                                modifier = Modifier
                                    .size(48.dp)
                                    .iconPressScale(incInteraction)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Increase")
                            }
                        }
                    }
                }
            }

            // Section 3: Room Type & Amenities
            SectionCard(title = "Room Specs & Amenities") {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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
                            colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true),
                            shape = MaterialTheme.shapes.medium
                        )
                        ExposedDropdownMenu(
                            expanded = roomTypeExpanded,
                            onDismissRequest = { roomTypeExpanded = false }
                        ) {
                            listOf("Single Bed", "Double Bed", "1BHK", "2BHK", "3BHK").forEach { selectionOption ->
                                DropdownMenuItem(
                                    text = { Text(selectionOption) },
                                    onClick = {
                                        roomType = selectionOption
                                        if (!isBhkRoomType(selectionOption)) {
                                            deposit = ""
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
                            label = { Text("Tenant Type") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = genderExpanded) },
                            colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true),
                            shape = MaterialTheme.shapes.medium
                        )
                        ExposedDropdownMenu(
                            expanded = genderExpanded,
                            onDismissRequest = { genderExpanded = false }
                        ) {
                            listOf("Boys", "Girls").forEach { selectionOption ->
                                DropdownMenuItem(
                                    text = { Text(selectionOption) },
                                    onClick = {
                                        genderAllowed = selectionOption
                                        genderExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                Text("Quick-Select Amenities", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                val activeTokens = amenities.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    presetAmenities.forEach { preset ->
                        val isSelected = activeTokens.any { it.equals(preset, ignoreCase = true) }
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                haptics.tick()
                                val updated = if (isSelected) {
                                    activeTokens.filterNot { it.equals(preset, ignoreCase = true) }
                                } else {
                                    activeTokens + preset
                                }
                                amenities = updated.joinToString(", ")
                            },
                            label = { Text(preset) }
                        )
                    }
                }

                OutlinedTextField(
                    value = amenities,
                    onValueChange = { amenities = it },
                    label = { Text("All Amenities (comma-separated)") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description & House Rules") },
                    modifier = Modifier.fillMaxWidth().height(110.dp),
                    maxLines = 4,
                    shape = MaterialTheme.shapes.medium
                )
            }

            // Section 4: Host Info
            SectionCard(title = "Host Contact") {
                OutlinedTextField(
                    value = ownerName,
                    onValueChange = { ownerName = it },
                    label = { Text("Your Name") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium
                )

                OutlinedTextField(
                    value = ownerPhone,
                    onValueChange = { ownerPhone = it },
                    label = { Text("Contact Number") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium
                )
            }

            Button(
                onClick = {
                    haptics.confirm()
                    val profile = currentUserProfile
                    if (profile == null) {
                        showAuthSheet = true
                        return@Button
                    }
                    val formattedLocality = JharkhandDistricts.buildLocalityWithDistrict(locality, selectedDistrict)
                    val newListing = PropertyListing(
                        title = title.trim(),
                        description = description.trim(),
                        locality = formattedLocality,
                        rentPerMonth = (rent.toIntOrNull() ?: 0).coerceAtLeast(0),
                        deposit = if (isBhkRoomType(roomType)) (deposit.toIntOrNull() ?: 0).coerceAtLeast(0) else 0,
                        roomType = roomType,
                        roomsAvailable = roomsCount.coerceAtLeast(1),
                        genderAllowed = genderAllowed,
                        amenities = amenities.trim(),
                        lat = pinnedLat,
                        lng = pinnedLng,
                        ownerName = ownerName.trim().ifBlank { profile.name.ifBlank { "Host" } },
                        ownerPhone = ownerPhone.trim().ifBlank { profile.phone },
                        ownerEmail = profile.email,
                        isVerified = false
                    )
                    isUploading = true
                    viewModel.addListing(newListing, selectedImageUris, context) { success ->
                        isUploading = false
                        if (success) {
                            onBack()
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = MaterialTheme.shapes.extraLarge,
                enabled = title.isNotBlank() && locality.isNotBlank() && (rent.toIntOrNull() ?: 0) > 0 && !isUploading
            ) {
                if (isUploading) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text("Publishing Listing...", style = MaterialTheme.typography.titleMedium)
                } else {
                    Text(stringResource(R.string.publish_listing_cta), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showDistrictDialog) {
        var districtQuery by remember { mutableStateOf("") }
        val filteredDistricts = remember(districtQuery) {
            val q = districtQuery.trim().lowercase()
            if (q.isEmpty()) JharkhandDistricts.all
            else JharkhandDistricts.all.filter { d ->
                d.name.lowercase().contains(q) || d.aliases.any { it.contains(q) }
            }
        }
        AlertDialog(
            onDismissRequest = { showDistrictDialog = false },
            title = { Text(stringResource(R.string.select_jharkhand_district), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = districtQuery,
                        onValueChange = { districtQuery = it },
                        placeholder = { Text(stringResource(R.string.search_district_placeholder)) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_district_search_input")
                    )
                    LazyColumn(modifier = Modifier.height(280.dp)) {
                        items(filteredDistricts, key = { it.name }) { district ->
                            val isSelected = selectedDistrict.equals(district.name, ignoreCase = true)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.small)
                                    .clickable {
                                        selectedDistrict = district.name
                                        if (!hasCustomPin) {
                                            pinnedLat = district.lat
                                            pinnedLng = district.lng
                                        }
                                        showDistrictDialog = false
                                    }
                                    .padding(horizontal = 10.dp, vertical = 12.dp)
                                    .testTag("add_district_option_${district.name}"),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = district.name,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                                if (isSelected) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDistrictDialog = false }) {
                    Text(stringResource(R.string.action_dismiss))
                }
            }
        )
    }

    if (showMapPicker) {
        LocationMapPickerDialog(
            initialLat = pinnedLat,
            initialLng = pinnedLng,
            districtName = selectedDistrict,
            isDetectingLocation = isDetectingLocation,
            onRequestMyLocation = { onLocated ->
                if (LocationUtils.hasLocationPermission(context)) {
                    detectAndApplyPin(onLocated)
                } else {
                    pendingPinCallback = onLocated
                    runCatching {
                        pinLocationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                    }
                }
            },
            onDismiss = { showMapPicker = false },
            onConfirmPin = { newLat, newLng ->
                pinnedLat = newLat
                pinnedLng = newLng
                hasCustomPin = true
                JharkhandDistricts.findDistrictByLocation(newLat, newLng)?.let { matched ->
                    selectedDistrict = matched.name
                }
                showMapPicker = false
            }
        )
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}
