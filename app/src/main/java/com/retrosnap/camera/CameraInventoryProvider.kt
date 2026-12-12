package com.retrosnap.camera

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.util.Log
import com.retrosnap.model.CameraInventory
import com.retrosnap.model.FilterCatalog
import com.retrosnap.model.LensFacing
import com.retrosnap.model.LensOption
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Hardware inventory built directly from CameraManager.
 *
 * The important trick here is that a logical multi-camera can advertise a single
 * 35 mm equivalent while hiding 3-5 real optical modules behind
 * CameraCharacteristics.getPhysicalCameraIds(). We inspect each physical sensor
 * separately and derive its true horizontal field of view from
 * SENSOR_INFO_PHYSICAL_SIZE + LENS_INFO_AVAILABLE_FOCAL_LENGTHS. The result is a
 * dynamic set of real 0.5x/1x/3x buttons, not an arbitrary digital zoom slider.
 */
class CameraInventoryProvider(private val context: Context) {

    private val cameraManager = context.getSystemService(CameraManager::class.java)

    private data class Candidate(
        val lens: LensOption,
        val topLevel: Boolean
    )

    fun discover(): CameraInventory {
        val ids = try {
            cameraManager.cameraIdList
        } catch (e: Exception) {
            Log.w(TAG, "Cannot list cameras", e)
            emptyArray()
        }

        val allIds = ids.toSet()
        val back = mutableListOf<Candidate>()
        val front = mutableListOf<Candidate>()
        val seenPhysicalIds = mutableSetOf<String>()

        for (id in ids) {
            val chars = characteristicsOrNull(id) ?: continue
            val facing = facingOf(chars) ?: continue
            val target = if (facing == LensFacing.BACK) back else front

            val base = createLens(
                openId = id,
                physicalId = null,
                characteristics = chars,
                facing = facing,
                isPhysical = false,
                zoomFactor = 1f
            )
            if (base != null) target += Candidate(base, topLevel = true)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val physicalIds = try {
                    chars.physicalCameraIds
                } catch (e: Exception) {
                    emptySet()
                }

                for (physicalId in physicalIds) {
                    if (physicalId == id) continue
                    // A physical sensor can appear more than once through different
                    // logical devices. Inspect it only once.
                    if (!seenPhysicalIds.add(physicalId)) continue

                    val physicalChars = characteristicsOrNull(physicalId) ?: continue
                    val physicalFacing = facingOf(physicalChars) ?: facing
                    if (physicalFacing != facing) continue

                    // Some OEMs let us open a physical ID directly; if so, prefer
                    // this because it avoids logical-stream reconfiguration quirks.
                    val canOpenDirectly = allIds.contains(physicalId)
                    // The flash LED is controlled by the camera that owns the
                    // session. A physical ultra-wide often reports flash=false,
                    // even though the logical camera (and the phone's LED) can
                    // still use it. Use the logical flash capability when the
                    // session is opened through the parent camera.
                    val parentFlash = characteristicsHasFlash(chars)
                    val physicalFlash = characteristicsHasFlash(physicalChars)
                    val sessionFlash = if (canOpenDirectly) {
                        physicalFlash
                    } else {
                        // Session is opened through the logical camera, so its
                        // flash capability is the one the controller will use.
                        parentFlash
                    }
                    val physical = createLens(
                        openId = if (canOpenDirectly) physicalId else id,
                        physicalId = if (canOpenDirectly) null else physicalId,
                        characteristics = physicalChars,
                        facing = facing,
                        isPhysical = true,
                        zoomFactor = 1f,
                        flashAvailableOverride = sessionFlash
                    )
                    if (physical != null) target += Candidate(physical, topLevel = false)
                }
            }
        }

        return CameraInventory(
            back = finalizeLenses(back),
            front = finalizeLenses(front)
        )
    }

    private fun finalizeLenses(candidates: List<Candidate>): List<LensOption> {
        if (candidates.isEmpty()) return emptyList()

        // Use the logical camera closest to the classic 26 mm wide lens as the
        // reference for the "1x" label. If the device does not expose focal
        // metadata, the first top-level camera becomes the reference.
        val reference = candidates
            .filter { it.topLevel }
            .minByOrNull { abs(it.lens.focalLength35mm - REFERENCE_MM) }
            ?: candidates.minByOrNull { abs(it.lens.focalLength35mm - REFERENCE_MM) }
            ?: return emptyList()

        val referenceFocal = reference.lens.focalLength35mm.toFloat().coerceAtLeast(1f)

        val withZoom = candidates.map { candidate ->
            val ratio = (candidate.lens.focalLength35mm / referenceFocal)
                .coerceIn(0.35f, 10f)
            candidate.copy(
                lens = candidate.lens.copy(
                    zoomFactor = ratio,
                    zoomLabel = FilterCatalog.formatZoom(ratio)
                )
            )
        }.filter { it.lens.zoomFactor in 0.35f..10f }

        // Prefer top-level logical cameras when two modules resolve to the same
        // field of view; physical duplicates are usually the same main sensor.
        val ordered = withZoom.sortedWith(
            compareByDescending<Candidate> { it.topLevel }
                .thenBy { abs(it.lens.zoomFactor - 1f) }
                .thenBy { it.lens.zoomFactor }
        )

        val selected = mutableListOf<Candidate>()
        for (candidate in ordered) {
            val duplicate = selected.any {
                abs(it.lens.zoomFactor - candidate.lens.zoomFactor) < DUPLICATE_ZOOM_EPSILON
            }
            if (!duplicate) selected += candidate
        }

        val defaultCandidate = selected
            .filter { it.topLevel }
            .minByOrNull { abs(it.lens.zoomFactor - 1f) }
            ?: selected.minByOrNull { abs(it.lens.zoomFactor - 1f) }

        return selected
            .sortedBy { it.lens.zoomFactor }
            .map { candidate ->
                candidate.lens.copy(
                    isDefault = candidate === defaultCandidate,
                    key = buildString {
                        append(candidate.lens.openCameraId)
                        candidate.lens.physicalCameraId?.let { append(':').append(it) }
                        append(':').append(candidate.lens.focalLength35mm)
                    }
                )
            }
    }

    private fun createLens(
        openId: String,
        physicalId: String?,
        characteristics: CameraCharacteristics,
        facing: LensFacing,
        isPhysical: Boolean,
        zoomFactor: Float,
        flashAvailableOverride: Boolean? = null
    ): LensOption? {
        val focus = characteristics.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
            ?.filter { it.isFinite() && it > 0f }
            ?.minOrNull()
        val sensor = characteristics.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)

        val focalMm: Float
        val focal35: Int
        if (focus != null && sensor != null && sensor.width > 0f && sensor.height > 0f) {
            val diagonal = hypot(sensor.width.toDouble(), sensor.height.toDouble())
            val cropFactor = 43.266615 / diagonal
            val equiv = focus * cropFactor
            if (equiv.isFinite() && equiv in 4.0..500.0) {
                focalMm = focus
                focal35 = equiv.roundToInt()
            } else {
                focalMm = focus
                focal35 = if (facing == LensFacing.BACK) REFERENCE_MM else 24
            }
        } else {
            focalMm = 0f
            focal35 = if (facing == LensFacing.BACK) REFERENCE_MM else 24
        }

        val flash = flashAvailableOverride ?: characteristicsHasFlash(characteristics)
        val sensorOrientation =
            characteristics.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90

        val key = buildString {
            append(openId)
            physicalId?.let { append(':').append(it) }
            append(':').append(focal35)
        }

        return LensOption(
            key = key,
            facing = facing,
            openCameraId = openId,
            physicalCameraId = physicalId,
            focalLengthMm = focalMm,
            focalLength35mm = focal35,
            zoomFactor = zoomFactor,
            zoomLabel = FilterCatalog.formatZoom(zoomFactor),
            sensorOrientation = sensorOrientation,
            flashAvailable = flash,
            isPhysical = isPhysical
        )
    }

    private fun characteristicsHasFlash(characteristics: CameraCharacteristics): Boolean =
        characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true

    private fun facingOf(characteristics: CameraCharacteristics): LensFacing? =
        when (characteristics.get(CameraCharacteristics.LENS_FACING)) {
            CameraCharacteristics.LENS_FACING_BACK -> LensFacing.BACK
            CameraCharacteristics.LENS_FACING_FRONT -> LensFacing.FRONT
            else -> null
        }

    private fun characteristicsOrNull(id: String): CameraCharacteristics? = try {
        cameraManager.getCameraCharacteristics(id)
    } catch (e: Exception) {
        Log.w(TAG, "Cannot read characteristics for camera $id", e)
        null
    }

    companion object {
        private const val TAG = "CameraInventory"
        private const val REFERENCE_MM = 26
        private const val DUPLICATE_ZOOM_EPSILON = 0.12f
    }
}
