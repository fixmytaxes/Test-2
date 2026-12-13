package de.gutscheinwallet.ui.detail

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.WindowManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import de.gutscheinwallet.AppContainer
import de.gutscheinwallet.data.Voucher
import de.gutscheinwallet.data.VoucherDirection
import de.gutscheinwallet.data.VoucherRepository
import de.gutscheinwallet.data.VoucherType
import de.gutscheinwallet.domain.personKey
import de.gutscheinwallet.domain.daysUntil
import de.gutscheinwallet.domain.deadlines
import de.gutscheinwallet.scan.BarcodeTools
import de.gutscheinwallet.scan.BarcodeTools.isTwoDimensional
import de.gutscheinwallet.ui.appViewModel
import de.gutscheinwallet.ui.components.DeadlineChip
import de.gutscheinwallet.ui.components.Pill
import de.gutscheinwallet.ui.components.VoucherBadge
import de.gutscheinwallet.ui.components.color
import de.gutscheinwallet.domain.urgency
import de.gutscheinwallet.util.centsToInput
import de.gutscheinwallet.util.formatDe
import de.gutscheinwallet.util.formatEuro
import de.gutscheinwallet.util.parseEuroToCents
import de.gutscheinwallet.util.relativeDays
import de.gutscheinwallet.info.CompanyInfoLookup
import de.gutscheinwallet.info.displayHost
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate

class VoucherDetailViewModel(
    private val repository: VoucherRepository,
    id: Long,
    private val lookup: CompanyInfoLookup = CompanyInfoLookup(),
) : ViewModel() {
    val voucher: StateFlow<Voucher?> =
        repository.observe(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    var researching by mutableStateOf(false)
        private set
    var researchResult by mutableStateOf<String?>(null)
        private set

    /** Fehlende Website/Unternehmensinfos anhand von Händler + Ort online ergänzen. */
    fun research(v: Voucher) {
        if (researching) return
        viewModelScope.launch {
            researching = true
            researchResult = null
            val info = lookup.lookup(v.issuer, CompanyInfoLookup.cityFromAddress(v.address), v.osmRef)
            researching = false
            researchResult = when {
                info == null -> "Keine Verbindung – bitte später erneut versuchen."
                info.isEmpty -> "Online nichts Passendes zu „${v.issuer}“ gefunden."
                else -> {
                    repository.applyCompanyInfo(v.id, info)
                    "Infos ergänzt" + (info.source.takeIf { it.isNotBlank() }?.let { " (Quelle: $it)" } ?: "") + "."
                }
            }
        }
    }

    fun markRedeemed(v: Voucher) = viewModelScope.launch { repository.markRedeemed(v) }
    fun reactivate(v: Voucher) = viewModelScope.launch { repository.reactivate(v) }
    fun updateRemaining(v: Voucher, cents: Long) = viewModelScope.launch { repository.updateRemaining(v, cents) }
    suspend fun delete(v: Voucher) = repository.delete(v)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoucherDetailScreen(
    container: AppContainer,
    id: Long,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onShowPhoto: (String) -> Unit,
    onOpenPerson: (String) -> Unit = {},
) {
    val vm = appViewModel(key = "detail-$id") { VoucherDetailViewModel(container.repository, id, container.companyInfo) }
    val voucher by vm.voucher.collectAsStateWithLifecycle()
    val today = remember { LocalDate.now() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var confirmDelete by remember { mutableStateOf(false) }
    var editRemaining by remember { mutableStateOf(false) }
    var fullscreenCode by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(voucher?.displayTitle ?: "") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Zurück") }
                },
                actions = {
                    IconButton(onClick = onEdit) { Icon(Icons.Outlined.Edit, contentDescription = "Bearbeiten") }
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Outlined.Delete, contentDescription = "Löschen") }
                },
            )
        },
    ) { padding ->
        val v = voucher ?: return@Scaffold
        val photoDir = container.photos.dir
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            HeaderCard(v, today)

            if (v.barcodeValue != null && v.barcodeFormat != null) {
                CodeCard(v, onExpand = { fullscreenCode = true })
            }
            if (v.code.isNotBlank() || v.pin.isNotBlank()) {
                SectionCard {
                    if (v.code.isNotBlank()) CopyRow("Gutscheincode", v.code)
                    if (v.code.isNotBlank() && v.pin.isNotBlank()) HorizontalDivider(Modifier.padding(vertical = 6.dp))
                    if (v.pin.isNotBlank()) CopyRow("PIN", v.pin)
                }
            }

            PhotoSection(v, photoDir, onShowPhoto)

            DeadlineSection(v, today)

            DetailsSection(v, onOpenPerson)

            if (v.address.isNotBlank() || v.website.isNotBlank() || v.onlineRedeemable) {
                LocationSection(v, context)
            }

            CompanySection(v, context, vm.researching, vm.researchResult, onResearch = { vm.research(v) })

            if (v.isActive) {
                Button(onClick = { vm.markRedeemed(v) }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.CheckCircle, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (v.direction == VoucherDirection.GIFTED) "Als eingelöst / erledigt markieren" else "Als eingelöst markieren")
                }
                if (v.valueCents != null) {
                    OutlinedButton(onClick = { editRemaining = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.Savings, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Teilweise eingelöst – Restwert ändern")
                    }
                }
            } else {
                OutlinedButton(onClick = { vm.reactivate(v) }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.Replay, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Wieder aktivieren")
                }
            }
            Spacer(Modifier.height(24.dp))
        }

        if (fullscreenCode) FullscreenCode(v, onDismiss = { fullscreenCode = false })

        if (editRemaining) {
            RemainingDialog(
                voucher = v,
                onDismiss = { editRemaining = false },
                onSave = { cents -> vm.updateRemaining(v, cents); editRemaining = false },
            )
        }

        if (confirmDelete) {
            AlertDialog(
                onDismissRequest = { confirmDelete = false },
                title = { Text("Gutschein löschen?") },
                text = { Text("„${v.displayTitle}“ und die zugehörigen Fotos werden endgültig gelöscht. Tipp: Eingelöste Gutscheine kannst du auch einfach im Archiv lassen.") },
                confirmButton = {
                    TextButton(onClick = {
                        confirmDelete = false
                        scope.launch { vm.delete(v); onBack() }
                    }) { Text("Löschen", color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Abbrechen") } },
            )
        }
    }
}

@Composable
private fun SectionCard(title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            if (title != null) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(8.dp))
            }
            content()
        }
    }
}

@Composable
private fun HeaderCard(v: Voucher, today: LocalDate) {
    val gifted = v.direction == VoucherDirection.GIFTED
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (gifted) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer,
        ),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                VoucherBadge(v, size = 36.dp)
                Spacer(Modifier.width(10.dp))
                Text(
                    listOf(v.category.trim(), v.type.label, v.direction.label).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            Text(v.displayTitle, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            if (v.issuer.isNotBlank() && v.issuer != v.title) {
                Text(v.issuer, style = MaterialTheme.typography.titleMedium)
            }
            v.currentCents?.let { cents ->
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(formatEuro(cents), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                    if (v.remainingCents != null && v.valueCents != null && v.remainingCents != v.valueCents) {
                        Spacer(Modifier.width(8.dp))
                        Text("Rest von ${formatEuro(v.valueCents)}", style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(bottom = 6.dp))
                    }
                }
            }
            DeadlineChip(v, today)
        }
    }
}

@Composable
private fun CodeCard(v: Voucher, onExpand: () -> Unit) {
    val format = v.barcodeFormat ?: return
    val value = v.barcodeValue ?: return
    val bitmap = remember(value, format) { BarcodeTools.render(value, format) }
    SectionCard(title = "${format.label} zum Vorzeigen") {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White)
                .clickable(onClick = onExpand)
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "${format.label}: $value",
                    filterQuality = FilterQuality.None,
                    contentScale = ContentScale.Fit,
                    modifier = if (format.isTwoDimensional) Modifier.size(220.dp) else Modifier.fillMaxWidth().height(110.dp),
                )
            } else {
                Text("Code kann nicht dargestellt werden – bitte das Originalfoto vorzeigen.", color = Color.Black,
                    textAlign = TextAlign.Center)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(value, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium,
            maxLines = 3, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        TextButton(onClick = onExpand, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text("Groß anzeigen (Bildschirm hell)")
        }
    }
}

@Composable
private fun FullscreenCode(v: Voucher, onDismiss: () -> Unit) {
    val format = v.barcodeFormat ?: return
    val value = v.barcodeValue ?: return
    val bitmap = remember(value, format) { BarcodeTools.render(value, format) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        // Display auf volle Helligkeit, damit der Scanner an der Kasse den Code sicher liest
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        DisposableEffect(dialogWindow) {
            dialogWindow?.let { w ->
                w.attributes = w.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL }
            }
            onDispose { }
        }
        Column(
            Modifier
                .fillMaxSize()
                .background(Color.White)
                .clickable(onClick = onDismiss)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(v.displayTitle, color = Color.Black, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(24.dp))
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = value,
                    filterQuality = FilterQuality.None,
                    contentScale = ContentScale.Fit,
                    modifier = if (format.isTwoDimensional) Modifier.fillMaxWidth().aspectRatio(1f)
                    else Modifier.fillMaxWidth().height(180.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(value, color = Color.Black, fontFamily = FontFamily.Monospace, textAlign = TextAlign.Center)
            if (v.pin.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text("PIN: ${v.pin}", color = Color.Black, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(24.dp))
            Text("Tippen zum Schließen", color = Color.Gray, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun CopyRow(label: String, value: String) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium, fontFamily = FontFamily.Monospace)
        }
        IconButton(onClick = { scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(label, value))) } }) {
            Icon(Icons.Outlined.ContentCopy, contentDescription = "$label kopieren")
        }
    }
}

@Composable
private fun PhotoSection(v: Voucher, photoDir: File, onShowPhoto: (String) -> Unit) {
    val front = v.photoFront?.let { File(photoDir, it) }?.takeIf { it.exists() }
    val back = v.photoBack?.let { File(photoDir, it) }?.takeIf { it.exists() }
    if (front == null && back == null) return
    SectionCard(title = "Originalfoto") {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOfNotNull(front?.let { "front" to it }, back?.let { "back" to it }).forEach { (side, file) ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    AsyncImage(
                        model = file,
                        contentDescription = if (side == "front") "Vorderseite" else "Rückseite",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 160.dp)
                            .aspectRatio(1.6f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onShowPhoto(side) },
                    )
                    Text(if (side == "front") "Vorderseite" else "Rückseite", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = { onShowPhoto(if (front != null) "front" else "back") }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Outlined.Image, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Originalbild anzeigen")
        }
    }
}

@Composable
private fun DeadlineSection(v: Voucher, today: LocalDate) {
    SectionCard(title = "Fristen") {
        val deadlines = v.deadlines()
        if (deadlines.isEmpty()) {
            Text("Keine Frist eingetragen.", style = MaterialTheme.typography.bodyMedium)
            if (v.limitationAuto && v.issueDate == null && v.type != VoucherType.PERSONAL) {
                Text("Trage das Kauf- oder Ausstellungsdatum ein, dann berechnet die App die Verjährung automatisch.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        deadlines.forEach { d ->
            val days = daysUntil(d.date, today)
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(d.kind.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(d.date.formatDe(), style = MaterialTheme.typography.titleMedium)
                }
                if (v.isActive) Pill(relativeDays(days), color = v.copy(expiryDate = d.date, limitationDate = null).urgency(today).color())
            }
        }
        if (v.limitationDate != null) {
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.Top) {
                Icon(Icons.Outlined.Info, contentDescription = null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(6.dp))
                Text(
                    if (v.limitationAuto) "Verjährung automatisch berechnet: 3 Jahre ab Ende des Kaufjahres (§§ 195, 199 BGB)." +
                        " Ein kürzeres aufgedrucktes Ablaufdatum ist nicht immer wirksam."
                    else "Verjährung manuell eingetragen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DetailsSection(v: Voucher, onOpenPerson: (String) -> Unit) {
    val rows = buildList {
        if (v.person.isNotBlank()) add((if (v.direction == VoucherDirection.GIFTED) "Verschenkt an" else "Erhalten von") to v.person)
        if (v.occasion.isNotBlank()) add("Anlass" to v.occasion)
        if (v.category.isNotBlank()) add("Kategorie" to v.category)
        v.issueDate?.let { add("Kauf-/Ausstellungsdatum" to it.formatDe()) }
        v.valueCents?.let { add("Nennwert" to formatEuro(it)) }
        v.redeemedDate?.let { add("Eingelöst am" to it.formatDe()) }
    }
    if (rows.isEmpty() && v.notes.isBlank()) return
    SectionCard(title = "Details") {
        rows.forEach { (label, value) ->
            val isPerson = value == v.person && label.startsWith(if (v.direction == VoucherDirection.GIFTED) "Verschenkt" else "Erhalten")
            Row(
                Modifier
                    .fillMaxWidth()
                    .then(if (isPerson) Modifier.clickable { onOpenPerson(personKey(v.person)) } else Modifier)
                    .padding(vertical = 3.dp),
            ) {
                Text(label, Modifier.weight(0.45f), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    if (isPerson) "$value ›" else value,
                    Modifier.weight(0.55f),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isPerson) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Unspecified,
                )
            }
        }
        if (v.notes.isNotBlank()) {
            if (rows.isNotEmpty()) HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text("Notizen", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(v.notes, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun LocationSection(v: Voucher, context: Context) {
    SectionCard(title = "Wo einlösen?") {
        if (v.placeName.isNotBlank()) Text(v.placeName, style = MaterialTheme.typography.titleMedium)
        if (v.address.isNotBlank()) Text(v.address, style = MaterialTheme.typography.bodyMedium)
        if (v.onlineRedeemable) Text("Auch online einlösbar", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (v.address.isNotBlank() || v.hasLocation) {
                OutlinedButton(onClick = {
                    val query = Uri.encode(listOf(v.placeName, v.address).filter { it.isNotBlank() }.joinToString(", "))
                    val uri = if (v.hasLocation) Uri.parse("geo:${v.latitude},${v.longitude}?q=${v.latitude},${v.longitude}($query)")
                    else Uri.parse("geo:0,0?q=$query")
                    context.startSafely(Intent(Intent.ACTION_VIEW, uri))
                }) {
                    Icon(Icons.Outlined.Directions, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Route")
                }
            }
            if (v.website.isNotBlank()) {
                OutlinedButton(onClick = {
                    val url = if (v.website.startsWith("http")) v.website else "https://${v.website}"
                    context.startSafely(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                }) {
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Website")
                }
            }
        }
    }
}

@Composable
private fun CompanySection(
    v: Voucher,
    context: Context,
    researching: Boolean,
    result: String?,
    onResearch: () -> Unit,
) {
    val hasInfo = v.companyInfo.isNotBlank() || v.openingHours.isNotBlank() || v.phone.isNotBlank()
    val canResearch = v.issuer.isNotBlank() && v.type != VoucherType.PERSONAL &&
        (v.website.isBlank() || v.companyInfo.isBlank())
    if (!hasInfo && !canResearch) return
    SectionCard(title = if (v.issuer.isNotBlank()) "Über ${v.issuer}" else "Über das Unternehmen") {
        if (v.companyInfo.isNotBlank()) {
            Text(v.companyInfo, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(6.dp))
        }
        if (v.openingHours.isNotBlank()) InfoRow(Icons.Outlined.Schedule, "Öffnungszeiten", v.openingHours)
        if (v.phone.isNotBlank()) {
            InfoRow(Icons.Outlined.Call, "Telefon", v.phone) {
                context.startSafely(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + v.phone.filter { it.isDigit() || it == '+' })))
            }
        }
        if (v.website.isNotBlank()) {
            InfoRow(Icons.Outlined.Language, "Website", displayHost(v.website)) {
                val url = if (v.website.startsWith("http")) v.website else "https://${v.website}"
                context.startSafely(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }
        }
        if (v.infoSource.isNotBlank()) {
            Text(
                "Quelle: ${v.infoSource}" + if (v.infoSourceUrl.isNotBlank()) " ↗" else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(top = 6.dp)
                    .then(
                        if (v.infoSourceUrl.isNotBlank()) Modifier.clickable {
                            context.startSafely(Intent(Intent.ACTION_VIEW, Uri.parse(v.infoSourceUrl)))
                        } else Modifier,
                    ),
            )
        }
        if (canResearch) {
            OutlinedButton(onClick = onResearch, enabled = !researching, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                if (researching) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Icon(Icons.Outlined.Search, contentDescription = null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (hasInfo) "Fehlende Infos online suchen" else "Website & Infos online suchen")
            }
        }
        result?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun InfoRow(icon: ImageVector, label: String, value: String, onClick: (() -> Unit)? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                color = if (onClick != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun RemainingDialog(voucher: Voucher, onDismiss: () -> Unit, onSave: (Long) -> Unit) {
    var text by remember { mutableStateOf(centsToInput(voucher.currentCents)) }
    val cents = parseEuroToCents(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Restwert") },
        text = {
            Column {
                Text("Wie viel ist auf dem Gutschein noch übrig? Bei 0 € gilt er als eingelöst.")
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Restwert in €") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = text.isNotBlank() && cents == null,
                )
            }
        },
        confirmButton = { TextButton(enabled = cents != null, onClick = { cents?.let(onSave) }) { Text("Speichern") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

private fun Context.startSafely(intent: Intent) {
    try {
        startActivity(intent)
    } catch (_: Exception) {
        // keine passende App installiert
    }
}
