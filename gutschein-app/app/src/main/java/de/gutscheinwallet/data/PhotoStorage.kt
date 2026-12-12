package de.gutscheinwallet.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.max

/** Verwaltet die Gutscheinfotos im privaten App-Speicher (files/photos). */
class PhotoStorage(private val context: Context) {

    val dir: File = File(context.filesDir, "photos").apply { mkdirs() }

    fun file(name: String): File = File(dir, name)

    fun exists(name: String?): Boolean = name != null && file(name).exists()

    /** Leere Datei, in die die Kamera-App das Foto schreibt, samt content://-Uri. */
    fun newCaptureTarget(): Pair<File, Uri> {
        val file = File(dir, "capture_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return file to uri
    }

    /** Kopiert ein Bild (z. B. aus der Galerie) in eine temporäre Datei. */
    suspend fun copyToTemp(uri: Uri): File? = withContext(Dispatchers.IO) {
        val target = File(dir, "capture_${System.currentTimeMillis()}.jpg")
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { input.copyTo(it) }
            } ?: return@withContext null
            target
        }.getOrNull()
    }

    /**
     * Verkleinert ein aufgenommenes Foto auf eine handliche Größe, dreht es gemäß EXIF richtig herum
     * und legt es dauerhaft ab. Die temporäre Datei wird gelöscht. Rückgabe: Dateiname.
     */
    suspend fun persist(temp: File, maxSide: Int = 2400): String? = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(temp.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
            val decoded = BitmapFactory.decodeFile(
                temp.absolutePath,
                BitmapFactory.Options().apply { inSampleSize = sample },
            ) ?: return@withContext null

            val rotation = when (ExifInterface(temp.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL,
            )) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
            val scale = minOf(1f, maxSide.toFloat() / max(decoded.width, decoded.height))
            val matrix = Matrix().apply {
                if (scale < 1f) postScale(scale, scale)
                if (rotation != 0f) postRotate(rotation)
            }
            val output = if (scale < 1f || rotation != 0f) {
                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            } else decoded

            val name = "photo_${UUID.randomUUID()}.jpg"
            file(name).outputStream().use { output.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            if (output !== decoded) output.recycle()
            decoded.recycle()
            temp.delete()
            name
        }.getOrNull()
    }

    fun delete(name: String?) {
        if (name.isNullOrBlank()) return
        file(name).delete()
    }

    /** Entfernt liegen gebliebene temporäre Aufnahmen. */
    fun cleanupTemp() {
        dir.listFiles { f -> f.name.startsWith("capture_") }?.forEach { it.delete() }
    }
}
