package de.gutscheinwallet.ui.setup

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.content.PackageManagerCompat
import androidx.core.content.UnusedAppRestrictionsConstants
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import de.gutscheinwallet.AppContainer
import de.gutscheinwallet.data.AppSettings
import de.gutscheinwallet.nearby.NearbyReminders
import de.gutscheinwallet.nearby.NearbyStatus
import de.gutscheinwallet.reminders.Notifications
import de.gutscheinwallet.security.AppLock
import de.gutscheinwallet.ui.theme.Warning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/** Ergebnis der Prüfung, ob Android die App bei Nichtnutzung einschränkt. */
enum class Hibernation {
    /** Eingeschränkt: Berechtigungen werden nach Monaten entzogen / App pausiert. */
    ACTIVE_API31, ACTIVE_API30, ACTIVE_BACKPORT,
    OFF, NOT_AVAILABLE, UNKNOWN;

    val ok: Boolean get() = this == OFF || this == NOT_AVAILABLE
}

/** Aktueller Stand aller Punkte – wird bei jeder Rückkehr in die App neu ermittelt. */
data class SetupStatus(
    val notifications: Boolean,
    val hibernation: Hibernation,
    val batteryUnrestricted: Boolean,
    val location: Boolean,
) {
    /** Ohne diese Punkte können Erinnerungen ausbleiben. */
    val criticalOk: Boolean get() = notifications && (hibernation.ok || hibernation == Hibernation.UNKNOWN)
}

suspend fun hibernationStatus(context: Context): Hibernation = suspendCancellableCoroutine { cont ->
    try {
        val future = PackageManagerCompat.getUnusedAppRestrictionsStatus(context)
        future.addListener({
            val value = runCatching { future.get() }.getOrDefault(UnusedAppRestrictionsConstants.ERROR)
            cont.resume(
                when (value) {
                    UnusedAppRestrictionsConstants.API_31 -> Hibernation.ACTIVE_API31
                    UnusedAppRestrictionsConstants.API_30 -> Hibernation.ACTIVE_API30
                    UnusedAppRestrictionsConstants.API_30_BACKPORT -> Hibernation.ACTIVE_BACKPORT
                    UnusedAppRestrictionsConstants.DISABLED -> Hibernation.OFF
                    UnusedAppRestrictionsConstants.FEATURE_NOT_AVAILABLE -> Hibernation.NOT_AVAILABLE
                    else -> Hibernation.UNKNOWN
                },
            )
        }, ContextCompat.getMainExecutor(context))
    } catch (e: Exception) {
        if (cont.isActive) cont.resume(Hibernation.UNKNOWN)
    }
}

fun isBatteryUnrestricted(context: Context): Boolean =
    context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) ?: true

/** Stand der Einrichtung, aktualisiert bei jedem Zurückkehren in die App. */
@Composable
fun rememberSetupStatus(): SetupStatus? {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    val status by produceState<SetupStatus?>(initialValue = null, tick) {
        value = SetupStatus(
            notifications = Notifications.canPost(context),
            hibernation = hibernationStatus(context),
            batteryUnrestricted = isBatteryUnrestricted(context),
            location = NearbyReminders.hasForegroundLocation(context),
        )
    }
    return status
}

fun Context.findFragmentActivity(): FragmentActivity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is FragmentActivity) return c
        c = c.baseContext
    }
    return null
}

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/**
 * Einrichtung beim ersten Start (und jederzeit über die Einstellungen): Berechtigungen und
 * Systemeinstellungen so setzen, dass Erinnerungen auch nach Monaten ohne App-Nutzung ankommen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupScreen(container: AppContainer, firstRun: Boolean, onDone: () -> Unit) {
    val status = rememberSetupStatus()
    val scope = rememberCoroutineScope()
    val finish: () -> Unit = {
        scope.launch {
            container.settings.setOnboardingDone(true)
            container.settings.setSetupBannerDismissed(false)
            // Navigation nur auf dem Main-Thread (DataStore kann auf IO fortsetzen).
            withContext(Dispatchers.Main.immediate) { onDone() }
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (firstRun) "Willkommen" else "Einrichtung & Berechtigungen") },
                navigationIcon = {
                    if (!firstRun) IconButton(onClick = onDone) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Zurück")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                if (firstRun) "Damit dich die Gutschein-Wallet zuverlässig an Fristen, Verjährung und die Monatsübersicht " +
                    "erinnert – auch wenn du die App monatelang nicht öffnest –, richte bitte einmal diese Punkte ein. " +
                    "Du kannst das jederzeit in den Einstellungen nachholen."
                else "Grün = erledigt. Android kann Apps, die länger nicht geöffnet wurden, automatisch einschränken – " +
                    "hier siehst du, ob Erinnerungen trotzdem ankommen.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SetupCard("Wichtig für Erinnerungen") {
                NotificationRow(container, status)
                HibernationRow(container, status)
                BatteryRow(container, status)
            }
            SetupCard("Optional") {
                LocationRow(container, status)
                NearbyRow(container)
                AppLockRow(container)
            }
            Text(
                "Manche Hersteller (z. B. Samsung, Xiaomi, Huawei) haben zusätzliche Energiesparlisten. Falls Erinnerungen " +
                    "trotzdem ausbleiben: In den Akku-Einstellungen des Geräts die Gutschein-Wallet als „Nicht einschränken“ " +
                    "bzw. „Nie in Standby“ eintragen.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = finish, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(if (status?.criticalOk == true || !firstRun) "Fertig" else "Später erledigen")
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SetupCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

private enum class RowState { DONE, TODO, OPTIONAL }

@Composable
private fun SetupRow(
    title: String,
    text: String,
    state: RowState,
    action: String? = null,
    onAction: () -> Unit = {},
    trailing: (@Composable () -> Unit)? = null,
    extra: (@Composable () -> Unit)? = null,
) {
    Row(verticalAlignment = Alignment.Top) {
        val (icon, tint) = when (state) {
            RowState.DONE -> Icons.Outlined.CheckCircle to Color(0xFF2E7D4F)
            RowState.TODO -> Icons.Outlined.ErrorOutline to Warning
            RowState.OPTIONAL -> Icons.Outlined.RadioButtonUnchecked to MaterialTheme.colorScheme.outline
        }
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.padding(top = 2.dp).size(22.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            extra?.invoke()
            if (action != null) {
                FilledTonalButton(onClick = onAction, modifier = Modifier.padding(top = 4.dp)) { Text(action) }
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
fun NotificationRow(container: AppContainer, status: SetupStatus?) {
    val context = LocalContext.current
    var asked by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { asked = true }
    val ok = status?.notifications == true
    SetupRow(
        title = "Benachrichtigungen erlauben",
        text = if (ok) "Erlaubt – Fristen, Verjährung und Monatsübersicht werden angezeigt."
        else "Ohne diese Erlaubnis kann die App nicht an ablaufende Gutscheine erinnern.",
        state = if (ok) RowState.DONE else RowState.TODO,
        action = if (ok) null else "Erlauben",
        onAction = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !asked) {
                request.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                container.appLock.allowExternal()
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        },
    )
}

@Composable
fun HibernationRow(container: AppContainer, status: SetupStatus?) {
    val context = LocalContext.current
    // Laut Android-Dokumentation mit startActivityForResult öffnen
    val open = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
    val h = status?.hibernation ?: Hibernation.UNKNOWN
    val text = when (h) {
        Hibernation.ACTIVE_API31 -> "Android pausiert Apps, die einige Monate nicht geöffnet wurden, und entzieht ihnen " +
            "Berechtigungen – dann kämen keine Erinnerungen mehr. Bitte in den App-Infos „App-Aktivitäten pausieren, " +
            "wenn sie nicht verwendet wird“ ausschalten."
        Hibernation.ACTIVE_API30 -> "Android entzieht Apps nach einigen Monaten ohne Nutzung die Berechtigungen. Bitte in " +
            "den App-Infos unter Berechtigungen „Berechtigungen entfernen, wenn App nicht verwendet wird“ ausschalten."
        Hibernation.ACTIVE_BACKPORT -> "Google Play kann Berechtigungen nicht genutzter Apps entfernen. Bitte unter " +
            "Play Protect „Berechtigungen für nicht verwendete Apps entfernen“ für diese App ausschalten."
        Hibernation.OFF -> "Ausgeschaltet – Berechtigungen und Erinnerungen bleiben auch bei längerer Nichtnutzung erhalten."
        Hibernation.NOT_AVAILABLE -> "Auf diesem Gerät nicht nötig – Android schränkt die App bei Nichtnutzung nicht ein."
        Hibernation.UNKNOWN -> "Bitte in den App-Infos prüfen, dass „App-Aktivitäten pausieren, wenn sie nicht verwendet " +
            "wird“ bzw. „Berechtigungen entfernen“ ausgeschaltet ist."
    }
    SetupRow(
        title = "Bei Nichtnutzung nicht pausieren",
        text = text,
        state = when {
            h.ok -> RowState.DONE
            status == null -> RowState.OPTIONAL
            else -> RowState.TODO
        },
        action = if (h.ok || status == null) null else "Einstellung öffnen",
        onAction = {
            container.appLock.allowExternal()
            val intent = if (h == Hibernation.UNKNOWN) {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
            } else {
                IntentCompat.createManageUnusedAppRestrictionsIntent(context, context.packageName)
            }
            runCatching { open.launch(intent) }.onFailure {
                open.launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
            }
        },
    )
}

@Composable
fun BatteryRow(container: AppContainer, status: SetupStatus?) {
    val context = LocalContext.current
    val ok = status?.batteryUnrestricted == true
    SetupRow(
        title = "Akku-Optimierung ausnehmen (empfohlen)",
        text = if (ok) "Ausgenommen – die tägliche Prüfung der Fristen läuft zuverlässig."
        else "Die tägliche Prüfung läuft kurz im Hintergrund. Manche Geräte verschieben oder stoppen das, wenn die App " +
            "„optimiert“ wird. Der Akkuverbrauch bleibt minimal.",
        state = if (ok) RowState.DONE else RowState.TODO,
        action = if (ok) null else "Ausnahme erlauben",
        onAction = {
            container.appLock.allowExternal()
            val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
            runCatching { context.startActivity(direct) }.onFailure {
                runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
            }
        },
    )
}

@Composable
fun LocationRow(container: AppContainer, status: SetupStatus?) {
    val scope = rememberCoroutineScope()
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        scope.launch { container.resyncNearby() }
    }
    val ok = status?.location == true
    SetupRow(
        title = "Standort",
        text = if (ok) "Erlaubt – die Karte zeigt deinen Standort, Händlervorschläge kommen aus der Nähe."
        else "Für „Mein Standort“ auf der Karte und Händlervorschläge in deiner Nähe. Wird nur auf dem Gerät verwendet.",
        state = if (ok) RowState.DONE else RowState.OPTIONAL,
        action = if (ok) null else "Erlauben",
        onAction = {
            request.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        },
    )
}

/** Erinnerung „in der Nähe“ ein-/ausschalten inkl. Standort „Immer zulassen“. */
@Composable
fun NearbyRow(container: AppContainer, showRadius: Boolean = false) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by container.settings.settings.collectAsState(initial = AppSettings())
    val watched by container.nearbyWatched.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    val status = remember(settings.nearbyEnabled, tick) { NearbyReminders.status(context, settings.nearbyEnabled) }
    var explainBackground by remember { mutableStateOf(false) }
    val background = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        tick++
        scope.launch { container.resyncNearby() }
    }
    val foreground = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        tick++
        if (granted[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
            if (!NearbyReminders.hasBackgroundLocation(context)) explainBackground = true
            else scope.launch { container.resyncNearby() }
        }
    }
    LaunchedEffect(status) {
        if (status == NearbyStatus.ACTIVE) container.resyncNearby()
    }
    val fixPermissions = {
        when {
            !NearbyReminders.hasForegroundLocation(context) -> foreground.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            )
            !NearbyReminders.hasBackgroundLocation(context) -> explainBackground = true
        }
    }
    SetupRow(
        title = "Erinnerung „in der Nähe“",
        text = when (status) {
            NearbyStatus.OFF -> "Hinweis, wenn du an einem Geschäft vorbeikommst, für das du einen Gutschein hast " +
                "(höchstens einmal pro Woche und Gutschein). Energiesparend, der Standort bleibt auf dem Gerät."
            NearbyStatus.ACTIVE -> when (val n = watched) {
                null -> "Aktiv."
                -1 -> "Eingeschaltet, aber Android hat die Überwachung abgelehnt – ist der Standort am Gerät aktiviert?"
                0 -> "Aktiv – noch keine Gutscheine mit Adresse."
                else -> "Aktiv – $n ${if (n == 1) "Geschäft wird" else "Geschäfte werden"} beobachtet (Umkreis ${settings.nearbyRadiusMeters} m)."
            }
            NearbyStatus.NEEDS_LOCATION -> "Dafür braucht die App Zugriff auf den genauen Standort."
            NearbyStatus.NEEDS_BACKGROUND -> "Damit der Hinweis auch bei geschlossener App kommt, den Standortzugriff " +
                "auf „Immer zulassen“ stellen."
        },
        state = when (status) {
            NearbyStatus.ACTIVE -> RowState.DONE
            NearbyStatus.OFF -> RowState.OPTIONAL
            else -> RowState.TODO
        },
        action = if (status == NearbyStatus.NEEDS_LOCATION || status == NearbyStatus.NEEDS_BACKGROUND) "Standort erlauben" else null,
        onAction = fixPermissions,
        trailing = {
            Switch(
                checked = settings.nearbyEnabled,
                onCheckedChange = { on ->
                    scope.launch {
                        container.settings.setNearby(on)
                        if (on) fixPermissions() else container.resyncNearby()
                    }
                },
            )
        },
        extra = if (showRadius && settings.nearbyEnabled) {
            {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AppSettings.NEARBY_RADIUS_OPTIONS.forEach { m ->
                        FilterChip(
                            selected = settings.nearbyRadiusMeters == m,
                            onClick = { scope.launch { container.settings.setNearbyRadius(m) } },
                            label = { Text(if (m >= 1000) "${m / 1000} km" else "$m m") },
                        )
                    }
                }
            }
        } else null,
    )
    if (explainBackground) {
        AlertDialog(
            onDismissRequest = { explainBackground = false },
            title = { Text("Standort „Immer zulassen“") },
            text = {
                Text(
                    "Android meldet das Betreten eines Geschäfts nur, wenn die App den Standort auch im Hintergrund " +
                        "nutzen darf. Im nächsten Schritt bitte „Immer zulassen“ wählen.\n\nDie App fragt den Standort " +
                        "dabei nicht ständig ab: Android prüft energiesparend selbst und weckt die App nur am Geschäft. " +
                        "Es werden keine Standortdaten gespeichert oder versendet.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    explainBackground = false
                    container.appLock.allowExternal()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        background.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                    }
                }) { Text("Weiter") }
            },
            dismissButton = { TextButton(onClick = { explainBackground = false }) { Text("Abbrechen") } },
        )
    }
}

/** App-Sperre per Fingerabdruck / Gesicht / Displaysperre. */
@Composable
fun AppLockRow(container: AppContainer, showTimeout: Boolean = false) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by container.settings.settings.collectAsState(initial = AppSettings())
    val availability = remember { AppLock.availability(context) }
    var error by remember { mutableStateOf<String?>(null) }
    SetupRow(
        title = "App-Sperre",
        text = error ?: when {
            settings.appLockEnabled -> "Aktiv – entsperren mit Fingerabdruck, Gesicht oder der Displaysperre des Geräts."
            availability == AppLock.Availability.NO_SCREEN_LOCK ->
                "Dafür zuerst in den Android-Einstellungen eine Displaysperre (PIN, Muster oder Passwort) einrichten."
            availability == AppLock.Availability.UNSUPPORTED -> "Auf diesem Gerät nicht verfügbar."
            else -> "Schützt Codes und PINs: Beim Öffnen fragt die App nach Fingerabdruck, Gesicht oder Geräte-PIN."
        },
        state = if (settings.appLockEnabled) RowState.DONE else RowState.OPTIONAL,
        trailing = {
            Switch(
                checked = settings.appLockEnabled,
                enabled = settings.appLockEnabled || availability == AppLock.Availability.READY,
                onCheckedChange = { on ->
                    error = null
                    if (!on) {
                        scope.launch { container.settings.setAppLock(false) }
                        return@Switch
                    }
                    val activity = context.findFragmentActivity()
                    if (activity == null) {
                        error = "Die App-Sperre kann hier nicht eingerichtet werden."
                        return@Switch
                    }
                    // Einmal entsperren lassen: bestätigt, dass es funktioniert – so sperrt man sich nicht aus
                    AppLock.authenticate(
                        activity = activity,
                        title = "App-Sperre einschalten",
                        subtitle = "Zur Bestätigung einmal entsperren",
                        onSuccess = { scope.launch { container.settings.setAppLock(true) } },
                        onError = { msg -> error = msg },
                    )
                },
            )
        },
        extra = if (showTimeout && settings.appLockEnabled) {
            {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Erneut sperren nach", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppSettings.LOCK_TIMEOUT_OPTIONS.forEach { sec ->
                            FilterChip(
                                selected = settings.lockTimeoutSeconds == sec,
                                onClick = { scope.launch { container.settings.setLockTimeout(sec) } },
                                label = { Text(if (sec == 0) "sofort" else "${sec / 60} min") },
                            )
                        }
                    }
                }
            }
        } else null,
    )
}

/** Hinweis in der Wallet, wenn Erinnerungen ausbleiben könnten. */
@Composable
fun SetupBanner(onOpen: () -> Unit, onDismiss: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Warning.copy(alpha = 0.14f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = Warning)
                Spacer(Modifier.width(8.dp))
                Text("Erinnerungen könnten ausbleiben", fontWeight = FontWeight.SemiBold)
            }
            Text(
                "Benachrichtigungen sind aus oder Android schränkt die App bei Nichtnutzung ein.",
                style = MaterialTheme.typography.bodySmall,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onOpen) { Text("Jetzt prüfen") }
                TextButton(onClick = onDismiss) { Text("Ausblenden") }
            }
        }
    }
}
