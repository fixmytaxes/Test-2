package de.gutscheinwallet.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import de.gutscheinwallet.ui.crop.CropRect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/** Verwaltet die Gutscheinfotos im privaten App-Speicher (files/photos). */
class PhotoStorage(private val context: Context) {

    val dir: File = File(context.filesDir, "photos").apply { mkdirs() }

    fun file(name: String): File = File(dir, name)

    fun exists(name: String?): Boolean = name != null && file(name).exists()

    /** Leere Datei, in die die Kamera-App das Foto schreibt, samt content://-Uri. */
    fun newCaptureTarget(): Pair<File, Uri> {
        val file = newTemp()
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return file to uri
    }

    private fun newTemp() = File(dir, "capture_${System.currentTimeMillis()}_${(0..9999).random()}.jpg")

    /** Kopiert ein Bild (z. B. aus der Galerie) in eine temporäre Datei. */
    suspend fun copyToTemp(uri: Uri): File? = withContext(Dispatchers.IO) {
        val target = newTemp()
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { input.copyTo(it) }
            } ?: return@withContext null
            target
        }.getOrNull()
    }

    /** Kopie eines gespeicherten Fotos als temporäre Datei (zum erneuten Zuschneiden). */
    suspend fun copyStoredToTemp(name: String): File? = withContext(Dispatchers.IO) {
        val source = file(name).takeIf { it.exists() } ?: return@withContext null
        newTemp().also { source.copyTo(it, overwrite = true) }
    }

    /** Kleine, richtig gedrehte Vorschau für den Zuschneide-Bildschirm. */
    suspend fun loadPreview(file: File, quarterTurns: Int, maxSide: Int = 1600): Bitmap? = withContext(Dispatchers.IO) {
        runCatching { decodeOriented(file, quarterTurns, targetSide = maxSide, crop = null) }.getOrNull()
    }

    /**
     * Legt ein Foto dauerhaft ab: dreht es gemäß EXIF (plus [quarterTurns] × 90°), schneidet optional
     * auf [crop] zu und verkleinert auf höchstens [maxSide] Pixel. Die temporäre Datei wird gelöscht.
     * Rückgabe: Dateiname.
     */
    suspend fun persist(temp: File, crop: CropRect? = null, quarterTurns: Int = 0, maxSide: Int = 2400): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val bitmap = decodeOriented(temp, quarterTurns, maxSide, crop?.takeUnless { it.isFull })
                    ?: return@withContext null
                val name = "photo_${UUID.randomUUID()}.jpg"
                file(name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                bitmap.recycle()
                temp.delete()
                name
            }.getOrNull()
        }

    /**
     * Dekodiert so groß wie nötig, damit der (zugeschnittene) Ausschnitt etwa [targetSide] Pixel
     * an der langen Seite behält, dreht und schneidet zu.
     */
    private fun decodeOriented(file: File, quarterTurns: Int, targetSide: Int, crop: CropRect?): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val cropFactor = crop?.let { max(it.width, it.height) } ?: 1f
        val neededSide = max(bounds.outWidth, bounds.outHeight) * cropFactor
        var sample = 1
        while (neededSide / (sample * 2) >= targetSide) sample *= 2
        val decoded = BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return null

        val exifRotation = when (ExifInterface(file.absolutePath).getAttributeInt(
            ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL,
        )) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
        val rotation = ((exifRotation + quarterTurns * 90) % 360 + 360) % 360
        val rotated = if (rotation != 0) {
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, Matrix().apply { postRotate(rotation.toFloat()) }, true)
                .also { if (it !== decoded) decoded.recycle() }
        } else decoded

        val cropped = if (crop != null) {
            val x = (crop.left * rotated.width).roundToInt().coerceIn(0, rotated.width - 1)
            val y = (crop.top * rotated.height).roundToInt().coerceIn(0, rotated.height - 1)
            val w = (crop.width * rotated.width).roundToInt().coerceIn(1, rotated.width - x)
            val h = (crop.height * rotated.height).roundToInt().coerceIn(1, rotated.height - y)
            Bitmap.createBitmap(rotated, x, y, w, h).also { if (it !== rotated) rotated.recycle() }
        } else rotated

        val scale = minOf(1f, targetSide.toFloat() / max(cropped.width, cropped.height))
        if (scale >= 1f) return cropped
        return Bitmap.createScaledBitmap(
            cropped, (cropped.width * scale).roundToInt().coerceAtLeast(1), (cropped.height * scale).roundToInt().coerceAtLeast(1), true,
        ).also { if (it !== cropped) cropped.recycle() }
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
