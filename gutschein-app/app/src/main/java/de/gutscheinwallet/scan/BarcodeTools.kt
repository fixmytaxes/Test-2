package de.gutscheinwallet.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import de.gutscheinwallet.data.CodeFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File

data class ScannedCode(val value: String, val format: CodeFormat)

sealed interface ScanResult {
    data class Found(val codes: List<ScannedCode>) : ScanResult
    data object NothingFound : ScanResult
    data class Failed(val message: String) : ScanResult
}

object BarcodeTools {

    private val scanner by lazy {
        BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS).build(),
        )
    }

    /** Sucht QR- und Strichcodes in einem Foto. */
    suspend fun scanImage(context: Context, file: File): ScanResult = try {
        val image = withContext(Dispatchers.IO) { InputImage.fromFilePath(context, Uri.fromFile(file)) }
        val codes = scanner.process(image).await().mapNotNull { it.toScannedCode() }.distinct()
        if (codes.isEmpty()) ScanResult.NothingFound else ScanResult.Found(codes)
    } catch (e: MlKitException) {
        if (e.errorCode == MlKitException.UNAVAILABLE) {
            ScanResult.Failed("Die Code-Erkennung wird gerade von Google Play-Diensten geladen. Bitte gleich noch einmal versuchen.")
        } else ScanResult.Failed(e.message ?: "Code-Erkennung fehlgeschlagen")
    } catch (e: Exception) {
        ScanResult.Failed(e.message ?: "Code-Erkennung fehlgeschlagen")
    }

    /**
     * Live-Scan mit der Kamera über den Google-Code-Scanner (Google Play-Dienste).
     * Benötigt keine Kamera-Berechtigung der App. Null bei Abbruch.
     */
    suspend fun scanLive(context: Context): ScanResult = try {
        val options = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
            .enableAutoZoom()
            .build()
        val barcode = GmsBarcodeScanning.getClient(context, options).startScan().await()
        barcode.toScannedCode()?.let { ScanResult.Found(listOf(it)) } ?: ScanResult.NothingFound
    } catch (e: kotlinx.coroutines.CancellationException) {
        ScanResult.NothingFound
    } catch (e: Exception) {
        ScanResult.Failed(e.message ?: "Scanner nicht verfügbar")
    }

    private fun Barcode.toScannedCode(): ScannedCode? {
        val value = rawValue?.takeIf { it.isNotBlank() } ?: return null
        val format = when (format) {
            Barcode.FORMAT_QR_CODE -> CodeFormat.QR_CODE
            Barcode.FORMAT_EAN_13 -> CodeFormat.EAN_13
            Barcode.FORMAT_EAN_8 -> CodeFormat.EAN_8
            Barcode.FORMAT_UPC_A -> CodeFormat.UPC_A
            Barcode.FORMAT_UPC_E -> CodeFormat.UPC_E
            Barcode.FORMAT_CODE_128 -> CodeFormat.CODE_128
            Barcode.FORMAT_CODE_39 -> CodeFormat.CODE_39
            Barcode.FORMAT_CODE_93 -> CodeFormat.CODE_93
            Barcode.FORMAT_CODABAR -> CodeFormat.CODABAR
            Barcode.FORMAT_ITF -> CodeFormat.ITF
            Barcode.FORMAT_PDF417 -> CodeFormat.PDF_417
            Barcode.FORMAT_AZTEC -> CodeFormat.AZTEC
            Barcode.FORMAT_DATA_MATRIX -> CodeFormat.DATA_MATRIX
            else -> return null
        }
        return ScannedCode(value, format)
    }

    val CodeFormat.isTwoDimensional: Boolean
        get() = this in setOf(CodeFormat.QR_CODE, CodeFormat.AZTEC, CodeFormat.DATA_MATRIX)

    /**
     * Erzeugt den Code als Bild (ein Pixel pro Modul). In der Oberfläche ohne Glättung hochskalieren.
     * Null, wenn der Inhalt nicht zum Format passt (z. B. falsche Prüfziffer bei EAN).
     */
    fun render(value: String, format: CodeFormat): Bitmap? = runCatching {
        val zxingFormat = when (format) {
            CodeFormat.QR_CODE -> BarcodeFormat.QR_CODE
            CodeFormat.EAN_13 -> BarcodeFormat.EAN_13
            CodeFormat.EAN_8 -> BarcodeFormat.EAN_8
            CodeFormat.UPC_A -> BarcodeFormat.UPC_A
            CodeFormat.UPC_E -> BarcodeFormat.UPC_E
            CodeFormat.CODE_128 -> BarcodeFormat.CODE_128
            CodeFormat.CODE_39 -> BarcodeFormat.CODE_39
            CodeFormat.CODE_93 -> BarcodeFormat.CODE_93
            CodeFormat.CODABAR -> BarcodeFormat.CODABAR
            CodeFormat.ITF -> BarcodeFormat.ITF
            CodeFormat.PDF_417 -> BarcodeFormat.PDF_417
            CodeFormat.AZTEC -> BarcodeFormat.AZTEC
            CodeFormat.DATA_MATRIX -> BarcodeFormat.DATA_MATRIX
        }
        val hints = buildMap<EncodeHintType, Any> {
            put(EncodeHintType.CHARACTER_SET, "UTF-8")
            put(EncodeHintType.MARGIN, if (format.isTwoDimensional) 2 else 10)
            if (format == CodeFormat.QR_CODE) put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M)
        }
        // Größe 0/1 => minimale Matrix mit einem Pixel pro Modul
        val height = if (format.isTwoDimensional || format == CodeFormat.PDF_417) 0 else 60
        val matrix = MultiFormatWriter().encode(value, zxingFormat, 0, height, hints)
        val pixels = IntArray(matrix.width * matrix.height) { i ->
            if (matrix.get(i % matrix.width, i / matrix.width)) Color.BLACK else Color.WHITE
        }
        Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
    }.getOrNull()
}
