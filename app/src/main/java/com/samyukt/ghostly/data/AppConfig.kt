package com.samyukt.ghostly.data

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SupportedApp(
    val packageName: String,
    val displayName: String,
    val shortName: String,
    val monogram: String,
    val brandColorHex: Long,
    val defaultEnabled: Boolean = true
)

object SupportedApps {
    val ALL: List<SupportedApp> = listOf(
        SupportedApp("com.whatsapp", "WhatsApp", "WA", "W", 0xFF25D366, true),
        SupportedApp("com.whatsapp.w4b", "WhatsApp Business", "WA Biz", "B", 0xFF128C7E, true),
        SupportedApp("com.instagram.android", "Instagram", "IG", "I", 0xFFE4405F, true),
        SupportedApp("com.snapchat.android", "Snapchat", "Snap", "S", 0xFFFFFC00, true),
        SupportedApp("com.google.android.gm", "Gmail", "Mail", "M", 0xFFEA4335, true),
        SupportedApp("org.telegram.messenger", "Telegram", "TG", "T", 0xFF26A5E4, true),
        SupportedApp("com.linkedin.android", "LinkedIn", "IN", "in", 0xFF0A66C2, false),
        SupportedApp("com.google.android.apps.messaging", "Messages (SMS)", "SMS", "💬", 0xFF34D399, true),
    )

    fun byPackage(pkg: String): SupportedApp? = ALL.find { it.packageName == pkg }

    fun displayNameFor(pkg: String): String =
        byPackage(pkg)?.displayName ?: pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }

    fun shortNameFor(pkg: String): String =
        byPackage(pkg)?.shortName ?: displayNameFor(pkg).take(4)

    fun colorFor(pkg: String): Int =
        (byPackage(pkg)?.brandColorHex ?: 0xFF8B5CF6).toInt()

    fun isInstalled(context: Context, packageName: String): Boolean {
        return try {
            val info = context.packageManager.getApplicationInfo(packageName, 0)
            info.enabled
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    fun installedApps(context: Context): List<SupportedApp> =
        ALL.filter { isInstalled(context, it.packageName) }

    fun notInstalledApps(context: Context): List<SupportedApp> =
        ALL.filterNot { isInstalled(context, it.packageName) }

    private val iconCache = mutableMapOf<String, Bitmap>()

    /**
     * Loads the real installed launcher icon for [packageName] as a [Bitmap],
     * scaled to [sizePx] x [sizePx]. Returns null if the app is not installed.
     */
    fun loadAppIconBitmap(context: Context, packageName: String, sizePx: Int = 128): Bitmap? {
        val cacheKey = "$packageName@$sizePx"
        iconCache[cacheKey]?.let { if (!it.isRecycled) return it }
        return try {
            val drawable = context.packageManager.getApplicationIcon(packageName)
            val bitmap = drawableToBitmap(drawable, sizePx)
            iconCache[cacheKey] = bitmap
            bitmap
        } catch (_: Exception) {
            null
        }
    }

    private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            val src = drawable.bitmap
            return if (src.width == sizePx && src.height == sizePx) {
                src
            } else {
                Bitmap.createScaledBitmap(src, sizePx, sizePx, true)
            }
        }
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(canvas)
        return bitmap
    }
}

data class GhostSettings(
    val onboardingDone: Boolean = false,
    val bubbleEnabled: Boolean = false,
    val bubbleSizeDp: Int = 56,
    val idleOpacity: Float = 0.65f,
    val hapticsEnabled: Boolean = true,
    val snapToEdge: Boolean = true,
    val apiKey: String = "",
    val enabledPackages: Set<String> = SupportedApps.ALL.filter { it.defaultEnabled }.map { it.packageName }.toSet()
)

class GhostPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("ghostly_prefs", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<GhostSettings> = _settings.asStateFlow()

    private fun load(): GhostSettings {
        val defaultPkgs = SupportedApps.ALL.filter { it.defaultEnabled }.map { it.packageName }.toSet()
        return GhostSettings(
            onboardingDone = prefs.getBoolean(KEY_ONBOARDING_DONE, false),
            bubbleEnabled = prefs.getBoolean(KEY_BUBBLE_ENABLED, false),
            bubbleSizeDp = prefs.getInt(KEY_BUBBLE_SIZE, 56).coerceIn(44, 72),
            idleOpacity = prefs.getFloat(KEY_IDLE_OPACITY, 0.65f).coerceIn(0.25f, 1.0f),
            hapticsEnabled = prefs.getBoolean(KEY_HAPTICS, true),
            snapToEdge = prefs.getBoolean(KEY_SNAP_EDGE, true),
            apiKey = prefs.getString(KEY_API_KEY, "") ?: "",
            enabledPackages = prefs.getStringSet(KEY_ENABLED_PKGS, defaultPkgs)?.toSet() ?: defaultPkgs
        )
    }

    fun update(transform: (GhostSettings) -> GhostSettings) {
        val next = transform(_settings.value)
        prefs.edit()
            .putBoolean(KEY_ONBOARDING_DONE, next.onboardingDone)
            .putBoolean(KEY_BUBBLE_ENABLED, next.bubbleEnabled)
            .putInt(KEY_BUBBLE_SIZE, next.bubbleSizeDp)
            .putFloat(KEY_IDLE_OPACITY, next.idleOpacity)
            .putBoolean(KEY_HAPTICS, next.hapticsEnabled)
            .putBoolean(KEY_SNAP_EDGE, next.snapToEdge)
            .putString(KEY_API_KEY, next.apiKey)
            .putStringSet(KEY_ENABLED_PKGS, next.enabledPackages)
            .apply()
        _settings.value = next
    }

    fun isPackageEnabled(pkg: String): Boolean = _settings.value.enabledPackages.contains(pkg)

    fun togglePackage(pkg: String, enabled: Boolean) {
        update { current ->
            val updated = current.enabledPackages.toMutableSet()
            if (enabled) updated.add(pkg) else updated.remove(pkg)
            current.copy(enabledPackages = updated)
        }
    }

    companion object {
        private const val KEY_ONBOARDING_DONE = "onboarding_done"
        private const val KEY_BUBBLE_ENABLED = "bubble_enabled"
        private const val KEY_BUBBLE_SIZE = "bubble_size_dp"
        private const val KEY_IDLE_OPACITY = "idle_opacity"
        private const val KEY_HAPTICS = "haptics_enabled"
        private const val KEY_SNAP_EDGE = "snap_to_edge"
        private const val KEY_API_KEY = "gemini_api_key"
        private const val KEY_ENABLED_PKGS = "enabled_packages"

        @Volatile
        private var instance: GhostPreferences? = null

        fun get(context: Context): GhostPreferences =
            instance ?: synchronized(this) {
                instance ?: GhostPreferences(context).also { instance = it }
            }
    }
}
