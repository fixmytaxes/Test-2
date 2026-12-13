package de.gutscheinwallet.ui.edit

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.gutscheinwallet.AppContainer
import de.gutscheinwallet.data.CodeFormat
import de.gutscheinwallet.data.Voucher
import de.gutscheinwallet.data.VoucherDirection
import de.gutscheinwallet.data.VoucherType
import de.gutscheinwallet.data.needsInfoLookup
import de.gutscheinwallet.data.withCompanyInfo
import de.gutscheinwallet.data.withComputedLimitation
import de.gutscheinwallet.domain.Category
import de.gutscheinwallet.domain.DuplicateMatch
import de.gutscheinwallet.domain.VoucherTextHints
import de.gutscheinwallet.domain.VoucherTextParser
import de.gutscheinwallet.domain.categoryKeyOf
import de.gutscheinwallet.domain.findDuplicate
import de.gutscheinwallet.domain.normalizeCode
import de.gutscheinwallet.info.CompanyInfoLookup
import de.gutscheinwallet.places.AddressSuggestion
import de.gutscheinwallet.places.ResolvedPlace
import de.gutscheinwallet.scan.BarcodeTools
import de.gutscheinwallet.scan.ScanResult
import de.gutscheinwallet.scan.ScannedCode
import de.gutscheinwallet.scan.TextTools
import de.gutscheinwallet.share.SharedContent
import de.gutscheinwallet.ui.crop.CropRect
import de.gutscheinwallet.util.centsToInput
import de.gutscheinwallet.util.formatDe
import de.gutscheinwallet.util.formatEuro
import de.gutscheinwallet.util.parseEuroToCents
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate

enum class PhotoSide { FRONT, BACK }

/** Foto, das gerade zugeschnitten wird. */
data class CropRequest(
    val temp: File,
    val side: PhotoSide,
    val quarterTurns: Int = 0,
    val preview: Bitmap? = null,
    /** Ersetzt ein bereits gespeichertes Foto (erneutes Zuschneiden). */
    val replaces: String? = null,
)

enum class InfoStatus { IDLE, SEARCHING, FOUND, NOTHING, OFFLINE }

/** Felder, die aus erkanntem Text übernommen werden können. */
enum class OcrField(val label: String) {
    MERCHANT("Händler"),
    AMOUNT("Wert"),
    CODE("Gutscheincode"),
    PIN("PIN"),
    EXPIRY("Gültig bis"),
    ISSUE("Kauf-/Ausstellungsdatum"),
    WEBSITE("Website"),
    NOTES("Text in die Notizen"),
}

data class OcrItem(val field: OcrField, val value: String, val checked: Boolean)

/** Vorschlag aus der Texterkennung – der Nutzer wählt, was übernommen wird. */
data class OcrProposal(val source: String, val items: List<OcrItem>)

private data class AutoFilled(
    val category: String = "",
    val website: String = "",
    val phone: String = "",
    val openingHours: String = "",
    val companyInfo: String = "",
)

class VoucherEditViewModel(
    private val container: AppContainer,
    private val id: Long,
    initialDirection: VoucherDirection,
    fromShare: Boolean = false,
) : ViewModel() {

    var draft by mutableStateOf(Voucher(direction = initialDirection, issueDate = LocalDate.now()))
        private set

    var valueText by mutableStateOf("")
    var remainingText by mutableStateOf("")

    // Händlersuche (übernimmt Name, Adresse, Koordinaten) und separate Adresssuche
    val merchantSuggestions = mutableStateListOf<AddressSuggestion>()
    var searchingMerchant by mutableStateOf(false)
        private set
    var addressQuery by mutableStateOf("")
        private set
    val addressSuggestions = mutableStateListOf<AddressSuggestion>()
    var searchingAddress by mutableStateOf(false)
        private set

    var infoStatus by mutableStateOf(InfoStatus.IDLE)
        private set

    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
    var codeChoices by mutableStateOf<List<ScannedCode>>(emptyList())
    var cropRequest by mutableStateOf<CropRequest?>(null)
        private set
    /** Erkannte Angaben aus Foto/PDF/geteiltem Text zum Bestätigen. */
    var ocrProposal by mutableStateOf<OcrProposal?>(null)
        private set
    /** Beim Speichern gefundener, sehr ähnlicher Gutschein. */
    var duplicateWarning by mutableStateOf<DuplicateMatch?>(null)
        private set
    var readingText by mutableStateOf(false)
        private set
    var loaded by mutableStateOf(id == 0L)
        private set
    /** Pflichtfeld-Fehler erst nach dem ersten Speicherversuch anzeigen. */
    var showErrors by mutableStateOf(false)
        private set

    val categories = container.repository.categories.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val persons = container.repository.persons.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val searchProvider: String get() = container.addressSearch.providerName

    private val newPhotos = mutableSetOf<String>()
    private var saved = false
    private var pendingCapture: Pair<File, PhotoSide>? = null
    private var merchantJob: Job? = null
    private var addressJob: Job? = null
    private var infoJob: Job? = null
    /** QR-Suche im Original läuft parallel, während zugeschnitten wird. */
    private var pendingScan: Deferred<ScanResult>? = null
    /** Texterkennung im Original, ebenfalls parallel zum Zuschneiden. */
    private var pendingText: Deferred<String?>? = null
    /** Mitgeteilter Text (z. B. E-Mail-Betreff), wird mit dem Fototext ausgewertet. */
    private var sharedText: String = ""
    private var ocrSource: String = "Foto"
    private var ocrHints = VoucherTextHints()
    private var ocrFullText = ""
    /** Zuletzt automatisch übernommene Werte – werden bei Händlerwechsel wieder entfernt. */
    private var autoFilled = AutoFilled()

    init {
        if (id != 0L) {
            viewModelScope.launch {
                container.repository.get(id)?.let { v ->
                    draft = v
                    valueText = centsToInput(v.valueCents)
                    remainingText = if (v.remainingCents != null && v.remainingCents != v.valueCents) centsToInput(v.remainingCents) else ""
                    addressQuery = v.address
                }
                loaded = true
            }
        }
        if (fromShare) container.takePendingShare()?.let(::handleShare)
    }

    // ---------- Geteilter Inhalt ----------

    private fun handleShare(content: SharedContent) {
        content.problem?.let { message = it }
        sharedText = content.text
        val image = content.image
        if (image != null) {
            ocrSource = if (content.fromPdf) "PDF" else "geteiltem Bild"
            startCrop(container.appContext, image, PhotoSide.FRONT, scan = true)
        } else if (content.text.isNotBlank()) {
            ocrSource = "geteiltem Text"
            proposeFromText(content.text, notesPreselected = true)
        }
    }

    fun update(transform: (Voucher) -> Voucher) {
        draft = transform(draft)
    }

    val computedLimitation: LocalDate? get() = draft.withComputedLimitation().limitationDate

    // ---------- Händler ----------

    fun onMerchantQuery(text: String) {
        val changed = text.trim() != draft.issuer.trim()
        draft = draft.copy(issuer = text)
        if (changed) forgetAutoFilledInfo()
        merchantJob?.cancel()
        if (text.trim().length < 3) {
            merchantSuggestions.clear()
            return
        }
        merchantJob = viewModelScope.launch {
            delay(350) // erst suchen, wenn kurz nicht getippt wird
            searchingMerchant = true
            val result = runCatching { container.addressSearch.suggest(text) }.getOrDefault(emptyList())
            searchingMerchant = false
            merchantSuggestions.clear()
            merchantSuggestions.addAll(result)
        }
    }

    fun selectMerchant(suggestion: AddressSuggestion) {
        merchantJob?.cancel()
        merchantSuggestions.clear()
        viewModelScope.launch {
            searchingMerchant = true
            val place = container.addressSearch.resolve(suggestion)
            searchingMerchant = false
            if (place == null) {
                message = "Ort konnte nicht geladen werden."
                return@launch
            }
            applyPlace(place, takeName = place.isBusiness || draft.issuer.isBlank())
            lookUpCompanyInfo()
        }
    }

    // ---------- Adresse ----------

    fun onAddressQuery(text: String) {
        addressQuery = text
        draft = draft.copy(address = text, latitude = null, longitude = null)
        addressJob?.cancel()
        if (text.trim().length < 3) {
            addressSuggestions.clear()
            return
        }
        addressJob = viewModelScope.launch {
            delay(350)
            searchingAddress = true
            val result = runCatching { container.addressSearch.suggest(text) }.getOrDefault(emptyList())
            searchingAddress = false
            addressSuggestions.clear()
            addressSuggestions.addAll(result)
        }
    }

    fun selectAddress(suggestion: AddressSuggestion) {
        addressJob?.cancel()
        addressSuggestions.clear()
        viewModelScope.launch {
            searchingAddress = true
            val place = container.addressSearch.resolve(suggestion)
            searchingAddress = false
            if (place == null) {
                message = "Ort konnte nicht geladen werden."
                return@launch
            }
            // Auch hier gilt: Ist der Händler noch leer, wird er aus einem Geschäftsvorschlag übernommen
            applyPlace(place, takeName = draft.issuer.isBlank() && place.isBusiness)
            if (draft.needsInfoLookup) lookUpCompanyInfo()
        }
    }

    fun clearAddress() {
        addressJob?.cancel()
        addressSuggestions.clear()
        addressQuery = ""
        draft = draft.copy(address = "", placeName = "", latitude = null, longitude = null, osmRef = "")
    }

    private fun applyPlace(place: ResolvedPlace, takeName: Boolean) {
        addressQuery = place.address
        autoFilled = autoFilled.copy(
            category = if (draft.category.isBlank()) place.category else autoFilled.category,
            website = if (draft.website.isBlank()) place.website else autoFilled.website,
            phone = if (draft.phone.isBlank()) place.phone else autoFilled.phone,
        )
        draft = draft.copy(
            issuer = if (takeName && place.name.isNotBlank()) place.name else draft.issuer,
            placeName = if (place.isBusiness) place.name else draft.placeName,
            address = place.address,
            latitude = place.latitude,
            longitude = place.longitude,
            osmRef = place.osmRef,
            category = draft.category.ifBlank { place.category },
            website = draft.website.ifBlank { place.website },
            phone = draft.phone.ifBlank { place.phone },
            infoLookedUp = false,
        )
    }

    // ---------- Online-Recherche ----------

    /** Website und Unternehmensinfos anhand von Händler und Ort ergänzen. */
    fun lookUpCompanyInfo() {
        val name = draft.issuer.trim()
        if (name.isBlank()) {
            message = "Bitte zuerst den Händler eintragen."
            return
        }
        infoJob?.cancel()
        infoJob = viewModelScope.launch {
            infoStatus = InfoStatus.SEARCHING
            val info = container.companyInfo.lookup(
                name = name,
                city = CompanyInfoLookup.cityFromAddress(draft.address),
                osmRef = draft.osmRef,
            )
            if (draft.issuer.trim() != name) return@launch // inzwischen anderer Händler
            when {
                info == null -> infoStatus = InfoStatus.OFFLINE
                info.isEmpty -> {
                    infoStatus = InfoStatus.NOTHING
                    draft = draft.copy(infoLookedUp = true)
                }
                else -> {
                    val before = draft
                    draft = draft.withCompanyInfo(info)
                    val a = autoFilled
                    autoFilled = AutoFilled(
                        category = if (before.category.isBlank()) draft.category else a.category,
                        website = if (before.website.isBlank()) draft.website else a.website,
                        phone = if (before.phone.isBlank()) draft.phone else a.phone,
                        openingHours = if (before.openingHours.isBlank()) draft.openingHours else a.openingHours,
                        companyInfo = if (before.companyInfo.isBlank()) draft.companyInfo else a.companyInfo,
                    )
                    infoStatus = InfoStatus.FOUND
                }
            }
        }
    }

    /** Anderer Händler eingetippt: automatisch ergänzte Angaben des alten Händlers entfernen. */
    private fun forgetAutoFilledInfo() {
        infoJob?.cancel()
        infoStatus = InfoStatus.IDLE
        val a = autoFilled
        draft = draft.copy(
            category = if (a.category.isNotBlank() && draft.category == a.category) "" else draft.category,
            website = if (a.website.isNotBlank() && draft.website == a.website) "" else draft.website,
            phone = if (a.phone.isNotBlank() && draft.phone == a.phone) "" else draft.phone,
            openingHours = if (a.openingHours.isNotBlank() && draft.openingHours == a.openingHours) "" else draft.openingHours,
            companyInfo = if (a.companyInfo.isNotBlank() && draft.companyInfo == a.companyInfo) "" else draft.companyInfo,
            infoSource = if (a.companyInfo.isNotBlank() && draft.companyInfo == a.companyInfo) "" else draft.infoSource,
            infoSourceUrl = if (a.companyInfo.isNotBlank() && draft.companyInfo == a.companyInfo) "" else draft.infoSourceUrl,
            osmRef = "",
            infoLookedUp = false,
        )
        autoFilled = AutoFilled()
    }

    // ---------- Fotos, Zuschneiden & Codes ----------

    fun prepareCapture(side: PhotoSide): Uri {
        val (file, uri) = container.photos.newCaptureTarget()
        pendingCapture = file to side
        return uri
    }

    fun onCaptureResult(context: Context, success: Boolean) {
        val (file, side) = pendingCapture ?: return
        pendingCapture = null
        if (!success || !file.exists() || file.length() == 0L) {
            file.delete()
            return
        }
        startCrop(context, file, side, scan = true)
    }

    fun onGalleryPicked(context: Context, uri: Uri?, side: PhotoSide) {
        uri ?: return
        viewModelScope.launch {
            val temp = container.photos.copyToTemp(uri)
            if (temp == null) {
                message = "Bild konnte nicht geladen werden."
                return@launch
            }
            startCrop(context, temp, side, scan = true)
        }
    }

    /** Gespeichertes Foto erneut zuschneiden. */
    fun recrop(context: Context, side: PhotoSide) {
        val name = (if (side == PhotoSide.FRONT) draft.photoFront else draft.photoBack) ?: return
        viewModelScope.launch {
            val temp = container.photos.copyStoredToTemp(name) ?: return@launch
            startCrop(context, temp, side, scan = false, replaces = name)
        }
    }

    private fun startCrop(context: Context, temp: File, side: PhotoSide, scan: Boolean, replaces: String? = null) {
        pendingScan?.cancel()
        // QR-/Strichcodes im ungeschnittenen Original in voller Auflösung suchen – parallel zum Zuschneiden
        pendingScan = if (scan && (draft.barcodeValue == null || side == PhotoSide.FRONT)) {
            viewModelScope.async { BarcodeTools.scanImage(context, temp) }
        } else null
        pendingText?.cancel()
        pendingText = if (scan) viewModelScope.async { TextTools.recognize(context, temp) } else null
        cropRequest = CropRequest(temp, side, replaces = replaces)
        viewModelScope.launch {
            val preview = container.photos.loadPreview(temp, 0)
            cropRequest = cropRequest?.takeIf { it.temp == temp }?.copy(preview = preview)
            if (preview == null) {
                message = "Foto konnte nicht geöffnet werden."
                discardCrop()
            }
        }
    }

    fun rotateCrop() {
        val request = cropRequest ?: return
        val turns = (request.quarterTurns + 1) % 4
        cropRequest = request.copy(quarterTurns = turns, preview = null)
        viewModelScope.launch {
            val preview = container.photos.loadPreview(request.temp, turns)
            cropRequest = cropRequest?.takeIf { it.temp == request.temp }?.copy(preview = preview)
        }
    }

    /** Übernimmt das Foto – zugeschnitten oder (bei [crop] = null) vollständig. */
    fun finishCrop(crop: CropRect?) {
        val request = cropRequest ?: return
        viewModelScope.launch {
            busy = true
            // Scan und Texterkennung müssen fertig sein, bevor die temporäre Datei verarbeitet und gelöscht wird
            val scanResult = pendingScan?.let { runCatching { it.await() }.getOrNull() }
            pendingScan = null
            readingText = pendingText != null
            val text = pendingText?.let { runCatching { it.await() }.getOrNull() }
            pendingText = null
            readingText = false
            val name = container.photos.persist(request.temp, crop, request.quarterTurns)
            busy = false
            cropRequest = null
            val combined = listOfNotNull(text, sharedText.takeIf { it.isNotBlank() }).joinToString("\n")
            sharedText = ""
            val foundCodeInText = combined.isNotBlank() && proposeFromText(combined, notesPreselected = false)
            scanResult?.let { handleScan(it, fromPhoto = true, quiet = foundCodeInText) }
            if (name == null) {
                message = "Foto konnte nicht gespeichert werden."
                return@launch
            }
            newPhotos += name
            val previous = if (request.side == PhotoSide.FRONT) draft.photoFront else draft.photoBack
            if (previous != null && previous in newPhotos) {
                container.photos.delete(previous)
                newPhotos -= previous
            }
            draft = if (request.side == PhotoSide.FRONT) draft.copy(photoFront = name) else draft.copy(photoBack = name)
        }
    }

    fun discardCrop() {
        pendingScan?.cancel()
        pendingScan = null
        pendingText?.cancel()
        pendingText = null
        cropRequest?.temp?.delete()
        cropRequest = null
    }

    fun scanLive(context: Context) {
        viewModelScope.launch { handleScan(BarcodeTools.scanLive(context), fromPhoto = false) }
    }

    private fun handleScan(result: ScanResult, fromPhoto: Boolean, quiet: Boolean = false) {
        when (result) {
            is ScanResult.Found -> if (result.codes.size == 1) applyCode(result.codes.first()) else codeChoices = result.codes
            ScanResult.NothingFound -> if (fromPhoto && draft.barcodeValue == null && !quiet) {
                message = "Kein QR-/Strichcode im Foto erkannt. Tipp: „Code live scannen“ oder Code manuell eintragen."
            }
            is ScanResult.Failed -> message = result.message
        }
    }

    fun applyCode(code: ScannedCode) {
        codeChoices = emptyList()
        draft = draft.copy(
            barcodeValue = code.value,
            barcodeFormat = code.format,
            code = draft.code.ifBlank { if (code.value.length <= 40 && !code.value.contains("://")) code.value else "" },
        )
        message = "${code.format.label} übernommen."
        checkDuplicateHint()
    }

    // ---------- Texterkennung ----------

    /**
     * Wertet erkannten/geteilten Text aus und schlägt Felder zur Übernahme vor.
     * Vorausgewählt sind nur Felder, die noch leer sind. Rückgabe: Code gefunden.
     */
    private fun proposeFromText(text: String, notesPreselected: Boolean): Boolean {
        val hints = VoucherTextParser.parse(text)
        ocrHints = hints
        ocrFullText = text.trim()
        val d = draft
        val today = LocalDate.now()
        val items = buildList {
            hints.merchant?.takeIf { !it.equals(d.issuer.trim(), ignoreCase = true) }?.let {
                add(OcrItem(OcrField.MERCHANT, it, checked = d.issuer.isBlank()))
            }
            hints.amountCents?.takeIf { it != parseEuroToCents(valueText) }?.let {
                add(OcrItem(OcrField.AMOUNT, formatEuro(it), checked = valueText.isBlank()))
            }
            hints.code?.takeIf { c -> normalizeCode(c) != normalizeCode(d.code) && normalizeCode(c) != normalizeCode(d.barcodeValue) }?.let {
                add(OcrItem(OcrField.CODE, it, checked = d.code.isBlank()))
            }
            hints.pin?.takeIf { it != d.pin }?.let { add(OcrItem(OcrField.PIN, it, checked = d.pin.isBlank())) }
            hints.expiryDate?.takeIf { it != d.expiryDate }?.let {
                add(OcrItem(OcrField.EXPIRY, it.formatDe(), checked = d.expiryDate == null))
            }
            hints.issueDate?.takeIf { it != d.issueDate }?.let {
                add(OcrItem(OcrField.ISSUE, it.formatDe(), checked = d.issueDate == null || d.issueDate == today))
            }
            hints.website?.takeIf { !it.equals(d.website, ignoreCase = true) }?.let {
                add(OcrItem(OcrField.WEBSITE, it, checked = d.website.isBlank()))
            }
            if (ocrFullText.isNotBlank()) {
                val preview = ocrFullText.lines().filter { it.isNotBlank() }.joinToString(" · ")
                add(OcrItem(OcrField.NOTES, preview.take(70) + if (preview.length > 70) " …" else "",
                    checked = notesPreselected && d.notes.isBlank()))
            }
        }
        ocrProposal = if (items.any { it.field != OcrField.NOTES } || notesPreselected) OcrProposal(ocrSource, items) else null
        ocrSource = "Foto"
        return hints.code != null
    }

    fun toggleOcr(field: OcrField) {
        ocrProposal = ocrProposal?.let { p ->
            p.copy(items = p.items.map { if (it.field == field) it.copy(checked = !it.checked) else it })
        }
    }

    fun applyOcr() {
        val proposal = ocrProposal ?: return
        ocrProposal = null
        val h = ocrHints
        val chosen = proposal.items.filter { it.checked }.map { it.field }.toSet()
        if (chosen.isEmpty()) return
        if (OcrField.AMOUNT in chosen) h.amountCents?.let { valueText = centsToInput(it) }
        draft = draft.copy(
            code = if (OcrField.CODE in chosen) h.code ?: draft.code else draft.code,
            pin = if (OcrField.PIN in chosen) h.pin ?: draft.pin else draft.pin,
            expiryDate = if (OcrField.EXPIRY in chosen) h.expiryDate ?: draft.expiryDate else draft.expiryDate,
            issueDate = if (OcrField.ISSUE in chosen) h.issueDate ?: draft.issueDate else draft.issueDate,
            website = if (OcrField.WEBSITE in chosen) h.website ?: draft.website else draft.website,
            notes = if (OcrField.NOTES in chosen) {
                if (draft.notes.isBlank()) ocrFullText else draft.notes.trimEnd() + "\n\n" + ocrFullText
            } else draft.notes,
        )
        // Händler zuletzt: löst die Vorschlagssuche aus, damit Ort und Karte übernommen werden können
        if (OcrField.MERCHANT in chosen) h.merchant?.let { onMerchantQuery(it) }
        message = "${chosen.size} ${if (chosen.size == 1) "Angabe" else "Angaben"} übernommen – bitte kurz prüfen."
        checkDuplicateHint()
    }

    fun dismissOcr() {
        ocrProposal = null
    }

    // ---------- Doppelte ----------

    /** Hinweis direkt beim Erfassen, wenn der Code schon gespeichert ist. */
    private fun checkDuplicateHint() {
        val candidate = draft
        viewModelScope.launch {
            val match = findDuplicate(candidate, container.repository.getAll()) ?: return@launch
            message = "Achtung: ${match.reason.label} wie „${match.existing.displayTitle}“ – evtl. schon gespeichert."
        }
    }

    fun dismissDuplicate() {
        duplicateWarning = null
    }

    // ---------- Piktogramm ----------

    /** Piktogramm für die Kategorie dieses Gutscheins festlegen (gilt für alle mit derselben Kategorie). */
    fun choosePictogram(category: Category) {
        val key = categoryKeyOf(draft.category)
        if (key.isEmpty()) {
            // Noch keine Kategorie: die gewählte Piktogramm-Kategorie direkt eintragen
            draft = draft.copy(category = category.label)
            return
        }
        viewModelScope.launch {
            val automatic = Category.of(draft.category)
            container.settings.setIconOverride(key, category.takeIf { it != automatic })
        }
    }

    fun resetPictogram() {
        val key = categoryKeyOf(draft.category).ifEmpty { return }
        viewModelScope.launch { container.settings.setIconOverride(key, null) }
    }

    fun setManualCode(value: String, format: CodeFormat) {
        if (BarcodeTools.render(value, format) == null) {
            message = "Dieser Inhalt passt nicht zum Format ${format.label}."
            return
        }
        draft = draft.copy(barcodeValue = value, barcodeFormat = format)
    }

    fun removeCode() {
        draft = draft.copy(barcodeValue = null, barcodeFormat = null)
    }

    fun removePhoto(side: PhotoSide) {
        val name = if (side == PhotoSide.FRONT) draft.photoFront else draft.photoBack
        if (name != null && name in newPhotos) {
            container.photos.delete(name)
            newPhotos -= name
        }
        draft = if (side == PhotoSide.FRONT) draft.copy(photoFront = null) else draft.copy(photoBack = null)
    }

    fun photoFile(name: String?): File? = name?.let { container.photos.file(it) }?.takeIf { it.exists() }

    // ---------- Speichern ----------

    val valueError: Boolean get() = valueText.isNotBlank() && parseEuroToCents(valueText) == null
    val remainingError: Boolean get() = remainingText.isNotBlank() && parseEuroToCents(remainingText) == null
    val issuerMissing: Boolean get() = draft.needsIssuer && draft.issuer.isBlank()
    val titleMissing: Boolean get() = !draft.needsIssuer && draft.title.isBlank()

    fun save(onSaved: (Long) -> Unit, force: Boolean = false) {
        duplicateWarning = null
        if (issuerMissing || titleMissing) {
            showErrors = true
            message = if (issuerMissing) "Bitte den Händler eintragen – am besten über die Vorschläge."
            else "Bitte eine Bezeichnung eintragen."
            return
        }
        if (valueError || remainingError) {
            message = "Bitte den Betrag prüfen (z. B. 25 oder 25,50)."
            return
        }
        val value = parseEuroToCents(valueText)
        val remaining = parseEuroToCents(remainingText)
        val toSave = draft.copy(
            title = draft.title.trim(),
            issuer = draft.issuer.trim(),
            person = draft.person.trim(),
            valueCents = value,
            remainingCents = remaining?.takeIf { value == null || it != value },
        )
        viewModelScope.launch {
            if (!force) {
                findDuplicate(toSave, container.repository.getAll())?.let {
                    duplicateWarning = it
                    return@launch
                }
            }
            val savedId = container.repository.save(toSave)
            // Nicht recherchiert (offline oder ohne Vorschlag eingetippt)? Im Hintergrund nachholen.
            if (toSave.needsInfoLookup) container.scheduleInfoLookup(savedId)
            saved = true
            onSaved(savedId)
        }
    }

    override fun onCleared() {
        if (!saved) newPhotos.forEach(container.photos::delete)
        pendingScan?.cancel()
        pendingText?.cancel()
        cropRequest?.temp?.delete()
        super.onCleared()
    }

    companion object {
        val CATEGORY_SUGGESTIONS = Category.suggestions.map { it.label }
        val OCCASION_SUGGESTIONS = listOf("Geburtstag", "Weihnachten", "Hochzeit", "Jubiläum", "Dankeschön", "Ostern")
    }
}

val VoucherType.valueLabel: String
    get() = when (this) {
        VoucherType.VALUE -> "Wert in €"
        VoucherType.SERVICE -> "Wert in € (optional)"
        VoucherType.PERSONAL -> "Wert in € (optional)"
    }
