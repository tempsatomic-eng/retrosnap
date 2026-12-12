package com.retrosnap.update

import android.content.Context
import com.retrosnap.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(
    val version: String,
    val releaseUrl: String,
    val apkUrl: String?,
    val notes: String
)

/**
 * Reads the latest public GitHub Release. It never installs anything: the
 * dialog opens the release page (or the APK asset) in the browser.
 */
object UpdateChecker {
    const val REPO = "tempsatomic-eng/retrosnap"
    private const val API_URL = "https://api.github.com/repos/$REPO/releases/latest"
    private const val PREFS = "retro_snap_prefs"
    private const val KEY_LAST_CHECK = "update_last_check_ms"
    private const val KEY_DISMISSED = "update_dismissed_version"
    private const val CHECK_INTERVAL_MS = 12L * 60L * 60L * 1000L

    suspend fun checkIfDue(context: Context): UpdateInfo? = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val last = prefs.getLong(KEY_LAST_CHECK, 0L)
        if (now - last in 0 until CHECK_INTERVAL_MS) return@withContext null

        val current = BuildConfig.VERSION_NAME
        val json = try {
            fetchLatest()
        } catch (_: Exception) {
            // Do not hammer the API on a temporary network failure.
            prefs.edit().putLong(KEY_LAST_CHECK, now).apply()
            return@withContext null
        }
        prefs.edit().putLong(KEY_LAST_CHECK, now).apply()

        if (json.optBoolean("draft", false) || json.optBoolean("prerelease", false)) {
            return@withContext null
        }
        val tag = json.optString("tag_name").removePrefix("v").removePrefix("V")
        if (tag.isBlank() || !isNewer(tag, current)) return@withContext null
        if (prefs.getString(KEY_DISMISSED, null) == tag) return@withContext null

        val assets = json.optJSONArray("assets")
        var apkUrl: String? = null
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                if (asset.optString("name").endsWith(".apk", ignoreCase = true)) {
                    apkUrl = asset.optString("browser_download_url").takeIf { it.isNotBlank() }
                    break
                }
            }
        }
        UpdateInfo(
            version = tag,
            releaseUrl = json.optString("html_url")
                .ifBlank { "https://github.com/$REPO/releases/latest" },
            apkUrl = apkUrl,
            notes = json.optString("body").trim()
        )
    }

    fun dismiss(context: Context, version: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DISMISSED, version)
            .apply()
    }

    private fun fetchLatest(): JSONObject {
        val connection = URL(API_URL).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 6_000
            connection.readTimeout = 6_000
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            connection.setRequestProperty("User-Agent", "RetroSnap-Updater")
            if (connection.responseCode != 200) error("GitHub HTTP ${connection.responseCode}")
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            return JSONObject(body)
        } finally {
            connection.disconnect()
        }
    }

    private fun isNewer(candidate: String, current: String): Boolean {
        val a = candidate.split('.').mapNotNull { it.toIntOrNull() }
        val b = current.split('.').mapNotNull { it.toIntOrNull() }
        if (a.isEmpty() || b.isEmpty()) return candidate != current
        for (i in 0 until maxOf(a.size, b.size)) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (av != bv) return av > bv
        }
        return false
    }
}
