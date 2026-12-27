package dev.trackmyparcel.android.settings

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

data class AppSettings(
    val autoRefreshEnabled: Boolean = true,
    val syncIntervalHours: Int = 24,        // 1, 6, 12, 24 (0 = off via autoRefreshEnabled)
    val notifyDeliveringToday: Boolean = true,
    val notifyDelaysAndErrors: Boolean = true,
    val notifyDelivered: Boolean = false,
    val defaultDestination: String = "",
    val morningAlertHour: Int = 8,
    val morningAlertMinute: Int = 30,
    val notificationPromptShown: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val useDynamicColor: Boolean = false
)

/**
 * Stores non-sensitive user preferences and Keystore-encrypted optional BYOK API keys.
 */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("trackmyparcel_prefs", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun load(): AppSettings = AppSettings(
        autoRefreshEnabled = prefs.getBoolean(KEY_AUTO_REFRESH, true),
        syncIntervalHours = prefs.getInt(KEY_SYNC_INTERVAL, 24),
        notifyDeliveringToday = prefs.getBoolean(KEY_NOTIFY_TODAY, true),
        notifyDelaysAndErrors = prefs.getBoolean(KEY_NOTIFY_DELAYS, true),
        notifyDelivered = prefs.getBoolean(KEY_NOTIFY_DELIVERED, false),
        defaultDestination = prefs.getString(KEY_DEFAULT_DEST, "").orEmpty(),
        morningAlertHour = prefs.getInt(KEY_ALERT_HOUR, 8),
        morningAlertMinute = prefs.getInt(KEY_ALERT_MINUTE, 30),
        notificationPromptShown = prefs.getBoolean(KEY_NOTIF_PROMPT_SHOWN, false),
        themeMode = prefs.getString(KEY_THEME_MODE, null)
            ?.let { raw -> runCatching { ThemeMode.valueOf(raw) }.getOrNull() }
            ?: ThemeMode.DARK,
        useDynamicColor = prefs.getBoolean(KEY_DYNAMIC_COLOR, false)
    )

    fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        prefs.edit()
            .putBoolean(KEY_AUTO_REFRESH, next.autoRefreshEnabled)
            .putInt(KEY_SYNC_INTERVAL, next.syncIntervalHours)
            .putBoolean(KEY_NOTIFY_TODAY, next.notifyDeliveringToday)
            .putBoolean(KEY_NOTIFY_DELAYS, next.notifyDelaysAndErrors)
            .putBoolean(KEY_NOTIFY_DELIVERED, next.notifyDelivered)
            .putString(KEY_DEFAULT_DEST, next.defaultDestination)
            .putInt(KEY_ALERT_HOUR, next.morningAlertHour)
            .putInt(KEY_ALERT_MINUTE, next.morningAlertMinute)
            .putBoolean(KEY_NOTIF_PROMPT_SHOWN, next.notificationPromptShown)
            .putString(KEY_THEME_MODE, next.themeMode.name)
            .putBoolean(KEY_DYNAMIC_COLOR, next.useDynamicColor)
            .apply()
        _settings.value = next
    }

    fun getApiKey(providerId: String): String? {
        val encoded = prefs.getString("$KEY_API_PREFIX$providerId", null) ?: return null
        return runCatching { decrypt(encoded) }.getOrNull()
    }

    fun setApiKey(providerId: String, value: String) {
        val editor = prefs.edit()
        if (value.isBlank()) {
            editor.remove("$KEY_API_PREFIX$providerId")
        } else {
            editor.putString("$KEY_API_PREFIX$providerId", encrypt(value.trim()))
        }
        editor.apply()
    }

    private fun secretKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        gen.init(
            KeyGenParameterSpec.Builder(
                KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(iv + ciphertext, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String {
        val blob = Base64.decode(encoded, Base64.NO_WRAP)
        val iv = blob.copyOfRange(0, 12)
        val ciphertext = blob.copyOfRange(12, blob.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEYSTORE_ALIAS = "trackmyparcel_byok_key"
        private const val KEY_AUTO_REFRESH = "auto_refresh_enabled"
        private const val KEY_SYNC_INTERVAL = "sync_interval_hours"
        private const val KEY_NOTIFY_TODAY = "notify_delivering_today"
        private const val KEY_NOTIFY_DELAYS = "notify_delays_errors"
        private const val KEY_NOTIFY_DELIVERED = "notify_delivered"
        private const val KEY_DEFAULT_DEST = "default_destination"
        private const val KEY_ALERT_HOUR = "morning_alert_hour"
        private const val KEY_ALERT_MINUTE = "morning_alert_minute"
        private const val KEY_NOTIF_PROMPT_SHOWN = "notif_prompt_shown"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_DYNAMIC_COLOR = "use_dynamic_color"
        private const val KEY_API_PREFIX = "byok_"
    }
}
