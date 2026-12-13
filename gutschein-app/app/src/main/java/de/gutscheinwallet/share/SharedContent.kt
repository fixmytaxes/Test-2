package de.gutscheinwallet.share

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.core.content.IntentCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Inhalt, der über „Teilen“ an die App geschickt wurde – z. B. ein Foto aus WhatsApp,
 * eine PDF aus einer E-Mail oder der Text eines Online-Gutscheins.
 */
data class SharedContent(
    /** Bild (bei PDFs: gerenderte erste Seite) als temporäre Datei im Foto-Ordner. */
    val image: File? = null,
    /** Mitgeschickter Text (Betreff + Text). */
    val text: String = "",
    val fromPdf: Boolean = false,
    /** Hinweis, falls etwas nicht übernommen werden konnte. */
    val problem: String? = null,
)

object ShareReader {

    fun isShare(intent: Intent?): Boolean = intent?.action == Intent.ACTION_SEND

    /** Liest den geteilten Inhalt sofort (die Leseberechtigung gilt nur kurz). */
    suspend fun read(context: Context, intent: Intent, photoDir: File): SharedContent? = withContext(Dispatchers.IO) {
        val text = listOfNotNull(
            intent.getStringExtra(Intent.EXTRA_SUBJECT),
            intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString(),
        ).map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString("\n")
        val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
        if (uri == null) {
            return@withContext if (text.isBlank()) null else SharedContent(text = text)
        }
        val type = (intent.type ?: context.contentResolver.getType(uri)).orEmpty()
        val isPdf = type == "application/pdf" || uri.toString().endsWith(".pdf", ignoreCase = true)
        if (isPdf) {
            val image = runCatching { renderFirstPdfPage(context, uri, photoDir) }.getOrNull()
            SharedContent(
                image = image,
                text = text,
                fromPdf = true,
                problem = if (image == null) "Die PDF konnte nicht geöffnet werden (evtl. passwortgeschützt)." else null,
            )
        } else {
            val image = copy(context, uri, newTemp(photoDir, "jpg"))
            SharedContent(
                image = image,
                text = text,
                problem = if (image == null) "Das geteilte Bild konnte nicht geladen werden." else null,
            )
        }
    }

    private fun newTemp(dir: File, ext: String) =
        File(dir, "capture_${System.currentTimeMillis()}_${(0..9999).random()}.$ext")

    private fun copy(context: Context, uri: Uri, target: File): File? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input -> target.outputStream().use { input.copyTo(it) } }
            ?: return null
        target.takeIf { it.length() > 0 }
    }.getOrNull()

    /** Erste Seite einer PDF als JPEG (ca. 2000 px breit, weißer Hintergrund). */
    private fun renderFirstPdfPage(context: Context, uri: Uri, dir: File): File? {
        val pdf = copy(context, uri, newTemp(dir, "pdf")) ?: return null
        try {
            ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                PdfRenderer(fd).use { renderer ->
                    if (renderer.pageCount == 0) return null
                    renderer.openPage(0).use { page ->
                        val scale = 2000f / max(page.width, page.height).coerceAtLeast(1)
                        val bitmap = Bitmap.createBitmap(
                            (page.width * scale).roundToInt().coerceAtLeast(1),
                            (page.height * scale).roundToInt().coerceAtLeast(1),
                            Bitmap.Config.ARGB_8888,
                        )
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        val out = newTemp(dir, "jpg")
                        out.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                        bitmap.recycle()
                        return out
                    }
                }
            }
        } finally {
            pdf.delete()
        }
    }
}
