package de.gutscheinwallet.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.gutscheinwallet.AppContainer
import de.gutscheinwallet.data.CodeFormat
import de.gutscheinwallet.data.Voucher
import de.gutscheinwallet.data.VoucherDirection
import de.gutscheinwallet.data.VoucherStatus
import de.gutscheinwallet.data.VoucherType
import de.gutscheinwallet.scan.BarcodeTools
import de.gutscheinwallet.ui.detail.VoucherDetailScreen
import de.gutscheinwallet.ui.edit.VoucherEditScreen
import de.gutscheinwallet.ui.list.WalletScreen
import de.gutscheinwallet.ui.theme.GutscheinTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/**
 * Rendert die wichtigsten Bildschirme mit Beispieldaten und legt sie als PNG unter
 * app/build/screenshots ab (Sichtprüfung ohne Gerät). Prüft nebenbei, dass nichts abstürzt.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h860dp-xxhdpi")
class ScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.now()
    private val outDir = File("build/screenshots").apply { mkdirs() }

    private fun container(): AppContainer {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return AppContainer(context)
    }

    private fun seed(container: AppContainer): Map<String, Long> = runBlocking {
        val photo = fakeVoucherPhoto(container)
        val ids = mutableMapOf<String, Long>()
        ids["thalia"] = container.repository.save(
            Voucher(
                title = "Buchgutschein", issuer = "Thalia", category = "Bücher", person = "Oma Inge", occasion = "Weihnachten",
                valueCents = 2500, code = "TH-4711-0815", pin = "8421",
                barcodeValue = "https://thalia.example/gutschein/TH-4711-0815", barcodeFormat = CodeFormat.QR_CODE,
                issueDate = LocalDate.of(2025, 12, 20), placeName = "Thalia Köln Schildergasse",
                address = "Schildergasse 31-37, 50667 Köln", latitude = 50.9365, longitude = 6.9534,
                notes = "Auch für Tolino-eBooks einlösbar.", photoFront = photo,
            ),
        )
        ids["therme"] = container.repository.save(
            Voucher(
                type = VoucherType.SERVICE, title = "Wellness-Tag", issuer = "Therme Erding", category = "Wellness",
                person = "Kollegen", occasion = "Geburtstag", valueCents = 8900, issueDate = today.minusMonths(11),
                expiryDate = today.plusDays(19), address = "Thermenallee 1-5, 85435 Erding", latitude = 48.2905, longitude = 11.8865,
                barcodeValue = "4006381333931", barcodeFormat = CodeFormat.EAN_13,
            ),
        )
        ids["amazon"] = container.repository.save(
            Voucher(
                title = "Amazon-Gutschein", issuer = "Amazon", category = "Shopping", valueCents = 5000, remainingCents = 1240,
                code = "AQ7K-PL9M-X2RT", issueDate = LocalDate.of(2024, 3, 10), onlineRedeemable = true, website = "amazon.de",
            ),
        )
        container.repository.save(
            Voucher(
                title = "Kino-Gutschein", issuer = "Cinedom", valueCents = 1500, expiryDate = today.minusDays(12),
                limitationAuto = false, person = "Max",
            ),
        )
        container.repository.save(
            Voucher(title = "IKEA-Gutschein", issuer = "IKEA", valueCents = 3000, status = VoucherStatus.REDEEMED,
                redeemedDate = today.minusDays(40), issueDate = LocalDate.of(2025, 5, 1)),
        )
        ids["kochen"] = container.repository.save(
            Voucher(
                direction = VoucherDirection.GIFTED, type = VoucherType.PERSONAL, title = "Kochabend bei uns",
                person = "Lena & Tom", occasion = "Hochzeit", expiryDate = today.plusMonths(6), limitationAuto = false,
                notes = "3-Gänge-Menü, Termin noch abstimmen.",
            ),
        )
        container.repository.save(
            Voucher(
                direction = VoucherDirection.GIFTED, type = VoucherType.SERVICE, title = "Konzertgutschein", issuer = "Elbphilharmonie",
                person = "Papa", occasion = "Geburtstag", valueCents = 12000, issueDate = today.minusMonths(2),
                expiryDate = today.plusDays(64), address = "Platz der Deutschen Einheit 4, 20457 Hamburg",
                latitude = 53.5413, longitude = 9.9841,
            ),
        )
        ids
    }

    /** Ein künstliches „Foto“ eines Gutscheins mit QR-Code. */
    private fun fakeVoucherPhoto(container: AppContainer): String {
        val bmp = Bitmap.createBitmap(1200, 760, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(230, 225, 214))
        val card = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(200, 30, 60) }
        c.drawRoundRect(RectF(60f, 60f, 1140f, 700f), 40f, 40f, card)
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 90f; typeface = Typeface.DEFAULT_BOLD }
        c.drawText("GUTSCHEIN", 120f, 210f, text)
        text.textSize = 150f
        c.drawText("25 €", 120f, 400f, text)
        text.textSize = 44f; text.typeface = Typeface.DEFAULT
        c.drawText("Nr. TH-4711-0815", 120f, 600f, text)
        BarcodeTools.render("https://thalia.example/gutschein/TH-4711-0815", CodeFormat.QR_CODE)?.let { qr ->
            val scaled = Bitmap.createScaledBitmap(qr, 380, 380, false)
            c.drawBitmap(scaled, 700f, 200f, null)
        }
        val name = "photo_sample.jpg"
        container.photos.file(name).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return name
    }

    /** Zeichnet das oberste Fenster (Activity oder Dialog) in ein Bitmap. */
    private fun shot(name: String) {
        compose.waitForIdle()
        val global = Class.forName("android.view.WindowManagerGlobal")
        val instance = global.getMethod("getInstance").invoke(null)
        val views = global.getDeclaredField("mViews").apply { isAccessible = true }.get(instance) as List<*>
        val view = (views.lastOrNull() as? View) ?: compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File(outDir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun waitForText(text: String) {
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun appFlow() {
        val c = container()
        seed(c)
        compose.setContent { GutscheinTheme { AppRoot(c, MutableStateFlow(null), {}) } }
        waitForText("Buchgutschein")
        shot("01_wallet_erhalten")

        compose.onNodeWithText("Verschenkt (", substring = true).performClick()
        waitForText("Kochabend")
        shot("02_wallet_verschenkt")

        compose.onNodeWithText("Übersicht").performClick()
        waitForText("In den nächsten 30 Tagen")
        shot("03_monatsuebersicht")

        compose.onNodeWithText("Karte").performClick()
        waitForText("Gutschein-Karte")
        shot("04_karte_ohne_schluessel")

        compose.onNodeWithText("Einstellungen").performClick()
        waitForText("Fristerinnerungen")
        shot("05_einstellungen")

        compose.onNodeWithText("Wallet").performClick()
        compose.onNodeWithText("Erhalten (", substring = true).performClick()
        waitForText("Buchgutschein")
        compose.onNodeWithText("Buchgutschein").performClick()
        waitForText("QR-Code zum Vorzeigen")
        shot("06_detail")
    }

    @Test
    fun detailAndCode() {
        val c = container()
        val ids = seed(c)
        compose.setContent {
            GutscheinTheme { VoucherDetailScreen(c, ids.getValue("therme"), {}, {}, {}) }
        }
        waitForText("Wellness-Tag")
        shot("07_detail_barcode")
        compose.onNodeWithText("Groß anzeigen", substring = true).performClick()
        waitForText("Tippen zum Schließen")
        shot("08_code_vollbild")
    }

    @Test
    fun editForm() {
        val c = container()
        seed(c)
        compose.setContent {
            GutscheinTheme { VoucherEditScreen(c, 0L, VoucherDirection.RECEIVED, {}, {}) }
        }
        waitForText("Foto & Code")
        shot("09_neuer_gutschein")
    }

    @Test
    fun editExisting() {
        val c = container()
        val ids = seed(c)
        compose.setContent {
            GutscheinTheme { VoucherEditScreen(c, ids.getValue("thalia"), VoucherDirection.RECEIVED, {}, {}) }
        }
        waitForText("QR-Code hinterlegt")
        shot("10_bearbeiten")
    }

    @Test
    @Config(qualifiers = "w400dp-h860dp-night-xxhdpi")
    fun darkMode() {
        val c = container()
        seed(c)
        compose.setContent { GutscheinTheme { WalletScreen(c, {}, {}) } }
        waitForText("Buchgutschein")
        shot("11_wallet_dunkel")
    }
}
