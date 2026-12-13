package de.gutscheinwallet.nearby

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import de.gutscheinwallet.GutscheinApp
import de.gutscheinwallet.data.AppSettings
import de.gutscheinwallet.data.Voucher
import de.gutscheinwallet.data.VoucherDirection
import de.gutscheinwallet.domain.relevantDeadline
import de.gutscheinwallet.reminders.Notifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.time.LocalDate

/** Zustand der Nähe-Erinnerung für Einstellungen und Einrichtung. */
enum class NearbyStatus(val label: String) {
    OFF("Aus"),
    NEEDS_LOCATION("Standortzugriff fehlt"),
    NEEDS_BACKGROUND("Standort „Immer zulassen“ fehlt"),
    ACTIVE("Aktiv"),
}

/**
 * „In der Nähe“-Erinnerung über Geofences der Google Play-Dienste: Android meldet energiesparend,
 * wenn man den Umkreis eines Geschäfts betritt, für das ein aktiver Gutschein gespeichert ist.
 * Der Standort verlässt dabei nie das Gerät.
 */
object NearbyReminders {
    /** Android erlaubt höchstens 100 Geofences pro App. */
    const val MAX_GEOFENCES = 100

    fun hasForegroundLocation(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun hasBackgroundLocation(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    fun status(context: Context, enabled: Boolean): NearbyStatus = when {
        !enabled -> NearbyStatus.OFF
        !hasForegroundLocation(context) -> NearbyStatus.NEEDS_LOCATION
        !hasBackgroundLocation(context) -> NearbyStatus.NEEDS_BACKGROUND
        else -> NearbyStatus.ACTIVE
    }

    /** Welche Gutscheine überwacht werden: eigene, aktive mit Ort – dringende zuerst. */
    fun candidates(vouchers: List<Voucher>, today: LocalDate = LocalDate.now()): List<Voucher> =
        vouchers.filter { it.isActive && it.direction == VoucherDirection.RECEIVED && it.hasLocation }
            .sortedBy { it.relevantDeadline(today)?.date ?: LocalDate.MAX }
            .take(MAX_GEOFENCES)

    /**
     * Gleicht die registrierten Geofences mit den Gutscheinen ab. Gibt die Anzahl der
     * überwachten Orte zurück, -1 bei einem Fehler (z. B. Standort am Gerät ausgeschaltet).
     */
    @SuppressLint("MissingPermission")
    suspend fun sync(context: Context, vouchers: List<Voucher>, settings: AppSettings): Int {
        val client = LocationServices.getGeofencingClient(context)
        val pending = pendingIntent(context)
        return try {
            client.removeGeofences(pending).await()
            if (status(context, settings.nearbyEnabled) != NearbyStatus.ACTIVE) return 0
            val list = candidates(vouchers)
            if (list.isEmpty()) return 0
            val fences = list.map { v ->
                Geofence.Builder()
                    .setRequestId(v.id.toString())
                    .setCircularRegion(v.latitude!!, v.longitude!!, settings.nearbyRadiusMeters.toFloat())
                    .setExpirationDuration(Geofence.NEVER_EXPIRE)
                    .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_ENTER)
                    .setNotificationResponsiveness(2 * 60 * 1000)
                    .build()
            }
            val request = GeofencingRequest.Builder()
                .setInitialTrigger(0) // nicht sofort melden, wenn man schon dort ist
                .addGeofences(fences)
                .build()
            client.addGeofences(request, pending).await()
            fences.size
        } catch (e: Exception) {
            -1
        }
    }

    private fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, NearbyReceiver::class.java).setAction(ACTION_GEOFENCE)
        // MUTABLE ist für Geofences Pflicht: Die Play-Dienste tragen die Ereignisdaten ein.
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
        return PendingIntent.getBroadcast(context, 7, intent, flags)
    }

    internal const val ACTION_GEOFENCE = "de.gutscheinwallet.GEOFENCE"
}

/** Empfängt „Bereich betreten“ und zeigt höchstens einmal pro Woche und Gutschein einen Hinweis. */
class NearbyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val event = GeofencingEvent.fromIntent(intent) ?: return
        // Fehler, z. B. Standort aus: Geofences werden beim nächsten App-Start neu angelegt
        if (event.hasError()) return
        if (event.geofenceTransition != Geofence.GEOFENCE_TRANSITION_ENTER) return
        val ids = event.triggeringGeofences.orEmpty().mapNotNull { it.requestId.toLongOrNull() }
        if (ids.isEmpty()) return
        val app = context.applicationContext as? GutscheinApp ?: return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                val container = app.container
                val today = LocalDate.now()
                ids.take(3).forEach { id ->
                    val voucher = container.repository.get(id) ?: return@forEach
                    if (!voucher.isActive) return@forEach
                    if (container.settings.claimNearbyNotification(id, today.toEpochDay())) {
                        Notifications.showNearby(context, voucher, today)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }
}

/** Nach Neustart oder Update sind alle Geofences gelöscht – neu anlegen. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val app = context.applicationContext as? GutscheinApp ?: return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                val container = app.container
                NearbyReminders.sync(context, container.repository.getActive(), container.settings.current())
            } finally {
                pending.finish()
            }
        }
    }
}
