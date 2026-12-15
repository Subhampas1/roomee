package com.example.utils

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import com.example.data.PropertyListing
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class JharkhandDistrict(
    val name: String,
    val lat: Double,
    val lng: Double,
    val aliases: List<String> = emptyList()
)

data class LocationDetectionResult(
    val district: String?,
    val lat: Double?,
    val lng: Double?,
    val hasFix: Boolean
)

object JharkhandDistricts {
    const val DEFAULT_DISTRICT = "Hazaribagh"
    const val ALL_DISTRICTS = "All"

    val all: List<JharkhandDistrict> = listOf(
        JharkhandDistrict("Bokaro", 23.6693, 86.1511, listOf("bokaro steel city", "chas")),
        JharkhandDistrict("Chatra", 24.2063, 84.8703),
        JharkhandDistrict("Deoghar", 24.4852, 86.6948, listOf("baidyanath dham")),
        JharkhandDistrict("Dhanbad", 23.7957, 86.4304, listOf("jharia", "saraidhela", "ism", "iit ism")),
        JharkhandDistrict("Dumka", 24.2675, 87.2485),
        JharkhandDistrict("East Singhbhum", 22.8046, 86.2029, listOf("jamshedpur", "sakchi", "bistupur", "adityapur", "mango", "telco")),
        JharkhandDistrict("Garhwa", 24.1619, 83.8087),
        JharkhandDistrict("Giridih", 24.1913, 86.3007),
        JharkhandDistrict("Godda", 24.8255, 87.2135),
        JharkhandDistrict("Gumla", 23.0439, 84.5396),
        JharkhandDistrict(
            "Hazaribagh",
            23.9935,
            85.3585,
            listOf("matwari", "korrah", "vbu", "babu gaon", "boddom bazar", "columba", "annada")
        ),
        JharkhandDistrict("Jamtara", 23.9628, 86.8012),
        JharkhandDistrict("Khunti", 23.0715, 85.2788),
        JharkhandDistrict("Koderma", 24.4676, 85.5936, listOf("jhumri telaiya", "tilaiya")),
        JharkhandDistrict("Latehar", 23.7441, 84.5023),
        JharkhandDistrict("Lohardaga", 23.4342, 84.6820),
        JharkhandDistrict("Pakur", 24.6336, 87.8492),
        JharkhandDistrict("Palamu", 24.0366, 84.0695, listOf("daltonganj", "medininagar")),
        JharkhandDistrict("Ramgarh", 23.6302, 85.5186, listOf("patratu", "ramgarh cantt")),
        JharkhandDistrict("Ranchi", 23.3441, 85.3096, listOf("lalpur", "kanke", "bariatu", "morabadi", "doranda", "harmu", "hatia")),
        JharkhandDistrict("Sahibganj", 25.2427, 87.6410),
        JharkhandDistrict("Seraikela Kharsawan", 22.7011, 85.9327, listOf("seraikela", "gamharia")),
        JharkhandDistrict("Simdega", 22.6152, 84.5028),
        JharkhandDistrict("West Singhbhum", 22.5513, 85.8072, listOf("chaibasa", "chakradharpur"))
    )

    val names: List<String> = all.map { it.name }

    fun findByNameOrAlias(raw: String): JharkhandDistrict? {
        val clean = raw.trim().lowercase()
        if (clean.isBlank() || clean == "all") return null
        all.firstOrNull { it.name.equals(clean, ignoreCase = true) }?.let { return it }
        all.firstOrNull { d -> clean.contains(d.name.lowercase()) }?.let { return it }
        return all.firstOrNull { d -> d.aliases.any { alias -> clean.contains(alias) } }
    }

    fun resolveDistrict(listing: PropertyListing): String {
        findByNameOrAlias(listing.locality)?.let { return it.name }
        findByNameOrAlias(listing.title)?.let { return it.name }
        val lat = listing.lat
        val lng = listing.lng
        if (lat in 21.5..25.6 && lng in 83.0..88.2) {
            val nearest = all.minByOrNull { d ->
                LocationUtils.calculateDistance(lat, lng, d.lat, d.lng)
            }
            if (nearest != null && LocationUtils.calculateDistance(lat, lng, nearest.lat, nearest.lng) <= 75.0) {
                return nearest.name
            }
        }
        return "Hazaribagh"
    }

    fun buildLocalityWithDistrict(localityInput: String, district: String): String {
        val cleanLocality = localityInput.trim()
        val cleanDistrict = findByNameOrAlias(district)?.name ?: DEFAULT_DISTRICT
        if (cleanLocality.isBlank()) return cleanDistrict
        return if (cleanLocality.contains(cleanDistrict, ignoreCase = true)) {
            cleanLocality
        } else {
            "$cleanLocality, $cleanDistrict"
        }
    }

    fun findDistrictByLocation(lat: Double, lng: Double): JharkhandDistrict? {
        if (lat.isNaN() || lng.isNaN()) return null
        if (lat !in 21.5..25.6 || lng !in 83.0..88.2) return null
        val nearest = all.minByOrNull { d ->
            LocationUtils.calculateDistance(lat, lng, d.lat, d.lng)
        } ?: return null
        return nearest.takeIf { LocationUtils.calculateDistance(lat, lng, it.lat, it.lng) <= 100.0 }
    }
}

object LocationUtils {
    private const val FRESH_LOCATION_MAX_AGE_MS = 2 * 60 * 1000L

    fun hasLocationPermission(context: Context): Boolean {
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return coarse || fine
    }

    private fun isValidCoordinateLocation(location: Location?): Boolean {
        if (location == null) return false
        val lat = location.latitude
        val lng = location.longitude
        return !lat.isNaN() && !lng.isNaN() &&
            lat in -90.0..90.0 && lng in -180.0..180.0 &&
            (lat != 0.0 || lng != 0.0)
    }

    @SuppressLint("MissingPermission")
    private fun bestLastKnownLocation(lm: LocationManager): Location? {
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
            runCatching { lm.getProviders(true) }.getOrNull()?.forEach { p ->
                if (p !in this) add(p)
            }
        }
        return providers.mapNotNull { provider ->
            runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
        }.filter { isValidCoordinateLocation(it) }
            .maxByOrNull { it.time }
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestFreshLocationFromProvider(
        context: Context,
        lm: LocationManager,
        provider: String
    ): Location? = suspendCancellableCoroutine { cont ->
        val cancelSignal = CancellationSignal()
        cont.invokeOnCancellation {
            runCatching { cancelSignal.cancel() }
        }
        runCatching {
            LocationManagerCompat.getCurrentLocation(
                lm,
                provider,
                cancelSignal,
                ContextCompat.getMainExecutor(context)
            ) { location ->
                if (cont.isActive) {
                    cont.resume(location?.takeIf { isValidCoordinateLocation(it) })
                }
            }
        }.onFailure {
            if (cont.isActive) cont.resume(null)
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun detectCurrentLocation(context: Context): Location? {
        if (!hasLocationPermission(context)) return null
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null

        val lastKnown = bestLastKnownLocation(lm)
        val now = System.currentTimeMillis()
        if (lastKnown != null && (now - lastKnown.time) in 0L..FRESH_LOCATION_MAX_AGE_MS) {
            return lastKnown
        }

        val enabledProviders = buildList {
            val allCandidateProviders = buildList {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    add(LocationManager.FUSED_PROVIDER)
                }
                add(LocationManager.NETWORK_PROVIDER)
                add(LocationManager.GPS_PROVIDER)
            }
            allCandidateProviders.forEach { p ->
                val enabled = runCatching { lm.isProviderEnabled(p) }.getOrDefault(false)
                if (enabled) add(p)
            }
            runCatching { lm.getProviders(true) }.getOrNull()?.forEach { p ->
                if (p != LocationManager.PASSIVE_PROVIDER && p !in this) add(p)
            }
        }

        if (enabledProviders.isNotEmpty()) {
            val liveFix = withTimeoutOrNull(4500L) {
                coroutineScope {
                    val jobs = enabledProviders.map { provider ->
                        async {
                            requestFreshLocationFromProvider(context, lm, provider)
                        }
                    }
                    var found: Location? = null
                    val remaining = jobs.toMutableList()
                    while (remaining.isNotEmpty() && found == null) {
                        val (completedJob, loc) = select<Pair<kotlinx.coroutines.Deferred<Location?>, Location?>> {
                            remaining.forEach { job ->
                                job.onAwait { result -> job to result }
                            }
                        }
                        remaining.remove(completedJob)
                        if (loc != null) {
                            found = loc
                        }
                    }
                    remaining.forEach { it.cancel() }
                    found
                }
            }
            if (liveFix != null) return liveFix
        }

        return lastKnown
    }

    suspend fun detectCurrentCoordinates(context: Context): Pair<Double, Double>? {
        val loc = detectCurrentLocation(context) ?: return null
        return loc.latitude to loc.longitude
    }

    @Suppress("DEPRECATION")
    fun resolveDistrictFromCoordinates(
        context: Context,
        lat: Double,
        lng: Double
    ): String? {
        JharkhandDistricts.findDistrictByLocation(lat, lng)?.let { return it.name }
        if (Geocoder.isPresent()) {
            val addresses = runCatching {
                Geocoder(context, Locale.ENGLISH).getFromLocation(lat, lng, 1)
            }.getOrNull()
            val addr = addresses?.firstOrNull()
            if (addr != null) {
                listOfNotNull(addr.subAdminArea, addr.locality, addr.subLocality, addr.adminArea).forEach { candidate ->
                    JharkhandDistricts.findByNameOrAlias(candidate)?.let { return it.name }
                }
            }
        }
        return null
    }

    @Suppress("DEPRECATION")
    fun reverseGeocodeLocality(context: Context, lat: Double, lng: Double): String? {
        if (!Geocoder.isPresent()) return null
        val addr = runCatching {
            Geocoder(context, Locale.ENGLISH).getFromLocation(lat, lng, 1)?.firstOrNull()
        }.getOrNull() ?: return null
        return listOfNotNull(
            addr.subLocality?.trim()?.takeIf { it.isNotBlank() },
            addr.thoroughfare?.trim()?.takeIf { it.isNotBlank() },
            addr.locality?.trim()?.takeIf { it.isNotBlank() }
        ).distinct().take(2).joinToString(", ").takeIf { it.isNotBlank() }
    }

    suspend fun detectDistrictResult(context: Context): LocationDetectionResult {
        val location = detectCurrentLocation(context)
            ?: return LocationDetectionResult(district = null, lat = null, lng = null, hasFix = false)
        val district = resolveDistrictFromCoordinates(context, location.latitude, location.longitude)
        return LocationDetectionResult(
            district = district,
            lat = location.latitude,
            lng = location.longitude,
            hasFix = true
        )
    }

    @SuppressLint("MissingPermission")
    fun detectDistrictFromLocation(context: Context): String? {
        if (!hasLocationPermission(context)) return null
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val bestLocation = bestLastKnownLocation(lm) ?: return null
        return resolveDistrictFromCoordinates(context, bestLocation.latitude, bestLocation.longitude)
    }

    // Returns distance in km
    fun calculateDistance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0 // Radius of earth in km
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return r * c
    }

    fun buildMapsUri(title: String, locality: String, lat: Double, lng: Double): Uri {
        val hasValidCoords = !lat.isNaN() && !lng.isNaN() &&
            lat in -90.0..90.0 && lng in -180.0..180.0 &&
            (lat != 0.0 || lng != 0.0)
        val label = listOfNotNull(
            title.trim().takeIf { it.isNotBlank() },
            locality.trim().takeIf { it.isNotBlank() }
        ).joinToString(", ").ifBlank { "Jharkhand" }
        return if (hasValidCoords) {
            Uri.parse("geo:$lat,$lng?q=$lat,$lng(${Uri.encode(label)})")
        } else {
            Uri.parse("geo:0,0?q=${Uri.encode("$label, Jharkhand")}")
        }
    }

    fun openInMaps(context: Context, title: String, locality: String, lat: Double, lng: Double): Boolean {
        val geoUri = buildMapsUri(title, locality, lat, lng)
        val mapsIntent = Intent(Intent.ACTION_VIEW, geoUri).apply {
            setPackage("com.google.android.apps.maps")
        }
        try {
            if (mapsIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(mapsIntent)
                return true
            }
        } catch (_: Exception) {
        }

        val genericGeoIntent = Intent(Intent.ACTION_VIEW, geoUri)
        try {
            if (genericGeoIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(genericGeoIntent)
                return true
            }
        } catch (_: Exception) {
        }

        val query = if (!lat.isNaN() && !lng.isNaN() && (lat != 0.0 || lng != 0.0)) {
            "$lat,$lng"
        } else {
            "${locality.trim().ifBlank { title }}, Jharkhand"
        }
        val webUri = Uri.parse("https://www.google.com/maps/search/?api=1&query=${Uri.encode(query)}")
        return try {
            context.startActivity(Intent(Intent.ACTION_VIEW, webUri))
            true
        } catch (_: Exception) {
            Toast.makeText(context, "Unable to open map app", Toast.LENGTH_SHORT).show()
            false
        }
    }
}
