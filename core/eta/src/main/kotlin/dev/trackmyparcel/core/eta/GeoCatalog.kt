package dev.trackmyparcel.core.eta

import dev.trackmyparcel.core.model.GeoPlace
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.nio.charset.StandardCharsets
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

@Serializable
data class CityEntry(
    val name: String,
    val aliases: List<String> = emptyList(),
    val country: String,
    val region: String? = null,
    val lat: Double,
    val lon: Double
)

interface GeoCatalog {
    fun resolve(place: GeoPlace): GeoPlace
    fun distanceKm(from: GeoPlace, to: GeoPlace): Int?
    fun search(query: String, limit: Int = 6): List<GeoPlace>
}

class OfflineGeoCatalog(
    private val entries: List<CityEntry> = loadBundledCities()
) : GeoCatalog {

    private val lookup: List<Pair<String, CityEntry>> = buildList {
        for (entry in entries) {
            add(entry.name.lowercase() to entry)
            for (alias in entry.aliases) {
                add(alias.lowercase() to entry)
            }
        }
    }.sortedByDescending { it.first.length }

    override fun resolve(place: GeoPlace): GeoPlace {
        if (place.hasCoordinates && place.countryCode != null) return place
        val normalizedLabel = place.label.lowercase()
        val matched = lookup.firstOrNull { (token, entry) ->
            val countryOk = place.countryCode == null || place.countryCode.equals(entry.country, ignoreCase = true)
            countryOk && containsWord(normalizedLabel, token)
        }?.second ?: return place

        return place.copy(
            countryCode = place.countryCode ?: matched.country,
            regionCode = place.regionCode ?: matched.region,
            latitude = place.latitude ?: matched.lat,
            longitude = place.longitude ?: matched.lon
        )
    }

    override fun distanceKm(from: GeoPlace, to: GeoPlace): Int? {
        val a = resolve(from)
        val b = resolve(to)
        val lat1 = a.latitude ?: return null
        val lon1 = a.longitude ?: return null
        val lat2 = b.latitude ?: return null
        val lon2 = b.longitude ?: return null
        return haversineKm(lat1, lon1, lat2, lon2).roundToInt()
    }

    override fun search(query: String, limit: Int): List<GeoPlace> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        return entries
            .filter { entry ->
                entry.name.lowercase().contains(q) ||
                    entry.aliases.any { it.lowercase().contains(q) } ||
                    entry.country.lowercase() == q
            }
            .take(limit)
            .map { entry ->
                GeoPlace(
                    label = listOfNotNull(entry.name, entry.region, entry.country).joinToString(", "),
                    countryCode = entry.country,
                    regionCode = entry.region,
                    latitude = entry.lat,
                    longitude = entry.lon
                )
            }
    }

    private fun containsWord(haystack: String, needle: String): Boolean {
        val idx = haystack.indexOf(needle)
        if (idx < 0) return false
        val beforeOk = idx == 0 || !haystack[idx - 1].isLetterOrDigit()
        val end = idx + needle.length
        val afterOk = end >= haystack.length || !haystack[end].isLetterOrDigit()
        return beforeOk && afterOk
    }

    companion object {
        private const val EARTH_RADIUS_KM = 6371.0
        private val json = Json { ignoreUnknownKeys = true }

        fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val rLat1 = Math.toRadians(lat1)
            val rLat2 = Math.toRadians(lat2)
            val a = sin(dLat / 2) * sin(dLat / 2) +
                cos(rLat1) * cos(rLat2) * sin(dLon / 2) * sin(dLon / 2)
            val c = 2 * atan2(sqrt(a), sqrt(1 - a))
            return EARTH_RADIUS_KM * c
        }

        fun loadBundledCities(): List<CityEntry> {
            val stream = OfflineGeoCatalog::class.java.classLoader
                ?.getResourceAsStream("cities.json")
                ?: return emptyList()
            return stream.bufferedReader(StandardCharsets.UTF_8).use {
                json.decodeFromString<List<CityEntry>>(it.readText())
            }
        }
    }
}
