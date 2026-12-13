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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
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
import org.robolectric.Shadows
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

    private fun container(onboardingDone: Boolean = true): AppContainer {
        val context = ApplicationProvider.getApplicationContext<Application>()
        // Wie nach der Einrichtung: Benachrichtigungen erlaubt
        Shadows.shadowOf(context).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        return AppContainer(context).also { c ->
            runBlocking {
                c.settings.setOnboardingDone(onboardingDone)
                // Robolectric meldet „App wird bei Nichtnutzung pausiert“ – Hinweis-Banner hier ausblenden
                c.settings.setSetupBannerDismissed(onboardingDone)
            }
        }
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
                website = "https://www.thalia.de", phone = "0221 2725670", openingHours = "Mo–Sa 09:30–20:00\nSo geschlossen",
                companyInfo = "Die Thalia Bücher GmbH ist ein Buchhandelsunternehmen mit Sitz in Hagen und Münster und " +
                    "betreibt Buchhandlungen in Deutschland, Österreich und der Schweiz.",
                infoSource = "OpenStreetMap, Wikipedia", infoSourceUrl = "https://de.wikipedia.org/wiki/Thalia_B%C3%BCcher",
                osmRef = "N123456", infoLookedUp = true,
            ),
        )
        ids["therme"] = container.repository.save(
            Voucher(
                type = VoucherType.SERVICE, title = "Wellness-Tag", issuer = "Therme Erding", category = "Wellness",
                person = "Kollegen", occasion = "Geburtstag", valueCents = 8900, issueDate = today.minusMonths(11),
                expiryDate = today.plusDays(19), address = "Thermenallee 1-5, 85435 Erding", latitude = 48.2905, longitude = 11.8865,
                infoLookedUp = true,
                barcodeValue = "4006381333931", barcodeFormat = CodeFormat.EAN_13,
            ),
        )
        ids["amazon"] = container.repository.save(
            Voucher(
                title = "Amazon-Gutschein", issuer = "Amazon", category = "Shopping", valueCents = 5000, remainingCents = 1240,
                code = "AQ7K-PL9M-X2RT", issueDate = LocalDate.of(2024, 3, 10), onlineRedeemable = true, website = "amazon.de",
                infoLookedUp = true,
            ),
        )
        container.repository.save(
            Voucher(
                title = "Kino-Gutschein", issuer = "Cinedom", category = "Kino", valueCents = 1500, expiryDate = today.minusDays(12),
                limitationAuto = false, person = "Max",
            ),
        )
        container.repository.save(
            Voucher(title = "IKEA-Gutschein", issuer = "IKEA", category = "Wohnen", valueCents = 3000, status = VoucherStatus.REDEEMED,
                redeemedDate = today.minusDays(40), issueDate = LocalDate.of(2025, 5, 1)),
        )
        container.repository.save(
            Voucher(
                title = "Abendessen für zwei", issuer = "Nobelhart & Schmutzig", category = "Restaurant", valueCents = 15000,
                person = "Team", occasion = "Dankeschön", issueDate = today.minusMonths(4),
                address = "Friedrichstraße 218, 10969 Berlin", latitude = 52.5045, longitude = 13.3907, infoLookedUp = true,
            ),
        )
        container.repository.save(
            Voucher(
                title = "Tankgutschein", issuer = "Aral", category = "Tankstelle", valueCents = 5000, remainingCents = 2000,
                issueDate = today.minusMonths(7), infoLookedUp = true,
            ),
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
                category = "Konzert",
                person = "Papa", occasion = "Geburtstag", valueCents = 12000, issueDate = today.minusMonths(2),
                expiryDate = today.plusDays(64), address = "Platz der Deutschen Einheit 4, 20457 Hamburg",
                latitude = 53.5413, longitude = 9.9841, infoLookedUp = true,
            ),
        )
        // Historie für den Personen-Überblick (eingelöst, zählt nicht zu den aktiven)
        container.repository.save(
            Voucher(
                direction = VoucherDirection.GIFTED, title = "Kinogutschein", issuer = "Cinedom", category = "Kino",
                person = "Papa", occasion = "Weihnachten", valueCents = 3000, issueDate = LocalDate.of(2025, 12, 20),
                status = VoucherStatus.REDEEMED, redeemedDate = LocalDate.of(2026, 2, 3),
            ),
        )
        container.repository.save(
            Voucher(
                title = "Baumarkt-Gutschein", issuer = "Hornbach", category = "Baumarkt", person = "Papa", occasion = "Umzug",
                valueCents = 5000, issueDate = LocalDate.of(2025, 9, 1), status = VoucherStatus.REDEEMED,
                redeemedDate = LocalDate.of(2025, 10, 12),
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
        try {
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
            }
        } catch (e: Throwable) {
            shot("zz_fehler_${text.filter { it.isLetterOrDigit() }.take(20)}")
            throw e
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
        waitForText("von 8 aktiven")
        shot("04_karte")
        compose.onNodeWithText("Wellness", substring = true).performScrollTo().performClick()
        waitForText("1 von 1 aktiven")
        shot("04b_karte_kategorie")

        compose.onNodeWithText("Übersicht").performClick()
        waitForText("Personen (")
        compose.onNodeWithText("Personen (", substring = true).performClick()
        waitForText("Lena & Tom")
        shot("03b_personen")
        compose.onNodeWithText("Papa").performClick()
        waitForText("Früher verschenkt")
        shot("03c_person_detail")
        compose.onNodeWithContentDescription("Zurück").performClick()
        compose.onNodeWithText("Fristen").performClick()

        compose.onNodeWithText("Einstellungen").performClick()
        waitForText("Fristerinnerungen")
        shot("05_einstellungen")
        compose.onNodeWithText("Kategorien & Piktogramme").performScrollTo()
        shot("05b_einstellungen_sicherheit")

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
        // Speichern ohne Händler -> Pflichtfeld-Hinweis
        val saveButtons = compose.onAllNodesWithText("Speichern")
        // Der untere Button liegt außerhalb des sichtbaren Bereichs (leere Bounds) – den in der Kopfzeile nehmen
        val topBarSave = saveButtons.fetchSemanticsNodes().indexOfFirst { it.boundsInRoot.width > 0f && it.boundsInRoot.top < 400f }
        saveButtons[topBarSave].performClick()
        waitForText("Pflichtfeld")
        shot("09b_pflichtfeld_haendler")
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
        compose.onNodeWithText("Piktogramm:", substring = true).performScrollTo()
        shot("10a_bearbeiten_kategorie")
        compose.onNodeWithContentDescription("Bücher").performClick()
        waitForText("Piktogramm wählen")
        shot("10c_piktogramm_waehlen")
        compose.onNodeWithText("Fertig").performClick()
        compose.onNodeWithText("Website & Infos online suchen").performScrollTo()
        shot("10b_bearbeiten_haendlerinfos")
    }

    @Test
    fun detailCompanyInfo() {
        val c = container()
        val ids = seed(c)
        compose.setContent {
            GutscheinTheme { VoucherDetailScreen(c, ids.getValue("thalia"), {}, {}, {}) }
        }
        waitForText("Buchgutschein")
        compose.onNodeWithText("Über Thalia").performScrollTo()
        compose.onNodeWithText("Quelle:", substring = true).performScrollTo()
        shot("12_detail_unternehmen")
    }

    @Test
    fun cropScreen() {
        val c = container()
        val name = fakeVoucherPhoto(c)
        val photo = android.graphics.BitmapFactory.decodeFile(c.photos.file(name).path)
        // Foto mit Rand – wie ein schräg fotografierter Gutschein auf dem Tisch
        val framed = Bitmap.createBitmap(1500, 1100, Bitmap.Config.ARGB_8888).also {
            val canvas = Canvas(it)
            canvas.drawColor(Color.rgb(120, 96, 72))
            canvas.drawBitmap(photo, 150f, 170f, null)
        }
        var applied: de.gutscheinwallet.ui.crop.CropRect? = null
        compose.setContent {
            GutscheinTheme {
                de.gutscheinwallet.ui.crop.CropScreen(
                    image = framed.asImageBitmap(), busy = false, onRotate = {}, onApply = { applied = it }, onSkip = {}, onDiscard = {},
                )
            }
        }
        waitForText("Zuschneiden")
        val bounds = compose.onNodeWithContentDescription("Foto").fetchSemanticsNode().boundsInRoot
        // linke obere Ecke nach innen ziehen
        compose.onRoot().performTouchInput {
            down(Offset(bounds.left + 4f, bounds.top + 4f))
            moveTo(Offset(bounds.left + 40f, bounds.top + 40f))
            moveTo(Offset(bounds.left + bounds.width * 0.1f, bounds.top + bounds.height * 0.15f))
            up()
        }
        compose.onRoot().performTouchInput {
            down(Offset(bounds.right - 4f, bounds.bottom - 4f))
            moveTo(Offset(bounds.right - 40f, bounds.bottom - 40f))
            moveTo(Offset(bounds.right - bounds.width * 0.1f, bounds.bottom - bounds.height * 0.15f))
            up()
        }
        shot("13_zuschneiden")
        compose.onNodeWithText("Übernehmen").performClick()
        compose.waitForIdle()
        val rect = checkNotNull(applied) { "Übernehmen hat keinen Zuschnitt geliefert" }
        org.junit.Assert.assertTrue("Zuschnitt erwartet, war $rect", rect.left > 0.05f && rect.top > 0.08f && rect.right < 0.95f && rect.bottom < 0.92f)
    }

    @Test
    fun walletCategoryFilter() {
        val c = container()
        seed(c)
        compose.setContent { GutscheinTheme { WalletScreen(c, {}, {}) } }
        waitForText("Buchgutschein")
        compose.onNodeWithText("Restaurant", substring = true).performScrollTo().performClick()
        waitForText("Abendessen für zwei")
        shot("14_wallet_kategorie")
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

    @Test
    fun firstStartSetup() {
        val c = container(onboardingDone = false)
        seed(c)
        compose.setContent { GutscheinTheme { AppRoot(c, MutableStateFlow(null), {}) } }
        waitForText("Wichtig für Erinnerungen")
        shot("15_einrichtung")
        compose.onNodeWithText("App-Sperre").performScrollTo()
        shot("15b_einrichtung_optional")
        compose.onNode(hasText("Fertig") or hasText("Später erledigen")).performScrollTo().performClick()
        waitForText("Erinnerungen könnten ausbleiben")
        shot("15c_wallet_hinweis")
        org.junit.Assert.assertTrue(runBlocking { c.settings.current().onboardingDone })
    }

    @Test
    fun sharedTextAndDuplicate() {
        val c = container()
        seed(c)
        c.pendingShare.value = de.gutscheinwallet.share.SharedContent(
            text = "Thalia\nIhr Geschenkgutschein über 25,00 €\nGutschein-Nr.: TH-4711-0815\nPIN 8421\nGültig bis 31.12.2028",
        )
        var opened: Long? = null
        compose.setContent {
            GutscheinTheme {
                VoucherEditScreen(c, 0L, VoucherDirection.RECEIVED, {}, {}, fromShare = true, onOpenExisting = { opened = it })
            }
        }
        waitForText("Erkannt aus geteiltem Text")
        shot("16_text_erkannt")
        compose.onNodeWithText("Übernehmen").performClick()
        waitForText("TH-4711-0815")
        val saveButtons = compose.onAllNodesWithText("Speichern")
        val topBarSave = saveButtons.fetchSemanticsNodes().indexOfFirst { it.boundsInRoot.width > 0f && it.boundsInRoot.top < 400f }
        saveButtons[topBarSave].performClick()
        waitForText("Schon gespeichert?")
        shot("17_duplikat")
        compose.onNodeWithText("Vorhandenen öffnen").performClick()
        compose.waitForIdle()
        org.junit.Assert.assertNotNull("Vorhandener Gutschein sollte geöffnet werden", opened)
        org.junit.Assert.assertNull("Geteilter Inhalt wurde übernommen", c.pendingShare.value)
    }

    @Test
    fun mapClusters() {
        val c = container()
        runBlocking {
            val koeln = listOf(
                Triple("Thalia", "Bücher", 50.9365 to 6.9534),
                Triple("Saturn", "Elektronik", 50.9378 to 6.9520),
                Triple("Café Reichard", "Café", 50.9412 to 6.9578),
                Triple("Galeria", "Shopping", 50.9369 to 6.9548),
            )
            koeln.forEach { (name, cat, pos) ->
                c.repository.save(Voucher(issuer = name, category = cat, valueCents = 2000, latitude = pos.first, longitude = pos.second))
            }
            c.repository.save(Voucher(issuer = "KaDeWe", category = "Shopping", latitude = 52.5016, longitude = 13.3410, valueCents = 5000))
            c.repository.save(Voucher(issuer = "Nobelhart", category = "Restaurant", latitude = 52.5045, longitude = 13.3907,
                expiryDate = today.plusDays(10), limitationAuto = false))
            c.repository.save(Voucher(issuer = "Elbphilharmonie", category = "Konzert", latitude = 53.5413, longitude = 9.9841))
            c.repository.save(Voucher(issuer = "Therme Erding", category = "Wellness", latitude = 48.2905, longitude = 11.8865))
        }
        compose.setContent { GutscheinTheme { de.gutscheinwallet.ui.map.VoucherMapScreen(c, {}) } }
        waitForText("8 von 8 aktiven")
        compose.mainClock.advanceTimeBy(500)
        shot("04c_karte_buendel")
    }

    @Test
    fun lockScreen() {
        compose.setContent { GutscheinTheme { de.gutscheinwallet.ui.lock.LockScreen { } } }
        waitForText("gesperrt")
        shot("18_app_sperre")
    }
}
