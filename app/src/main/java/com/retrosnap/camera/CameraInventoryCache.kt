package com.retrosnap.camera

import android.content.SharedPreferences
import com.retrosnap.model.CameraInventory
import com.retrosnap.model.LensFacing
import com.retrosnap.model.LensOption
import org.json.JSONArray
import org.json.JSONObject

/**
 * Small JSON cache of the last camera inventory. It lets the first frame show
 * the real lens chips immediately while CameraManager discovery refreshes in
 * the background. Camera IDs are stable for a boot/user session; a changed
 * inventory replaces the cache on the next discovery.
 */
internal object CameraInventoryCache {
    private const val KEY = "camera_inventory_cache_v1"

    fun load(prefs: SharedPreferences): CameraInventory? = runCatching {
        val raw = prefs.getString(KEY, null) ?: return null
        val root = JSONObject(raw)
        if (root.optInt("version", 0) != 1) return null
        val inventory = CameraInventory(
            back = readLenses(root.optJSONArray("back")),
            front = readLenses(root.optJSONArray("front"))
        )
        if (inventory.isEmpty()) null else inventory
    }.getOrNull()

    fun save(prefs: SharedPreferences, inventory: CameraInventory) {
        if (inventory.isEmpty()) return
        runCatching {
            val root = JSONObject()
                .put("version", 1)
                .put("back", writeLenses(inventory.back))
                .put("front", writeLenses(inventory.front))
            prefs.edit().putString(KEY, root.toString()).apply()
        }
    }

    private fun writeLenses(lenses: List<LensOption>): JSONArray {
        val array = JSONArray()
        lenses.forEach { lens ->
            array.put(
                JSONObject()
                    .put("key", lens.key)
                    .put("facing", lens.facing.name)
                    .put("openCameraId", lens.openCameraId)
                    .put("physicalCameraId", lens.physicalCameraId ?: JSONObject.NULL)
                    .put("focalLengthMm", lens.focalLengthMm.toDouble())
                    .put("focalLength35mm", lens.focalLength35mm)
                    .put("zoomFactor", lens.zoomFactor.toDouble())
                    .put("zoomLabel", lens.zoomLabel)
                    .put("sensorOrientation", lens.sensorOrientation)
                    .put("flashAvailable", lens.flashAvailable)
                    .put("isPhysical", lens.isPhysical)
                    .put("isDefault", lens.isDefault)
            )
        }
        return array
    }

    private fun readLenses(array: JSONArray?): List<LensOption> {
        if (array == null) return emptyList()
        val result = ArrayList<LensOption>(array.length())
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val facing = runCatching {
                LensFacing.valueOf(o.optString("facing"))
            }.getOrNull() ?: continue
            val key = o.optString("key")
            val openId = o.optString("openCameraId")
            if (key.isBlank() || openId.isBlank()) continue
            result += LensOption(
                key = key,
                facing = facing,
                openCameraId = openId,
                physicalCameraId = o.optString("physicalCameraId")
                    .takeIf { it.isNotBlank() && it != "null" },
                focalLengthMm = o.optDouble("focalLengthMm", 0.0).toFloat(),
                focalLength35mm = o.optInt("focalLength35mm", 0),
                zoomFactor = o.optDouble("zoomFactor", 1.0).toFloat(),
                zoomLabel = o.optString("zoomLabel", "1x"),
                sensorOrientation = o.optInt("sensorOrientation", 0),
                flashAvailable = o.optBoolean("flashAvailable", false),
                isPhysical = o.optBoolean("isPhysical", false),
                isDefault = o.optBoolean("isDefault", false)
            )
        }
        return result
    }
}
