package com.example.ui.components

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.R
import com.example.ui.theme.LocalRoomeeDarkTheme
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sinh
import kotlin.math.tan

object MapTileMath {
    private const val MIN_LAT = -85.05112878
    private const val MAX_LAT = 85.05112878

    fun latLngToWorldTile(lat: Double, lng: Double, zoom: Int): Pair<Double, Double> {
        val n = 2.0.pow(zoom)
        val clampedLat = lat.coerceIn(MIN_LAT, MAX_LAT)
        val clampedLng = ((lng + 180.0) % 360.0 + 360.0) % 360.0 - 180.0
        val latRad = Math.toRadians(clampedLat)
        val x = (clampedLng + 180.0) / 360.0 * n
        val y = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n
        return x to y.coerceIn(0.0, n - 1e-6)
    }

    fun worldTileToLatLng(tileX: Double, tileY: Double, zoom: Int): Pair<Double, Double> {
        val n = 2.0.pow(zoom)
        val wrappedX = ((tileX % n) + n) % n
        val clampedY = tileY.coerceIn(0.0, n - 1e-6)
        val lng = wrappedX / n * 360.0 - 180.0
        val latRad = atan(sinh(PI * (1.0 - 2.0 * clampedY / n)))
        val lat = Math.toDegrees(latRad).coerceIn(MIN_LAT, MAX_LAT)
        return lat to lng
    }

    fun formatCoordinates(lat: Double, lng: Double): String {
        return String.format(Locale.US, "%.4f, %.4f", lat, lng)
    }
}

@Composable
fun RoomeeTileMapViewport(
    centerLat: Double,
    centerLng: Double,
    pinLat: Double,
    pinLng: Double,
    zoom: Int,
    modifier: Modifier = Modifier,
    interactive: Boolean = false,
    onMapPanByPx: ((dxPx: Float, dyPx: Float, tileSizePx: Float) -> Unit)? = null,
    onMapTapAtLatLng: ((lat: Double, lng: Double) -> Unit)? = null
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val isDark = LocalRoomeeDarkTheme.current
    val tileSizeDp = 192.dp
    val tileSizePx = with(density) { tileSizeDp.toPx() }
    val bgBaseColor = if (isDark) Color(0xFF1B232D) else Color(0xFFEAF0F6)
    val gridColor = if (isDark) Color(0xFF2B3746) else Color(0xFFD5E0EC)
    val roadColor = if (isDark) Color(0xFF364557) else Color(0xFFFFFFFF)

    BoxWithConstraints(
        modifier = modifier
            .clipToBounds()
            .background(bgBaseColor)
            .then(
                if (interactive) {
                    Modifier
                        .pointerInput(zoom, centerLat, centerLng) {
                            detectTapGestures { offset ->
                                val dxTiles = (offset.x - size.width / 2f) / tileSizePx
                                val dyTiles = (offset.y - size.height / 2f) / tileSizePx
                                val (cTileX, cTileY) = MapTileMath.latLngToWorldTile(centerLat, centerLng, zoom)
                                val (tappedLat, tappedLng) = MapTileMath.worldTileToLatLng(
                                    cTileX + dxTiles,
                                    cTileY + dyTiles,
                                    zoom
                                )
                                onMapTapAtLatLng?.invoke(tappedLat, tappedLng)
                            }
                        }
                        .pointerInput(zoom) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                onMapPanByPx?.invoke(dragAmount.x, dragAmount.y, tileSizePx)
                            }
                        }
                } else {
                    Modifier
                }
            )
    ) {
        val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val heightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        val (centerTileX, centerTileY) = MapTileMath.latLngToWorldTile(centerLat, centerLng, zoom)
        val (pinTileX, pinTileY) = MapTileMath.latLngToWorldTile(pinLat, pinLng, zoom)

        // Crisp offline/fallback cartographic canvas grid aligned to tile coordinates
        Canvas(modifier = Modifier.fillMaxSize()) {
            val subCellPx = tileSizePx / 4f
            val offsetX = -((centerTileX * tileSizePx) % subCellPx).toFloat()
            val offsetY = -((centerTileY * tileSizePx) % subCellPx).toFloat()

            var x = offsetX
            while (x < size.width + subCellPx) {
                drawLine(
                    color = gridColor,
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 1f
                )
                x += subCellPx
            }
            var y = offsetY
            while (y < size.height + subCellPx) {
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1f
                )
                y += subCellPx
            }

            // Major arterial grid lines aligned to tile edges
            val majorX = -((centerTileX * tileSizePx) % tileSizePx).toFloat()
            val majorY = -((centerTileY * tileSizePx) % tileSizePx).toFloat()
            var mx = majorX
            while (mx < size.width + tileSizePx) {
                drawLine(
                    color = roadColor.copy(alpha = 0.7f),
                    start = Offset(mx, 0f),
                    end = Offset(mx, size.height),
                    strokeWidth = 3f
                )
                mx += tileSizePx
            }
            var my = majorY
            while (my < size.height + tileSizePx) {
                drawLine(
                    color = roadColor.copy(alpha = 0.7f),
                    start = Offset(0f, my),
                    end = Offset(size.width, my),
                    strokeWidth = 3f
                )
                my += tileSizePx
            }
        }

        // Live HTTPS Slippy Map tiles (Carto Voyager) - skipped in Compose Previews / Robolectric unit tests
        val isPreviewOrRobolectric = LocalInspectionMode.current ||
            Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
        if (!isPreviewOrRobolectric) {
            val maxTileCount = 1 shl zoom
            val minTileX = floor(centerTileX - widthPx / (2f * tileSizePx)).toInt() - 1
            val maxTileX = ceil(centerTileX + widthPx / (2f * tileSizePx)).toInt() + 1
            val minTileY = floor(centerTileY - heightPx / (2f * tileSizePx)).toInt().coerceAtLeast(0)
            val maxTileY = ceil(centerTileY + heightPx / (2f * tileSizePx)).toInt().coerceAtMost(maxTileCount - 1)

            for (tx in minTileX..maxTileX) {
                val wrappedX = ((tx % maxTileCount) + maxTileCount) % maxTileCount
                for (ty in minTileY..maxTileY) {
                    val leftPx = widthPx / 2f + (tx - centerTileX) * tileSizePx
                    val topPx = heightPx / 2f + (ty - centerTileY) * tileSizePx
                    val tileUrl = "https://basemaps.cartocdn.com/rastertiles/voyager/$zoom/$wrappedX/$ty.png"
                    val request = remember(tileUrl) {
                        ImageRequest.Builder(context)
                            .data(tileUrl)
                            .setHeader("User-Agent", "RoomeeAndroid/1.0")
                            .diskCachePolicy(CachePolicy.DISABLED)
                            .memoryCachePolicy(CachePolicy.ENABLED)
                            .crossfade(false)
                            .build()
                    }
                    AsyncImage(
                        model = request,
                        contentDescription = null,
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier
                            .offset { IntOffset(leftPx.roundToInt(), topPx.roundToInt()) }
                            .size(tileSizeDp + 1.dp)
                    )
                }
            }
        }

        // Pin marker anchored directly at (pinLat, pinLng)
        val pinCenterPxX = widthPx / 2f + (pinTileX - centerTileX) * tileSizePx
        val pinCenterPxY = heightPx / 2f + (pinTileY - centerTileY) * tileSizePx
        val pinSizePx = with(density) { 40.dp.toPx() }
        val haloRadiusPx = with(density) { 18.dp.toPx() }
        val pinPopScale = remember { Animatable(1f) }
        LaunchedEffect(pinLat, pinLng) {
            pinPopScale.snapTo(0.8f)
            pinPopScale.animateTo(1.16f, tween(90))
            pinPopScale.animateTo(
                1f,
                spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
            )
        }

        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        (pinCenterPxX - pinSizePx / 2f).roundToInt(),
                        (pinCenterPxY - pinSizePx * 0.88f).roundToInt()
                    )
                }
                .size(40.dp)
                .graphicsLayer {
                    scaleX = pinPopScale.value
                    scaleY = pinPopScale.value
                },
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .size(20.dp)
            ) {}
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                border = BorderStroke(2.dp, Color.White),
                shadowElevation = 4.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .size(32.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = stringResource(R.string.property_location_title),
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            Canvas(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .size(8.dp)
            ) {
                drawCircle(
                    color = Color(0xFF1F2937).copy(alpha = 0.35f),
                    radius = (haloRadiusPx * 0.16f).coerceAtMost(size.minDimension / 2f)
                )
            }
        }
    }
}

@Composable
fun RoomeeMapPreview(
    lat: Double,
    lng: Double,
    label: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    testTagName: String? = null,
    onClick: (() -> Unit)? = null
) {
    val safeLat = lat.takeIf { !it.isNaN() && it in -85.0..85.0 && (it != 0.0 || lng != 0.0) } ?: 23.9935
    val safeLng = lng.takeIf { !it.isNaN() && it in -180.0..180.0 && (lat != 0.0 || it != 0.0) } ?: 85.3585

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(142.dp)
            .clip(MaterialTheme.shapes.large)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .then(if (testTagName != null) Modifier.testTag(testTagName) else Modifier),
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            RoomeeTileMapViewport(
                centerLat = safeLat,
                centerLng = safeLng,
                pinLat = safeLat,
                pinLng = safeLng,
                zoom = 15,
                interactive = false,
                modifier = Modifier.fillMaxSize()
            )

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = label.ifBlank { MapTileMath.formatCoordinates(safeLat, safeLng) },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (!actionLabel.isNullOrBlank()) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.OpenInNew,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = actionLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LocationMapPickerDialog(
    initialLat: Double,
    initialLng: Double,
    districtName: String,
    isDetectingLocation: Boolean,
    onRequestMyLocation: ((lat: Double, lng: Double) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onConfirmPin: (lat: Double, lng: Double) -> Unit
) {
    val haptics = rememberRoomeeHaptics()
    var centerLat by remember { mutableDoubleStateOf(initialLat) }
    var centerLng by remember { mutableDoubleStateOf(initialLng) }
    var pinLat by remember { mutableDoubleStateOf(initialLat) }
    var pinLng by remember { mutableDoubleStateOf(initialLng) }
    var zoom by remember { mutableIntStateOf(15) }

    LaunchedEffect(initialLat, initialLng) {
        centerLat = initialLat
        centerLng = initialLng
        pinLat = initialLat
        pinLng = initialLng
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .testTag("location_map_picker_dialog"),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.property_location_pin_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.pin_location_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_dismiss))
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(330.dp)
                        .clip(MaterialTheme.shapes.large)
                        .testTag("map_picker_canvas")
                ) {
                    RoomeeTileMapViewport(
                        centerLat = centerLat,
                        centerLng = centerLng,
                        pinLat = pinLat,
                        pinLng = pinLng,
                        zoom = zoom,
                        interactive = true,
                        onMapPanByPx = { dxPx, dyPx, tileSizePx ->
                            val (cTileX, cTileY) = MapTileMath.latLngToWorldTile(centerLat, centerLng, zoom)
                            val (nextLat, nextLng) = MapTileMath.worldTileToLatLng(
                                cTileX - dxPx / tileSizePx,
                                cTileY - dyPx / tileSizePx,
                                zoom
                            )
                            centerLat = nextLat
                            centerLng = nextLng
                        },
                        onMapTapAtLatLng = { tappedLat, tappedLng ->
                            haptics.thump()
                            pinLat = tappedLat
                            pinLng = tappedLng
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    // Top district & coordinate pill
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Map,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "$districtName • ${MapTileMath.formatCoordinates(pinLat, pinLng)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.testTag("map_picker_coords_label")
                            )
                        }
                    }

                    // Bottom-left My Location button
                    FilledTonalButton(
                        onClick = {
                            haptics.tap()
                            onRequestMyLocation { newLat, newLng ->
                                haptics.confirm()
                                centerLat = newLat
                                centerLng = newLng
                                pinLat = newLat
                                pinLng = newLng
                                zoom = 16
                            }
                        },
                        enabled = !isDetectingLocation,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(10.dp)
                            .testTag("map_picker_my_location_button")
                    ) {
                        if (isDetectingLocation) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(15.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.MyLocation,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(
                                if (isDetectingLocation) R.string.detecting_location else R.string.use_my_location
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    // Bottom-right Zoom Controls
                    val zoomInInteraction = remember { MutableInteractionSource() }
                    val zoomOutInteraction = remember { MutableInteractionSource() }
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilledTonalIconButton(
                            onClick = {
                                if (zoom < 18) {
                                    haptics.tick()
                                    zoom++
                                }
                            },
                            enabled = zoom < 18,
                            interactionSource = zoomInInteraction,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                            ),
                            modifier = Modifier
                                .size(40.dp)
                                .iconPressScale(zoomInInteraction)
                                .testTag("map_picker_zoom_in")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Zoom in", modifier = Modifier.size(18.dp))
                        }
                        FilledTonalIconButton(
                            onClick = {
                                if (zoom > 11) {
                                    haptics.tick()
                                    zoom--
                                }
                            },
                            enabled = zoom > 11,
                            interactionSource = zoomOutInteraction,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                            ),
                            modifier = Modifier
                                .size(40.dp)
                                .iconPressScale(zoomOutInteraction)
                                .testTag("map_picker_zoom_out")
                        ) {
                            Icon(Icons.Default.Remove, contentDescription = "Zoom out", modifier = Modifier.size(18.dp))
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            haptics.tap()
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = MaterialTheme.shapes.large
                    ) {
                        Text(stringResource(R.string.cancel_cta))
                    }
                    Button(
                        onClick = {
                            haptics.confirm()
                            onConfirmPin(pinLat, pinLng)
                        },
                        modifier = Modifier
                            .weight(1.4f)
                            .height(48.dp)
                            .testTag("confirm_pin_location_button"),
                        shape = MaterialTheme.shapes.large
                    ) {
                        Text(
                            text = stringResource(R.string.confirm_pin_location),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
