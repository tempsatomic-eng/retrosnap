package com.retrosnap.photo

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import com.retrosnap.model.CaptureMode
import com.retrosnap.model.CaptureRecipe
import com.retrosnap.model.LensOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

data class PhotoExifData(
    val capturedAtMillis: Long,
    val lens: LensOption,
    val recipe: CaptureRecipe,
    val width: Int,
    val height: Int
)

/**
 * Writes the final JPEG into Pictures/RetroSnap through MediaStore and then
 * injects the EXIF block. Everything stays local: no cloud, no analytics, no
 * network permission.
 */
object PhotoSaver {

    private const val TAG = "PhotoSaver"

    suspend fun save(
        context: Context,
        bitmap: android.graphics.Bitmap,
        exifData: PhotoExifData,
        latitude: Double?,
        longitude: Double?
    ): Uri = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val timestamp = exifData.capturedAtMillis
        val displayName = PhotoNaming.displayName(
            exifData.recipe.mode,
            timestamp,
            exifData.recipe.presetName
        )

        val temp = File.createTempFile("retro_export_", ".jpg", context.cacheDir)
        var pendingUri: Uri? = null
        try {
            FileOutputStream(temp).use { stream ->
                if (!bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 94, stream)) {
                    error("JPEG encoder failed")
                }
                stream.flush()
            }
            writeExif(temp, exifData, latitude, longitude)

            val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                saveScoped(resolver, temp, displayName, exifData, timestamp)
            } else {
                saveLegacy(context, resolver, temp, displayName, exifData, timestamp)
            }
            pendingUri = uri
            uri
        } catch (e: Exception) {
            Log.e(TAG, "Saving photo failed", e)
            pendingUri?.let {
                try {
                    resolver.delete(it, null, null)
                } catch (_: Exception) {
                }
            }
            throw e
        } finally {
            temp.delete()
        }
    }

    private fun saveScoped(
        resolver: android.content.ContentResolver,
        temp: File,
        displayName: String,
        exifData: PhotoExifData,
        timestamp: Long
    ): Uri {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(
                MediaStore.Images.Media.RELATIVE_PATH,
                "${Environment.DIRECTORY_PICTURES}/RetroSnap"
            )
            put(MediaStore.Images.Media.DATE_TAKEN, timestamp)
            put(MediaStore.Images.Media.DATE_ADDED, timestamp / 1000L)
            put(MediaStore.Images.Media.WIDTH, exifData.width)
            put(MediaStore.Images.Media.HEIGHT, exifData.height)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("MediaStore insert failed")
        try {
            resolver.openOutputStream(uri)?.use { output ->
                temp.inputStream().use { it.copyTo(output) }
            } ?: error("MediaStore output stream is null")
            val completed = ContentValues().apply {
                put(MediaStore.Images.Media.IS_PENDING, 0)
            }
            resolver.update(uri, completed, null, null)
            return uri
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }

    private fun saveLegacy(
        context: Context,
        resolver: android.content.ContentResolver,
        temp: File,
        displayName: String,
        exifData: PhotoExifData,
        timestamp: Long
    ): Uri {
        @Suppress("DEPRECATION")
        val pictures = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        val folder = File(pictures, "RetroSnap")
        if (!folder.exists() && !folder.mkdirs()) error("Cannot create RetroSnap folder")
        val destination = File(folder, displayName)
        temp.copyTo(destination, overwrite = false)
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            @Suppress("DEPRECATION")
            put(MediaStore.Images.Media.DATA, destination.absolutePath)
            put(MediaStore.Images.Media.DATE_TAKEN, timestamp)
            put(MediaStore.Images.Media.DATE_ADDED, timestamp / 1000L)
            put(MediaStore.Images.Media.WIDTH, exifData.width)
            put(MediaStore.Images.Media.HEIGHT, exifData.height)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        MediaScannerConnection.scanFile(
            context,
            arrayOf(destination.absolutePath),
            arrayOf("image/jpeg"),
            null
        )
        if (uri != null) return uri
        @Suppress("DEPRECATION")
        return Uri.fromFile(destination)
    }

    private fun writeExif(
        file: File,
        data: PhotoExifData,
        latitude: Double?,
        longitude: Double?
    ) {
        val exif = ExifInterface(file.absolutePath)
        val date = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US)
            .format(Date(data.capturedAtMillis))
        val gpsDate = SimpleDateFormat("yyyy:MM:dd", Locale.US)
            .format(Date(data.capturedAtMillis))

        exif.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
        exif.setAttribute(ExifInterface.TAG_DATETIME, date)
        exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, date)
        exif.setAttribute(ExifInterface.TAG_DATETIME_DIGITIZED, date)
        exif.setAttribute(ExifInterface.TAG_MAKE, "RetroSnap")
        exif.setAttribute(ExifInterface.TAG_MODEL, Build.MODEL)
        exif.setAttribute(ExifInterface.TAG_SOFTWARE, "RetroSnap 1.1")
        val description = when (data.recipe.mode) {
            CaptureMode.LARGE_FORMAT ->
                "RetroSnap Large Format ${data.recipe.plateFormat.label}"
            CaptureMode.TLR_FILM ->
                "RetroSnap TLR ${data.recipe.tlrFormat.label}"
            else -> "RetroSnap / ${data.recipe.presetName}"
        }
        exif.setAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION, description)
        if (data.recipe.mode == CaptureMode.LARGE_FORMAT) {
            exif.setAttribute(
                ExifInterface.TAG_USER_COMMENT,
                "plate=${data.recipe.plateFormat.label};preset=${data.recipe.presetName}"
                    .replace(Regex("[^A-Za-z0-9_=;/ .-]+"), "_")
            )
        } else if (data.recipe.mode == CaptureMode.TLR_FILM) {
            exif.setAttribute(
                ExifInterface.TAG_USER_COMMENT,
                "tlr=${data.recipe.tlrFormat.label};preset=${data.recipe.presetName}"
                    .replace(Regex("[^A-Za-z0-9_=;/ .-]+"), "_")
            )
        }
        if (data.lens.focalLengthMm > 0f) {
            exif.setAttribute(
                ExifInterface.TAG_FOCAL_LENGTH,
                rational(data.lens.focalLengthMm.toDouble(), 1000)
            )
        }
        exif.setAttribute(
            "FocalLengthIn35mmFilm",
            data.recipe.focalLength35mm.toString()
        )
        exif.setAttribute(ExifInterface.TAG_PIXEL_X_DIMENSION, data.width.toString())
        exif.setAttribute(ExifInterface.TAG_PIXEL_Y_DIMENSION, data.height.toString())
        exif.setAttribute(ExifInterface.TAG_COLOR_SPACE, "1")

        if (latitude != null && longitude != null) {
            exif.setAttribute(
                ExifInterface.TAG_GPS_LATITUDE_REF,
                if (latitude >= 0) "N" else "S"
            )
            exif.setAttribute(
                ExifInterface.TAG_GPS_LONGITUDE_REF,
                if (longitude >= 0) "E" else "W"
            )
            exif.setAttribute(
                ExifInterface.TAG_GPS_LATITUDE,
                decimalToDms(abs(latitude))
            )
            exif.setAttribute(
                ExifInterface.TAG_GPS_LONGITUDE,
                decimalToDms(abs(longitude))
            )
            exif.setAttribute(ExifInterface.TAG_GPS_DATESTAMP, gpsDate)
            val gpsTime = SimpleDateFormat("HH:mm:ss", Locale.US)
                .format(Date(data.capturedAtMillis))
            exif.setAttribute(ExifInterface.TAG_GPS_TIMESTAMP, gpsTime)
        }

        exif.saveAttributes()
    }

    private fun rational(value: Double, denominator: Int): String {
        val numerator = (value * denominator).roundToInt()
        return "$numerator/$denominator"
    }

    private fun decimalToDms(value: Double): String {
        val degrees = value.toInt()
        val minutesFloat = (value - degrees) * 60.0
        val minutes = minutesFloat.toInt()
        val seconds = (minutesFloat - minutes) * 60.0
        val secondsRational = (seconds * 1000).roundToInt()
        return "$degrees/1,$minutes/1,$secondsRational/1000"
    }
}
