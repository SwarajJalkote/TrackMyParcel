package dev.trackmyparcel.android.logos

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.trackmyparcel.core.model.CourierId
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URI
import java.util.concurrent.ConcurrentHashMap

/**
 * Single owner for courier logo loading & local-first caching.
 * Lookup order:
 * 1. In-memory map (0ms)
 * 2. Disk cache (`filesDir/courier_logos/<key>.png`) — fetched once, never re-fetched on app open
 * 3. Bundled APK assets (`assets/courier_logos/<courierId>.png`)
 * 4. One-time HTTPS fetch fallback (stores to disk forever; 7-day negative cache on failure)
 */
class CourierLogoStore(
    private val context: Context,
    private val httpClient: HttpClient
) {
    private val diskDir = File(context.filesDir, "courier_logos").apply { mkdirs() }
    private val prefs = context.getSharedPreferences("courier_logo_failures", Context.MODE_PRIVATE)
    private val memoryCache = ConcurrentHashMap<String, ImageBitmap>()
    private val bundledNames: Set<String> = runCatching {
        context.assets.list(ASSET_DIR)?.toSet().orEmpty()
    }.getOrDefault(emptySet())
    private val fetchLocks = ConcurrentHashMap<String, Mutex>()

    /** Synchronous memory check to avoid flicker on recomposition. */
    fun peek(courierId: CourierId, canonicalUrl: String?): ImageBitmap? {
        val key = cacheKey(courierId, canonicalUrl)
        return memoryCache[key]
    }

    suspend fun getOrFetch(courierId: CourierId, canonicalUrl: String?): ImageBitmap? {
        val key = cacheKey(courierId, canonicalUrl)
        memoryCache[key]?.let { return it }

        val lock = fetchLocks.getOrPut(key) { Mutex() }
        return lock.withLock {
            memoryCache[key]?.let { return@withLock it }

            // 2. Disk cache
            val diskFile = File(diskDir, "$key.png")
            if (diskFile.exists() && diskFile.length() > 100L) {
                decodeBitmap(diskFile.readBytes())?.let { bitmap ->
                    val img = bitmap.asImageBitmap()
                    memoryCache[key] = img
                    return@withLock img
                }
            }

            // 3. Bundled APK asset (zero network on fresh install)
            val assetFile = "${courierId.value.lowercase()}.png"
            if (assetFile in bundledNames) {
                val bytes = runCatching {
                    context.assets.open("$ASSET_DIR/$assetFile").use { it.readBytes() }
                }.getOrNull()
                if (bytes != null) {
                    decodeBitmap(bytes)?.let { bitmap ->
                        val img = bitmap.asImageBitmap()
                        memoryCache[key] = img
                        return@withLock img
                    }
                }
            }

            // 4. Negative cache guard so dead domains aren't hammered on every open
            val lastFail = prefs.getLong(key, 0L)
            val now = System.currentTimeMillis()
            if (lastFail > 0L && (now - lastFail) < NEGATIVE_CACHE_MS) {
                return@withLock null
            }

            // 5. One-time HTTPS fetch fallback for new/unknown couriers or custom store domains
            val domain = extractDomain(courierId, canonicalUrl) ?: return@withLock null
            val candidateUrls = listOf(
                "https://www.google.com/s2/favicons?domain=$domain&sz=128",
                "https://icons.duckduckgo.com/ip3/$domain.ico",
                "https://$domain/favicon.ico"
            )
            for (url in candidateUrls) {
                val bitmap = fetchValidBitmap(url) ?: continue
                saveAtomically(diskFile, bitmap)
                prefs.edit().remove(key).apply()
                val img = bitmap.asImageBitmap()
                memoryCache[key] = img
                return@withLock img
            }

            prefs.edit().putLong(key, now).apply()
            null
        }
    }

    private suspend fun fetchValidBitmap(url: String): Bitmap? = withContext(Dispatchers.IO) {
        val response = runCatching { httpClient.get(url) }.getOrNull() ?: return@withContext null
        if (response.status != HttpStatusCode.OK) return@withContext null
        val bytes = runCatching { response.bodyAsBytes() }.getOrNull() ?: return@withContext null
        if (bytes.size < 150) return@withContext null
        decodeBitmap(bytes)
    }

    private fun decodeBitmap(bytes: ByteArray): Bitmap? = runCatching {
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.takeIf { it.width >= 16 && it.height >= 16 }
    }.getOrNull()

    private suspend fun saveAtomically(target: File, bitmap: Bitmap) = withContext(Dispatchers.IO) {
        runCatching {
            val tmp = File(target.parentFile, "${target.name}.tmp")
            tmp.outputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 92, out)
            }
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        }
    }

    private fun cacheKey(courierId: CourierId, canonicalUrl: String?): String {
        if (courierId != CourierId.GENERIC) {
            return courierId.value.lowercase().replace(Regex("[^a-z0-9_\\-]"), "_")
        }
        val host = canonicalUrl?.let { runCatching { URI(it).host?.lowercase()?.removePrefix("www.") }.getOrNull() }
        return if (!host.isNullOrBlank()) {
            "host_${host.replace(Regex("[^a-z0-9_\\-]"), "_")}"
        } else {
            "generic"
        }
    }

    private fun extractDomain(courierId: CourierId, canonicalUrl: String?): String? {
        canonicalUrl?.let {
            val host = runCatching { URI(it).host?.lowercase()?.removePrefix("www.") }.getOrNull()
            if (!host.isNullOrBlank()) return host
        }
        return KNOWN_DOMAINS[courierId.value.lowercase()]
    }

    companion object {
        private const val ASSET_DIR = "courier_logos"
        private const val NEGATIVE_CACHE_MS = 7L * 24L * 60L * 60L * 1000L // 7 days

        private val KNOWN_DOMAINS = mapOf(
            "delhivery" to "delhivery.com",
            "shiprocket" to "shiprocket.in",
            "indiapost" to "indiapost.gov.in",
            "bluedart" to "bluedart.com",
            "ekart" to "ekartlogistics.com",
            "dtdc" to "dtdc.in",
            "usps" to "usps.com",
            "ups" to "ups.com",
            "fedex" to "fedex.com",
            "dhl" to "dhl.com",
            "amazon" to "amazon.com",
            "flipkart" to "flipkart.com",
            "shopify" to "shop.app"
        )
    }
}
