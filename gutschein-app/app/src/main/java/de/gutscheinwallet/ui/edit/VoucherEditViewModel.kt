package de.gutscheinwallet.ui.edit

import android.content.Context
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
import de.gutscheinwallet.data.withComputedLimitation
import de.gutscheinwallet.places.AddressSuggestion
import de.gutscheinwallet.scan.BarcodeTools
import de.gutscheinwallet.scan.ScanResult
import de.gutscheinwallet.scan.ScannedCode
import de.gutscheinwallet.util.centsToInput
import de.gutscheinwallet.util.parseEuroToCents
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate

enum class PhotoSide { FRONT, BACK }

class VoucherEditViewModel(
    private val container: AppContainer,
    private val id: Long,
    initialDirection: VoucherDirection,
) : ViewModel() {

    var draft by mutableStateOf(
        Voucher(
            direction = initialDirection,
            issueDate = LocalDate.now(),
        ),
    )
        private set

    var valueText by mutableStateOf("")
    var remainingText by mutableStateOf("")
    var addressQuery by mutableStateOf("")
        private set
    val suggestions = mutableStateListOf<AddressSuggestion>()
    var searchingAddress by mutableStateOf(false)
        private set

    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
    /** Mehrere Codes auf einem Foto gefunden – Nutzer wählt aus. */
    var codeChoices by mutableStateOf<List<ScannedCode>>(emptyList())
    var loaded by mutableStateOf(id == 0L)
        private set
    /** Pflichtfeld-Fehler erst nach dem ersten Speicherversuch anzeigen. */
    var showErrors by mutableStateOf(false)
        private set

    val categories = container.repository.categories.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val persons = container.repository.persons.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val usesGooglePlaces: Boolean get() = container.addressSearch.usesGooglePlaces

    /** In dieser Bearbeitung neu aufgenommene Fotos (werden bei Abbruch wieder gelöscht). */
    private val newPhotos = mutableSetOf<String>()
    private var saved = false
    private var pendingCapture: Pair<File, PhotoSide>? = null
    private var searchJob: Job? = null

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
    }

    fun update(transform: (Voucher) -> Voucher) {
        draft = transform(draft)
    }

    /** Vorschau der automatisch berechneten Verjährung. */
    val computedLimitation: LocalDate? get() = draft.withComputedLimitation().limitationDate

    // ---------- Fotos & Codes ----------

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
        processPhoto(context, file, side)
    }

    fun onGalleryPicked(context: Context, uri: Uri?, side: PhotoSide) {
        uri ?: return
        viewModelScope.launch {
            val temp = container.photos.copyToTemp(uri)
            if (temp == null) {
                message = "Bild konnte nicht geladen werden."
                return@launch
            }
            processPhoto(context, temp, side)
        }
    }

    private fun processPhoto(context: Context, temp: File, side: PhotoSide) {
        viewModelScope.launch {
            busy = true
            // Zuerst im Originalfoto (volle Auflösung) nach QR-/Strichcodes suchen
            val scan = if (draft.barcodeValue == null || side == PhotoSide.FRONT) {
                BarcodeTools.scanImage(context, temp)
            } else ScanResult.NothingFound
            val name = container.photos.persist(temp)
            busy = false
            if (name == null) {
                message = "Foto konnte nicht gespeichert werden."
                return@launch
            }
            newPhotos += name
            val previous = if (side == PhotoSide.FRONT) draft.photoFront else draft.photoBack
            if (previous != null && previous in newPhotos) {
                container.photos.delete(previous)
                newPhotos -= previous
            }
            draft = if (side == PhotoSide.FRONT) draft.copy(photoFront = name) else draft.copy(photoBack = name)
            handleScan(scan, fromPhoto = true)
        }
    }

    fun scanLive(context: Context) {
        viewModelScope.launch {
            handleScan(BarcodeTools.scanLive(context), fromPhoto = false)
        }
    }

    private fun handleScan(result: ScanResult, fromPhoto: Boolean) {
        when (result) {
            is ScanResult.Found -> if (result.codes.size == 1) applyCode(result.codes.first()) else codeChoices = result.codes
            ScanResult.NothingFound -> if (fromPhoto && draft.barcodeValue == null) {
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
            // Kurze Codes (keine URLs) auch als Gutscheincode übernehmen, falls noch leer
            code = draft.code.ifBlank { if (code.value.length <= 40 && !code.value.contains("://")) code.value else "" },
        )
        message = "${code.format.label} übernommen."
    }

    fun setManualCode(value: String, format: CodeFormat) {
        val renderable = BarcodeTools.render(value, format) != null
        if (!renderable) {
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

    // ---------- Adresse ----------

    fun onAddressQuery(text: String) {
        addressQuery = text
        // Freitext übernehmen, solange kein Vorschlag gewählt ist (Koordinaten verwerfen)
        draft = draft.copy(address = text, latitude = null, longitude = null)
        searchJob?.cancel()
        if (text.trim().length < 3) {
            suggestions.clear()
            return
        }
        searchJob = viewModelScope.launch {
            delay(350) // erst suchen, wenn der Nutzer kurz innehält
            searchingAddress = true
            val result = runCatching { container.addressSearch.suggest(text) }.getOrDefault(emptyList())
            searchingAddress = false
            suggestions.clear()
            suggestions.addAll(result)
        }
    }

    fun selectSuggestion(suggestion: AddressSuggestion) {
        searchJob?.cancel()
        suggestions.clear()
        viewModelScope.launch {
            searchingAddress = true
            val place = container.addressSearch.resolve(suggestion)
            searchingAddress = false
            if (place == null) {
                message = "Ort konnte nicht geladen werden."
                return@launch
            }
            addressQuery = place.address
            draft = draft.copy(
                placeName = place.name.takeIf { it != place.address } ?: "",
                address = place.address,
                latitude = place.latitude,
                longitude = place.longitude,
                website = draft.website.ifBlank { place.website },
                issuer = draft.issuer.ifBlank { place.name.takeIf { it.isNotBlank() && !it.first().isDigit() } ?: "" },
            )
        }
    }

    fun clearAddress() {
        searchJob?.cancel()
        suggestions.clear()
        addressQuery = ""
        draft = draft.copy(address = "", placeName = "", latitude = null, longitude = null)
    }

    // ---------- Speichern ----------

    val valueError: Boolean get() = valueText.isNotBlank() && parseEuroToCents(valueText) == null
    val remainingError: Boolean get() = remainingText.isNotBlank() && parseEuroToCents(remainingText) == null
    val titleMissing: Boolean get() = draft.title.isBlank() && draft.issuer.isBlank()

    fun save(onSaved: (Long) -> Unit) {
        if (titleMissing) {
            showErrors = true
            message = "Bitte eine Bezeichnung oder einen Händler eintragen."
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
            val savedId = container.repository.save(toSave)
            saved = true
            onSaved(savedId)
        }
    }

    override fun onCleared() {
        if (!saved) newPhotos.forEach(container.photos::delete)
        super.onCleared()
    }

    companion object {
        val CATEGORY_SUGGESTIONS = listOf(
            "Shopping", "Restaurant", "Wellness", "Erlebnis", "Reisen", "Kultur", "Sport", "Bücher", "Elektronik", "Tankstelle",
        )
        val OCCASION_SUGGESTIONS = listOf("Geburtstag", "Weihnachten", "Hochzeit", "Jubiläum", "Dankeschön", "Ostern")
    }
}

val VoucherType.valueLabel: String
    get() = when (this) {
        VoucherType.VALUE -> "Wert in €"
        VoucherType.SERVICE -> "Wert in € (optional)"
        VoucherType.PERSONAL -> "Wert in € (optional)"
    }
