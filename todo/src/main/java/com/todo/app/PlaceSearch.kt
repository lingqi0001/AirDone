package com.todo.app

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

internal data class PlaceCandidate(
    val name: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val streetKey: String? = null,
)

internal data class SearchOrigin(val latitude: Double, val longitude: Double) {
    fun distanceKm(place: PlaceCandidate): Double {
        val lat = Math.toRadians(latitude)
        val otherLat = Math.toRadians(place.latitude)
        val dy = sin((otherLat - lat) / 2)
        val dx = sin(Math.toRadians(place.longitude - longitude) / 2)
        val a = dy * dy + cos(lat) * cos(otherLat) * dx * dx
        return 12742 * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }
}

internal const val PLACE_PAGE_SIZE = 8

internal fun placeChoices(
    system: List<PlaceCandidate>,
    online: List<PlaceCandidate>,
    query: String = "",
    origin: SearchOrigin? = null,
): List<PlaceCandidate> {
    val candidates = online.take(5) + system + online.drop(5)
    val distinct = mutableListOf<PlaceCandidate>()
    for (place in candidates) {
        if (place.name.isBlank() || place.latitude !in -90.0..90.0 || place.longitude !in -180.0..180.0) continue
        val duplicate = distinct.any {
            val sameAddress = (place.streetKey != null && place.streetKey == it.streetKey) ||
                (place.address.isNotBlank() && place.address == it.address)
            val tolerance = if (sameAddress) 0.003 else 0.0001
            it.name.equals(place.name, ignoreCase = true) &&
                abs(it.latitude - place.latitude) < tolerance && abs(it.longitude - place.longitude) < tolerance
        }
        if (!duplicate) distinct.add(place)
    }
    val area = schoolArea(query)
    // Rank the whole pool before paging. Keep a named school above its nearby bus stop
    // or sports field, and respect a city explicitly provided in the search.
    val terms = query.split(',', '，').map { it.trim() }.filter { it.isNotEmpty() }
    fun relevance(place: PlaceCandidate): Int = when {
        area != null && (place.name.contains(area, true) || place.address.contains(area, true)) &&
            schoolSuffix.containsMatchIn(place.name) -> 0
        terms.size > 1 && terms.all { place.name.contains(it, true) || place.address.contains(it, true) } -> 0
        terms.firstOrNull()?.equals(place.name, true) == true -> 1
        else -> 2
    }
    return distinct.sortedWith(compareBy(::relevance, { origin?.distanceKm(it) ?: 0.0 }))
}

// Surface all exact namesakes before the "more" button, including when no fix is available.
internal fun exactNameCount(choices: List<PlaceCandidate>, query: String): Int =
    choices.indexOfLast { it.name.equals(query.trim(), ignoreCase = true) } + 1

@Suppress("DEPRECATION")
internal suspend fun systemPlaces(
    context: Context,
    query: String,
    origin: SearchOrigin?,
): List<PlaceCandidate> = withContext(Dispatchers.IO) {
    if (!Geocoder.isPresent()) return@withContext emptyList()
    val geocoder = Geocoder(context.applicationContext)
    // Hint the same area while typing, rather than sorting an unrelated global shortlist.
    val south = origin?.let { (it.latitude - 0.4).coerceAtLeast(-90.0) } ?: -90.0
    val north = origin?.let { (it.latitude + 0.4).coerceAtMost(90.0) } ?: 90.0
    val west = origin?.let { (it.longitude - 0.5).coerceAtLeast(-180.0) } ?: -180.0
    val east = origin?.let { (it.longitude + 0.5).coerceAtMost(180.0) } ?: 180.0
    val addresses = if (Build.VERSION.SDK_INT >= 33) {
        withTimeoutOrNull(4500L) {
            suspendCancellableCoroutine<List<Address>> { result ->
                geocoder.getFromLocationName(query, 16, south, west, north, east, object : Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: MutableList<Address>) = result.resume(addresses)
                    override fun onError(errorMessage: String?) = result.resume(emptyList())
                })
            }
        }.orEmpty()
    } else {
        geocoder.getFromLocationName(query, 16, south, west, north, east).orEmpty()
    }
    addresses.mapNotNull { address ->
        if (!address.hasLatitude() || !address.hasLongitude()) return@mapNotNull null
        val full = address.getAddressLine(0).orEmpty().ifBlank {
            listOfNotNull(address.thoroughfare, address.subLocality, address.locality,
                address.adminArea, address.countryName).distinct().joinToString(", ")
        }
        val name = address.featureName?.takeUnless { it.isBlank() || it.all(Char::isDigit) } ?: full
        PlaceCandidate(name, full.takeUnless { it == name }.orEmpty(), address.latitude, address.longitude)
    }
}

// Split a school category from an area without treating a specific school name as a city.
private val schoolSuffix = Regex("""(?i)(?:high\s+school|middle\s+school|secondary\s+school|中学|高中)$""")

internal fun schoolArea(query: String): String? {
    val match = schoolSuffix.find(query) ?: return null
    val area = query.substring(0, match.range.first).trim()
    // Keep English proper names (e.g. "Centennial High School") intact.
    // The category expansion is for short Chinese place names in mixed queries.
    return area.takeIf {
        it.length >= 2 && it.all { ch -> ch in '一'..'鿿' } &&
            (it.length <= 3 || it.last() in "市区县州省")
    }
}

internal fun parsePhotonPlaces(response: String): List<PlaceCandidate> {
    val features = JSONObject(response).getJSONArray("features")
    return buildList {
        for (i in 0 until features.length()) {
            val feature = features.optJSONObject(i) ?: continue
            val point = feature.optJSONObject("geometry") ?: continue
            if (point.optString("type") != "Point") continue
            val coords = point.optJSONArray("coordinates") ?: continue
            val props = feature.optJSONObject("properties") ?: continue
            fun field(key: String) = props.optString(key).trim().takeIf { it.isNotEmpty() && it != "null" }
            val us = field("countrycode").equals("US", true)
            val streetParts = listOfNotNull(field("street"), field("housenumber"))
            val street = (if (us) streetParts.reversed() else streetParts).joinToString(" ").ifBlank { null }
            val name = field("name") ?: street ?: field("city") ?: continue
            val parts = if (us) {
                val city = field("city") ?: field("district") ?: field("county")
                listOfNotNull(street, city, field("state"), field("postcode"))
            } else {
                listOfNotNull(street, field("district"), field("county"), field("city"), field("state"), field("country"))
            }
            val address = parts.distinct().filterNot { it == name }.joinToString(", ")
            // A campus and its building may have different state spellings but the same postal address.
            val streetKey = if (streetParts.size == 2 && field("postcode") != null) {
                "$street|${field("postcode")}"
            } else null
            add(PlaceCandidate(name, address, coords.optDouble(1), coords.optDouble(0), streetKey))
        }
    }
}

internal fun photonSearchUrl(query: String, origin: SearchOrigin?): String {
    val area = schoolArea(query)
    val encoded = URLEncoder.encode(area ?: query, "UTF-8")
    val filter = if (area != null) "&osm_tag=amenity:school" else ""
    // This is a ranking hint, never a geographic restriction. Send only a rounded area.
    val bias = if (origin == null) "" else {
        val lat = round(origin.latitude * 10) / 10
        val lon = round(origin.longitude * 10) / 10
        "&lat=$lat&lon=$lon&location_bias_scale=0.2"
    }
    return "https://photon.komoot.io/api/?q=$encoded&limit=40$filter$bias"
}

internal fun searchPhotonBlocking(query: String, origin: SearchOrigin? = null): List<PlaceCandidate> {
    val url = URL(photonSearchUrl(query, origin))
    val connection = (url.openConnection() as HttpURLConnection).apply {
        connectTimeout = 5000
        readTimeout = 6000
        setRequestProperty("User-Agent", "ChronoReminders/1.0 (Android)")
    }
    return try {
        connection.inputStream.bufferedReader().use { parsePhotonPlaces(it.readText()) }
    } finally {
        connection.disconnect()
    }
}

internal suspend fun searchPhoton(query: String, origin: SearchOrigin?): List<PlaceCandidate> = withContext(Dispatchers.IO) {
    searchPhotonBlocking(query, origin)
}
