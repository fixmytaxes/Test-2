package de.gutscheinwallet.scan

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File

/** Texterkennung (OCR) auf dem Gerät über ML Kit – ohne Upload, offline. */
object TextTools {

    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    /**
     * Erkennt den Text eines Fotos. Zeilen werden von oben nach unten zurückgegeben.
     * Null, wenn die Erkennung nicht verfügbar ist (z. B. Modell wird noch geladen).
     */
    suspend fun recognize(context: Context, file: File): String? = try {
        val image = withContext(Dispatchers.IO) { InputImage.fromFilePath(context, Uri.fromFile(file)) }
        val result = recognizer.process(image).await()
        result.textBlocks
            .flatMap { it.lines }
            .sortedWith(compareBy({ it.boundingBox?.top ?: 0 }, { it.boundingBox?.left ?: 0 }))
            .joinToString("\n") { it.text }
            .takeIf { it.isNotBlank() }
    } catch (e: Exception) {
        null
    }
}
