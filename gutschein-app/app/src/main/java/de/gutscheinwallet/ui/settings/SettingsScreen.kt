package de.gutscheinwallet.ui.settings

import androidx.compose.foundation.layout.width

import androidx.compose.ui.draw.clip

import androidx.compose.foundation.clickable

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import de.gutscheinwallet.AppContainer
import de.gutscheinwallet.BuildConfig
import de.gutscheinwallet.data.AppSettings
import de.gutscheinwallet.data.VoucherDirection
import de.gutscheinwallet.domain.Category
import de.gutscheinwallet.domain.categoryKeyOf
import de.gutscheinwallet.ui.components.CategoryBadge
import de.gutscheinwallet.ui.components.IconPickerDialog
import de.gutscheinwallet.ui.setup.AppLockRow
import de.gutscheinwallet.ui.setup.NearbyRow
import de.gutscheinwallet.ui.setup.rememberSetupStatus
import de.gutscheinwallet.reminders.Notifications
import de.gutscheinwallet.reminders.ReminderWorker
import kotlinx.coroutines.launch
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(container: AppContainer, onOpenSetup: () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val settings by container.settings.settings.collectAsState(initial = AppSettings())
    val repo = container.settings

    // Benachrichtigungs-Status bei jeder Rückkehr in die App neu prüfen
    var canNotify by remember { mutableStateOf(Notifications.canPost(context)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { canNotify = Notifications.canPost(context) }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        canNotify = Notifications.canPost(context)
    }

    var confirmImport by remember { mutableStateOf<android.net.Uri?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val msg = runCatching { container.backup.export(uri) }
                .fold({ "Sicherung mit $it Gutscheinen gespeichert." }, { "Sicherung fehlgeschlagen: ${it.message}" })
            snackbar.showSnackbar(msg)
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        confirmImport = uri
    }
    val setup = rememberSetupStatus()
    val categories by container.repository.categories.collectAsState(initial = emptyList())
    var pickIconFor by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Einstellungen") }) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SettingsCard("Benachrichtigungen") {
                if (canNotify) {
                    Text("✓ Benachrichtigungen sind erlaubt.", color = MaterialTheme.colorScheme.primary)
                } else {
                    Text("Benachrichtigungen sind aus. Ohne sie kann die App nicht an Fristen erinnern.",
                        color = MaterialTheme.colorScheme.error)
                    Button(onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            context.startActivity(
                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                            )
                        }
                    }) { Text("Benachrichtigungen erlauben") }
                    TextButton(onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                        )
                    }) { Text("Android-Einstellungen öffnen") }
                }
                HorizontalDivider()
                Text(
                    when {
                        setup == null -> "Einrichtung wird geprüft …"
                        setup.criticalOk && setup.batteryUnrestricted -> "✓ Erinnerungen kommen auch nach Monaten ohne App-Nutzung an."
                        setup.criticalOk -> "Fast fertig: Für maximale Zuverlässigkeit die Akku-Optimierung ausnehmen."
                        else -> "Android könnte die App bei längerer Nichtnutzung einschränken – bitte prüfen."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (setup?.criticalOk == false) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
                OutlinedButton(onClick = onOpenSetup) { Text("Einrichtung & Berechtigungen prüfen") }
            }

            SettingsCard("Sicherheit") {
                AppLockRow(container, showTimeout = true)
                Text(
                    "Passkeys sind für die Anmeldung bei Online-Diensten gedacht. Die Gutschein-Wallet hat kein Konto " +
                        "und keinen Server – deine Daten bleiben auf dem Gerät. Deshalb entsperrt sie direkt mit " +
                        "Fingerabdruck, Gesicht oder Displaysperre, also genauso, wie ein Passkey auf dem Handy freigegeben wird.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SettingsCard("In der Nähe") {
                NearbyRow(container, showRadius = true)
            }

            SettingsCard("Kategorien & Piktogramme") {
                val overrides = settings.iconOverrides
                val inUse = categories.distinctBy { categoryKeyOf(it) }
                if (inUse.isEmpty()) {
                    Text("Sobald Gutscheine Kategorien haben, kannst du hier jedes Piktogramm anpassen.",
                        style = MaterialTheme.typography.bodyMedium)
                } else {
                    Text("Antippen, um das Piktogramm einer Kategorie zu ändern. Es gilt überall in der App.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    inUse.forEach { label ->
                        val key = categoryKeyOf(label)
                        val category = Category.forText(label, overrides) ?: Category.OTHER
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { pickIconFor = label }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CategoryBadge(category, size = 36.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(label, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    if (key in overrides) "Eigenes Piktogramm: ${category.label}" else "Automatisch: ${category.label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    if (overrides.isNotEmpty()) {
                        TextButton(onClick = { scope.launch { repo.resetIconOverrides() } }) {
                            Text("Alle Piktogramme zurücksetzen")
                        }
                    }
                }
            }

            SettingsCard("Fristerinnerungen") {
                Text("Erinnern, wenn ein Gutschein abläuft oder verjährt – so viele Tage vorher:",
                    style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppSettings.LEAD_DAY_OPTIONS.forEach { days ->
                        val selected = days in settings.leadDays
                        FilterChip(
                            selected = selected,
                            onClick = {
                                val next = if (selected) settings.leadDays - days else settings.leadDays + days
                                scope.launch { repo.setLeadDays(next) }
                            },
                            label = { Text(if (days == 1) "1 Tag" else "$days Tage") },
                        )
                    }
                }
                Text("Zusätzlich am Fristtag selbst und einmal nach Ablauf.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                HorizontalDivider()
                var hour by remember(settings.reminderHour) { mutableFloatStateOf(settings.reminderHour.toFloat()) }
                Text("Uhrzeit: etwa ${hour.toInt()}:00 Uhr", style = MaterialTheme.typography.bodyLarge)
                Slider(
                    value = hour,
                    onValueChange = { hour = it },
                    valueRange = 6f..22f,
                    steps = 15,
                    onValueChangeFinished = {
                        scope.launch {
                            repo.setReminderHour(hour.toInt())
                            ReminderWorker.schedule(context, hour.toInt(), replace = true)
                        }
                    },
                )
            }

            SettingsCard("Monatsübersicht") {
                SwitchRow("Zu Monatsbeginn alle aktiven Gutscheine anzeigen", settings.monthlyEnabled) {
                    scope.launch { repo.setMonthlyEnabled(it) }
                }
                if (settings.monthlyEnabled) {
                    var day by remember(settings.monthlyDay) { mutableIntStateOf(settings.monthlyDay) }
                    Text("Am $day. jedes Monats", style = MaterialTheme.typography.bodyLarge)
                    Slider(
                        value = day.toFloat(),
                        onValueChange = { day = it.toInt() },
                        valueRange = 1f..28f,
                        steps = 26,
                        onValueChangeFinished = { scope.launch { repo.setMonthlyDay(day) } },
                    )
                    SwitchRow("Verschenkte Gutscheine einbeziehen", settings.monthlyIncludesGifted) {
                        scope.launch { repo.setMonthlyIncludesGifted(it) }
                    }
                }
                OutlinedButton(onClick = {
                    scope.launch {
                        val active = container.repository.getActive()
                            .filter { settings.monthlyIncludesGifted || it.direction == VoucherDirection.RECEIVED }
                        val shown = Notifications.showMonthly(context, active, LocalDate.now())
                        if (!shown) snackbar.showSnackbar("Bitte zuerst Benachrichtigungen erlauben.")
                    }
                }) { Text("Monatsübersicht jetzt als Test anzeigen") }
            }

            SettingsCard("Datensicherung") {
                Text(
                    "Alle Gutscheine und Fotos liegen nur auf diesem Gerät (zusätzlich in der automatischen " +
                        "Android-Sicherung, falls aktiviert). Mit einer Sicherungsdatei kannst du alles auf ein neues Handy übertragen.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        container.appLock.allowExternal()
                        exportLauncher.launch("Gutscheine-${LocalDate.now()}.zip")
                    }) { Text("Sichern") }
                    OutlinedButton(onClick = {
                        container.appLock.allowExternal()
                        importLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
                    }) {
                        Text("Wiederherstellen")
                    }
                }
            }

            SettingsCard("Gut zu wissen") {
                Text(
                    "Verjährung: Gutscheine unterliegen in der Regel der regelmäßigen Verjährung von 3 Jahren. " +
                        "Die Frist beginnt am Ende des Jahres, in dem der Gutschein gekauft wurde (§§ 195, 199 BGB). " +
                        "Ein aufgedrucktes, deutlich kürzeres Ablaufdatum ist nicht immer wirksam – nach Ablauf lohnt " +
                        "sich oft trotzdem eine Nachfrage beim Händler.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "Erinnerungen laufen über Android und kommen in der Regel zur eingestellten Uhrzeit, teils mit " +
                        "einigen Minuten Verzögerung. Manche Hersteller beenden Apps im Hintergrund aggressiv – dann " +
                        "unter „Einrichtung & Berechtigungen prüfen“ die Akku-Optimierung ausnehmen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                HorizontalDivider()
                Text(
                    "Karte & Händlersuche: OpenStreetMap (© OpenStreetMap-Mitwirkende), ohne Konto und ohne Schlüssel. " +
                        (if (BuildConfig.MAPS_API_KEY.isBlank()) "Vorschläge über Photon/OpenStreetMap."
                        else "Vorschläge über Google Places (API-Schlüssel hinterlegt)."),
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "Online-Recherche: Zu Händlername und Ort werden Website, Telefon, Öffnungszeiten und eine " +
                        "Kurzbeschreibung bei OpenStreetMap, Wikidata und Wikipedia abgefragt. Dabei werden nur " +
                        "Händlername und Ort übertragen – keine Gutscheindaten.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text("Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    pickIconFor?.let { label ->
        val key = categoryKeyOf(label)
        val overrides = settings.iconOverrides
        IconPickerDialog(
            categoryLabel = label,
            current = Category.forText(label, overrides) ?: Category.OTHER,
            isCustom = key in overrides,
            onPick = { picked ->
                scope.launch { repo.setIconOverride(key, picked.takeIf { it != Category.of(label) }) }
            },
            onReset = {
                scope.launch { repo.setIconOverride(key, null) }
                pickIconFor = null
            },
            onDismiss = { pickIconFor = null },
        )
    }

    confirmImport?.let { uri ->
        AlertDialog(
            onDismissRequest = { confirmImport = null },
            title = { Text("Sicherung wiederherstellen?") },
            text = { Text("Alle aktuell gespeicherten Gutscheine werden durch den Inhalt der Sicherung ersetzt.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmImport = null
                    scope.launch {
                        val msg = runCatching { container.backup.import(uri) }
                            .fold({ "$it Gutscheine wiederhergestellt." }, { "Wiederherstellen fehlgeschlagen: ${it.message}" })
                        snackbar.showSnackbar(msg)
                    }
                }) { Text("Ersetzen") }
            },
            dismissButton = { TextButton(onClick = { confirmImport = null }) { Text("Abbrechen") } },
        )
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable ColumnScope.() -> Unit) {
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
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
