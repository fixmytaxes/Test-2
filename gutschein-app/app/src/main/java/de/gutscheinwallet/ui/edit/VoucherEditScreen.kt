package de.gutscheinwallet.ui.edit

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.automirrored.outlined.TextSnippet
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import de.gutscheinwallet.AppContainer
import de.gutscheinwallet.data.CodeFormat
import de.gutscheinwallet.data.VoucherDirection
import de.gutscheinwallet.data.VoucherType
import de.gutscheinwallet.domain.Category
import de.gutscheinwallet.places.AddressSuggestion
import de.gutscheinwallet.domain.categoryKeyOf
import de.gutscheinwallet.ui.components.CategoryBadge
import de.gutscheinwallet.ui.components.IconPickerDialog
import de.gutscheinwallet.ui.components.LocalIconOverrides
import de.gutscheinwallet.ui.components.color
import de.gutscheinwallet.ui.components.icon
import de.gutscheinwallet.ui.appViewModel
import de.gutscheinwallet.ui.crop.CropScreen
import de.gutscheinwallet.util.formatDe
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoucherEditScreen(
    container: AppContainer,
    id: Long,
    initialDirection: VoucherDirection,
    onDone: (Long) -> Unit,
    onCancel: () -> Unit,
    fromShare: Boolean = false,
    onOpenExisting: (Long) -> Unit = {},
) {
    val vm = appViewModel(key = "edit-$id-$fromShare") { VoucherEditViewModel(container, id, initialDirection, fromShare) }
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val d = vm.draft

    LaunchedEffect(vm.message) {
        vm.message?.let {
            snackbar.showSnackbar(it)
            vm.message = null
        }
    }

    // Kamera-App des Geräts: speichert das Foto in voller Auflösung in unsere Datei
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        vm.onCaptureResult(context, ok)
    }
    var gallerySide by remember { mutableStateOf(PhotoSide.FRONT) }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        vm.onGalleryPicked(context, uri, gallerySide)
    }
    var manualCodeDialog by remember { mutableStateOf(false) }
    var iconPicker by remember { mutableStateOf(false) }
    // Kamera/Galerie sind eigene Apps: bei der Rückkehr nicht erneut sperren
    val external = container.appLock::allowExternal

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (id == 0L) "Neuer Gutschein" else "Gutschein bearbeiten") },
                navigationIcon = {
                    IconButton(onClick = onCancel) { Icon(Icons.Outlined.Close, contentDescription = "Abbrechen") }
                },
                actions = {
                    TextButton(onClick = { vm.save(onDone) }, enabled = vm.loaded) { Text("Speichern") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (!vm.loaded) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                VoucherDirection.entries.forEachIndexed { index, direction ->
                    SegmentedButton(
                        selected = d.direction == direction,
                        onClick = { vm.update { it.copy(direction = direction) } },
                        shape = SegmentedButtonDefaults.itemShape(index, VoucherDirection.entries.size),
                    ) { Text(if (direction == VoucherDirection.RECEIVED) "Erhalten (meiner)" else "Verschenkt") }
                }
            }

            // ---------- Foto & Code ----------
            FormCard("Foto & Code") {
                if (vm.busy) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(if (vm.readingText) "Text und Codes werden erkannt …" else "Foto wird gespeichert …",
                        style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PhotoSide.entries.forEach { side ->
                        PhotoSlot(
                            label = if (side == PhotoSide.FRONT) "Vorderseite" else "Rückseite",
                            file = vm.photoFile(if (side == PhotoSide.FRONT) d.photoFront else d.photoBack),
                            onCamera = { external(10); takePicture.launch(vm.prepareCapture(side)) },
                            onGallery = {
                                external(10)
                                gallerySide = side
                                pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            onRemove = { vm.removePhoto(side) },
                            onCrop = { vm.recrop(context, side) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                if (d.barcodeValue != null && d.barcodeFormat != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.QrCodeScanner, contentDescription = null)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                                Text("${d.barcodeFormat.label} hinterlegt", fontWeight = FontWeight.SemiBold)
                                Text(d.barcodeValue, fontFamily = FontFamily.Monospace, maxLines = 2,
                                    style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton(onClick = vm::removeCode) { Icon(Icons.Outlined.Delete, contentDescription = "Code entfernen") }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { external(5); vm.scanLive(context) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.QrCodeScanner, contentDescription = null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Code live scannen")
                    }
                    TextButton(onClick = { manualCodeDialog = true }) { Text("Manuell") }
                }
                Text(
                    "Tipp: Ein Foto genügt – QR-/Strichcodes werden übernommen und Wert, Code, PIN und " +
                        "Ablaufdatum aus dem Text erkannt (auf dem Gerät, ohne Upload). Du bestätigst, was übernommen " +
                        "wird. Das Originalfoto bleibt jederzeit abrufbar. Fotos und PDFs lassen sich auch aus " +
                        "anderen Apps über „Teilen“ an die Gutschein-Wallet schicken.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // ---------- Was ----------
            FormCard("Gutschein") {
                ChipRow(VoucherType.entries.map { it.label }, selected = d.type.label) { label ->
                    val type = VoucherType.entries.first { it.label == label }
                    vm.update {
                        it.copy(
                            type = type,
                            // persönliche Gutscheine verjähren praktisch nicht relevant -> Automatik aus
                            limitationAuto = if (type == VoucherType.PERSONAL) false else it.limitationAuto,
                            limitationDate = if (type == VoucherType.PERSONAL && it.limitationAuto) null else it.limitationDate,
                        )
                    }
                }
                Text(d.type.hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                MerchantField(vm)
                Field(
                    if (d.needsIssuer) "Bezeichnung (optional)" else "Bezeichnung *",
                    d.title,
                    { v -> vm.update { it.copy(title = v) } },
                    placeholder = if (d.needsIssuer) "z. B. Buchgutschein – sonst wird der Händler angezeigt"
                    else "z. B. Einmal Rasenmähen, Kochabend",
                    isError = vm.showErrors && vm.titleMissing,
                )
                val overrides = LocalIconOverrides.current
                val pictogram = Category.forVoucher(d, overrides)
                OutlinedTextField(
                    value = d.category,
                    onValueChange = { v -> vm.update { it.copy(category = v) } },
                    label = { Text("Kategorie") },
                    placeholder = { Text("z. B. Restaurant, Wellness") },
                    leadingIcon = {
                        CategoryBadge(
                            pictogram,
                            size = 32.dp,
                            modifier = Modifier.clip(RoundedCornerShape(9.dp)).clickable { iconPicker = true },
                        )
                    },
                    supportingText = {
                        Text(
                            if (d.category.isBlank()) "Wird beim Händlervorschlag oft automatisch erkannt. Piktogramm antippen zum Auswählen."
                            else "Piktogramm: ${pictogram.label} – antippen zum Ändern; gilt für alle Gutscheine dieser Kategorie.",
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                val categories by vm.categories.collectAsState()
                CategoryChipRow(
                    (categories + VoucherEditViewModel.CATEGORY_SUGGESTIONS).distinctBy { it.trim().lowercase() },
                    selected = d.category,
                ) { c -> vm.update { it.copy(category = if (it.category.trim().equals(c, ignoreCase = true)) "" else c) } }
            }

            // ---------- Wer ----------
            FormCard(if (d.direction == VoucherDirection.GIFTED) "Für wen?" else "Von wem?") {
                Field(if (d.direction == VoucherDirection.GIFTED) "Beschenkte Person" else "Geschenkt von", d.person,
                    { v -> vm.update { it.copy(person = v) } }, capitalization = KeyboardCapitalization.Words)
                val persons by vm.persons.collectAsState()
                if (persons.isNotEmpty()) {
                    ChipRow(persons.take(12), selected = d.person) { p -> vm.update { it.copy(person = p) } }
                }
                Field("Anlass", d.occasion, { v -> vm.update { it.copy(occasion = v) } })
                ChipRow(VoucherEditViewModel.OCCASION_SUGGESTIONS, selected = d.occasion) { o ->
                    vm.update { it.copy(occasion = if (it.occasion == o) "" else o) }
                }
            }

            // ---------- Wert & Code ----------
            FormCard("Wert & Zugangsdaten") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = vm.valueText,
                        onValueChange = { vm.valueText = it },
                        label = { Text(d.type.valueLabel) },
                        singleLine = true,
                        isError = vm.valueError,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = vm.remainingText,
                        onValueChange = { vm.remainingText = it },
                        label = { Text("Restwert €") },
                        placeholder = { Text("= Wert") },
                        singleLine = true,
                        isError = vm.remainingError,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                }
                Field("Gutscheincode / Nummer", d.code, { v -> vm.update { it.copy(code = v) } }, monospace = true)
                Field("PIN", d.pin, { v -> vm.update { it.copy(pin = v) } }, monospace = true)
            }

            // ---------- Fristen ----------
            FormCard("Fristen & Erinnerung") {
                DateField("Kauf- / Ausstellungsdatum", d.issueDate) { date -> vm.update { it.copy(issueDate = date) } }
                Text(
                    "Maßgeblich für die Verjährung ist der Kauf des Gutscheins – bei Geschenken also das Datum, " +
                        "an dem der Schenkende ihn gekauft hat (meist auf dem Gutschein aufgedruckt).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                DateField("Gültig bis (aufgedruckt)", d.expiryDate) { date -> vm.update { it.copy(expiryDate = date) } }
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Verjährung automatisch berechnen", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            vm.computedLimitation?.let { "Verjährt mit Ablauf des ${it.formatDe()}" }
                                ?: if (d.limitationAuto) "Kaufdatum fehlt" else "3 Jahre ab Ende des Kaufjahres",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = d.limitationAuto, onCheckedChange = { auto -> vm.update { it.copy(limitationAuto = auto) } })
                }
                if (!d.limitationAuto) {
                    DateField("Verjährung (manuell)", d.limitationDate) { date -> vm.update { it.copy(limitationDate = date) } }
                }
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Vor Ablauf erinnern", style = MaterialTheme.typography.bodyLarge)
                        Text("Vorlaufzeiten in den Einstellungen", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = d.remindersEnabled, onCheckedChange = { on -> vm.update { it.copy(remindersEnabled = on) } })
                }
            }

            // ---------- Ort ----------
            FormCard("Wo einlösbar?") {
                AddressField(vm)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Auch online einlösbar", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = d.onlineRedeemable, onCheckedChange = { on -> vm.update { it.copy(onlineRedeemable = on) } })
                }
            }

            // ---------- Händler-Infos (werden automatisch recherchiert) ----------
            if (d.type != VoucherType.PERSONAL || d.issuer.isNotBlank()) {
                FormCard("Infos zum Händler") {
                    InfoStatusLine(vm)
                    Field("Website", d.website, { v -> vm.update { it.copy(website = v) } },
                        keyboardType = KeyboardType.Uri, capitalization = KeyboardCapitalization.None)
                    Field("Telefon", d.phone, { v -> vm.update { it.copy(phone = v) } }, keyboardType = KeyboardType.Phone)
                    OutlinedTextField(
                        value = d.openingHours,
                        onValueChange = { v -> vm.update { it.copy(openingHours = v) } },
                        label = { Text("Öffnungszeiten") },
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = d.companyInfo,
                        onValueChange = { v -> vm.update { it.copy(companyInfo = v) } },
                        label = { Text("Über das Unternehmen") },
                        minLines = 2,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    )
                    if (d.infoSource.isNotBlank()) {
                        Text("Quelle: ${d.infoSource}", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    OutlinedButton(
                        onClick = vm::lookUpCompanyInfo,
                        enabled = d.issuer.isNotBlank() && vm.infoStatus != InfoStatus.SEARCHING,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Outlined.Search, contentDescription = null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Website & Infos online suchen")
                    }
                }
            }

            FormCard("Notizen") {
                OutlinedTextField(
                    value = d.notes,
                    onValueChange = { v -> vm.update { it.copy(notes = v) } },
                    placeholder = { Text("Bedingungen, Ansprechpartner, Ideen …") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
            }

            Button(onClick = { vm.save(onDone) }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text("Speichern")
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (vm.codeChoices.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { vm.codeChoices = emptyList() },
            title = { Text("Mehrere Codes erkannt") },
            text = {
                Column {
                    vm.codeChoices.forEach { code ->
                        ListItem(
                            headlineContent = { Text(code.format.label) },
                            supportingContent = { Text(code.value, fontFamily = FontFamily.Monospace, maxLines = 2) },
                            modifier = Modifier.clickable { vm.applyCode(code) },
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { vm.codeChoices = emptyList() }) { Text("Keinen") } },
        )
    }

    vm.ocrProposal?.takeIf { vm.codeChoices.isEmpty() && vm.cropRequest == null }?.let { proposal ->
        OcrDialog(proposal, onToggle = vm::toggleOcr, onApply = vm::applyOcr, onDismiss = vm::dismissOcr)
    }

    vm.duplicateWarning?.let { match ->
        AlertDialog(
            onDismissRequest = vm::dismissDuplicate,
            icon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null) },
            title = { Text("Schon gespeichert?") },
            text = {
                Text(
                    "Bereits gespeichert: „${match.existing.displayTitle}“" +
                        (if (match.existing.isActive) "" else " (schon eingelöst)") +
                        " – ${match.reason.label}. Vermutlich ist das derselbe Gutschein.",
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.dismissDuplicate(); onOpenExisting(match.existing.id) }) { Text("Vorhandenen öffnen") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = vm::dismissDuplicate) { Text("Abbrechen") }
                    TextButton(onClick = { vm.save(onDone, force = true) }) { Text("Trotzdem speichern") }
                }
            },
        )
    }

    if (iconPicker) {
        val overrides = LocalIconOverrides.current
        val key = categoryKeyOf(d.category)
        IconPickerDialog(
            categoryLabel = d.category.trim().ifEmpty { "neu" },
            current = Category.forVoucher(d, overrides),
            isCustom = key.isNotEmpty() && key in overrides,
            onPick = { vm.choosePictogram(it); if (key.isEmpty()) iconPicker = false },
            onReset = { vm.resetPictogram(); iconPicker = false },
            onDismiss = { iconPicker = false },
        )
    }

    vm.cropRequest?.let { request ->
        val image = remember(request.preview) { request.preview?.asImageBitmap() }
        Dialog(
            onDismissRequest = { vm.finishCrop(null) },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            CropScreen(
                image = image,
                busy = vm.busy,
                onRotate = vm::rotateCrop,
                onApply = { rect -> vm.finishCrop(rect) },
                onSkip = { vm.finishCrop(null) },
                onDiscard = vm::discardCrop,
            )
        }
    }

    if (manualCodeDialog) {
        ManualCodeDialog(
            initial = d.barcodeValue ?: d.code,
            onDismiss = { manualCodeDialog = false },
            onSave = { value, format -> vm.setManualCode(value, format); manualCodeDialog = false },
        )
    }
}

@Composable
private fun FormCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    placeholder: String? = null,
    isError: Boolean = false,
    monospace: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Sentences,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        singleLine = true,
        isError = isError,
        textStyle = if (monospace) MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace)
        else MaterialTheme.typography.bodyLarge,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, capitalization = capitalization),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun CategoryChipRow(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            val category = Category.of(option) ?: Category.OTHER
            FilterChip(
                selected = option.equals(selected.trim(), ignoreCase = true),
                onClick = { onSelect(option) },
                label = { Text(option) },
                leadingIcon = { Icon(category.icon, contentDescription = null, tint = category.color(), modifier = Modifier.size(18.dp)) },
            )
        }
    }
}

@Composable
private fun ChipRow(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            FilterChip(selected = option == selected, onClick = { onSelect(option) }, label = { Text(option) })
        }
    }
}

@Composable
private fun PhotoSlot(
    label: String,
    file: File?,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
    onRemove: () -> Unit,
    onCrop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1.4f)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .clickable(onClick = onCamera),
            contentAlignment = Alignment.Center,
        ) {
            if (file != null) {
                AsyncImage(model = file, contentDescription = label, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(30.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.55f))
                        .clickable(onClick = onRemove),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.Close, contentDescription = "Foto entfernen", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.PhotoCamera, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(label, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Row {
            IconButton(onClick = onCamera) { Icon(Icons.Outlined.PhotoCamera, contentDescription = "$label fotografieren") }
            IconButton(onClick = onGallery) { Icon(Icons.Outlined.Image, contentDescription = "$label aus Galerie") }
            if (file != null) {
                IconButton(onClick = onCrop) { Icon(Icons.Outlined.Crop, contentDescription = "$label zuschneiden") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateField(label: String, date: LocalDate?, onChange: (LocalDate?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedTextField(
            value = date?.formatDe() ?: "",
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            placeholder = { Text("TT.MM.JJJJ") },
            trailingIcon = {
                if (date != null) {
                    IconButton(onClick = { onChange(null) }) { Icon(Icons.Outlined.Close, contentDescription = "Datum entfernen") }
                } else {
                    Icon(Icons.Outlined.CalendarMonth, contentDescription = null)
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        // Fläche über dem Feld (ohne das Löschen-Symbol) öffnet den Kalender
        Box(Modifier.matchParentSize().padding(end = 56.dp).clickable { open = true })
    }
    if (open) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = (date ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    open = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Abbrechen") } },
        ) {
            DatePicker(state = state, title = { Text(label, Modifier.padding(start = 24.dp, top = 16.dp)) })
        }
    }
}

@Composable
private fun MerchantField(vm: VoucherEditViewModel) {
    val d = vm.draft
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            value = d.issuer,
            onValueChange = vm::onMerchantQuery,
            label = { Text(if (d.needsIssuer) "Händler / Geschäft *" else "Händler / Anbieter (optional)") },
            placeholder = { Text("z. B. Thalia Köln, Therme Erding") },
            leadingIcon = { Icon(Icons.Outlined.Storefront, contentDescription = null) },
            trailingIcon = {
                when {
                    vm.searchingMerchant -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    d.issuer.isNotEmpty() -> IconButton(onClick = { vm.onMerchantQuery("") }) {
                        Icon(Icons.Outlined.Close, contentDescription = "Händler löschen")
                    }
                }
            },
            isError = vm.showErrors && vm.issuerMissing,
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = Modifier.fillMaxWidth(),
        )
        SuggestionList(vm.merchantSuggestions, onSelect = vm::selectMerchant)
        val (text, ok) = when {
            vm.showErrors && vm.issuerMissing -> "Pflichtfeld: Name des Händlers eintippen und Vorschlag wählen." to false
            d.hasLocation && d.issuer.isNotBlank() -> "✓ ${listOf(d.issuer, d.address).filter { it.isNotBlank() }.joinToString(" · ")}" to true
            d.issuer.isNotBlank() && vm.merchantSuggestions.isEmpty() && !vm.searchingMerchant && d.issuer.trim().length >= 3 ->
                "Kein passender Vorschlag? Dann Adresse unten eintragen – Website & Infos werden trotzdem gesucht." to false
            else -> "Name und Ort tippen, Vorschlag wählen: Händler, Adresse und Kartenposition werden übernommen " +
                "(${vm.searchProvider})." to false
        }
        Text(text, style = MaterialTheme.typography.bodySmall,
            color = when {
                ok -> MaterialTheme.colorScheme.primary
                vm.showErrors && vm.issuerMissing -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            })
    }
}

@Composable
private fun AddressField(vm: VoucherEditViewModel) {
    val d = vm.draft
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            value = vm.addressQuery,
            onValueChange = vm::onAddressQuery,
            label = { Text("Adresse") },
            placeholder = { Text("Straße, Ort – wird meist schon vom Händler übernommen") },
            leadingIcon = { Icon(Icons.Outlined.Place, contentDescription = null) },
            trailingIcon = {
                when {
                    vm.searchingAddress -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    vm.addressQuery.isNotEmpty() -> IconButton(onClick = vm::clearAddress) {
                        Icon(Icons.Outlined.Close, contentDescription = "Adresse löschen")
                    }
                }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        SuggestionList(vm.addressSuggestions, onSelect = vm::selectAddress)
        val status = when {
            d.hasLocation -> "✓ Wird auf der Karte angezeigt."
            d.address.isNotBlank() -> "Vorschlag auswählen, damit der Gutschein auf der Karte erscheint."
            else -> "Ohne Adresse erscheint der Gutschein nicht auf der Karte (z. B. reine Online-Gutscheine)."
        }
        Text(status, style = MaterialTheme.typography.bodySmall,
            color = if (d.hasLocation) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SuggestionList(suggestions: List<AddressSuggestion>, onSelect: (AddressSuggestion) -> Unit) {
    if (suggestions.isEmpty()) return
    Surface(
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            suggestions.forEach { s ->
                val icon: ImageVector = if (s.isBusiness) Icons.Outlined.Storefront else Icons.Outlined.Place
                ListItem(
                    headlineContent = { Text(s.primary, maxLines = 1) },
                    supportingContent = { if (s.secondary.isNotBlank()) Text(s.secondary, maxLines = 1) },
                    leadingContent = { Icon(icon, contentDescription = null) },
                    modifier = Modifier.clickable { onSelect(s) },
                )
            }
        }
    }
}

@Composable
private fun InfoStatusLine(vm: VoucherEditViewModel) {
    val d = vm.draft
    val text = when (vm.infoStatus) {
        InfoStatus.SEARCHING -> "Suche Website & Infos zu „${d.issuer.trim()}“ …"
        InfoStatus.FOUND -> "✓ Online-Infos ergänzt" + (d.infoSource.takeIf { it.isNotBlank() }?.let { " (Quelle: $it)" } ?: "") +
            ". Bitte kurz prüfen – deine Eingaben haben Vorrang."
        InfoStatus.NOTHING -> "Online nichts Passendes gefunden – Website ggf. selbst eintragen."
        InfoStatus.OFFLINE -> "Gerade keine Verbindung – die Suche wird nach dem Speichern automatisch nachgeholt."
        InfoStatus.IDLE -> when {
            d.issuer.isBlank() -> "Wird automatisch anhand von Händler und Ort recherchiert (OpenStreetMap, Wikidata, Wikipedia)."
            d.website.isBlank() && d.companyInfo.isBlank() ->
                "Leere Felder werden beim Speichern automatisch online ergänzt (Händler + Ort)."
            else -> "Leere Felder werden automatisch online ergänzt; Eingaben bleiben unverändert."
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (vm.infoStatus == InfoStatus.SEARCHING) {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.bodySmall,
            color = if (vm.infoStatus == InfoStatus.FOUND) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ManualCodeDialog(initial: String, onDismiss: () -> Unit, onSave: (String, CodeFormat) -> Unit) {
    var value by remember { mutableStateOf(initial) }
    var format by remember { mutableStateOf(CodeFormat.QR_CODE) }
    val options = listOf(CodeFormat.QR_CODE, CodeFormat.CODE_128, CodeFormat.EAN_13, CodeFormat.PDF_417, CodeFormat.AZTEC)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Code manuell hinterlegen") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Der Inhalt wird als Code angezeigt, den die Kasse scannen kann. Das Format sollte dem Original entsprechen.",
                    style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(value = value, onValueChange = { value = it }, label = { Text("Inhalt") }, singleLine = true)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    options.forEach { f -> FilterChip(selected = f == format, onClick = { format = f }, label = { Text(f.label) }) }
                }
            }
        },
        confirmButton = { TextButton(enabled = value.isNotBlank(), onClick = { onSave(value.trim(), format) }) { Text("Übernehmen") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

@Composable
private fun OcrDialog(
    proposal: OcrProposal,
    onToggle: (OcrField) -> Unit,
    onApply: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.AutoMirrored.Outlined.TextSnippet, contentDescription = null) },
        title = { Text("Erkannt aus ${proposal.source}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "Was soll übernommen werden? Vorausgewählt sind nur leere Felder.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                proposal.items.forEach { item ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onToggle(item.field) }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = item.checked, onCheckedChange = { onToggle(item.field) })
                        Column(Modifier.weight(1f)) {
                            Text(item.field.label, style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                item.value,
                                style = MaterialTheme.typography.bodyLarge,
                                fontFamily = if (item.field == OcrField.CODE || item.field == OcrField.PIN) FontFamily.Monospace else null,
                                maxLines = 2,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onApply, enabled = proposal.items.any { it.checked }) { Text("Übernehmen") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Nichts übernehmen") } },
    )
}
