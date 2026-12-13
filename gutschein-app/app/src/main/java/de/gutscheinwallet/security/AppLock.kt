package de.gutscheinwallet.security

import android.content.Context
import android.os.SystemClock
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * App-Sperre: Nach dem Start und nach einer Zeit im Hintergrund muss mit Fingerabdruck,
 * Gesichtserkennung oder der Displaysperre (PIN/Muster/Passwort) des Geräts entsperrt werden.
 * Es wird nichts gespeichert – Android prüft selbst und meldet nur „erfolgreich“ zurück.
 */
class AppLock {

    /** null = noch unbekannt (Einstellungen werden geladen), true = gesperrt. */
    private val _locked = MutableStateFlow<Boolean?>(null)
    val locked: StateFlow<Boolean?> = _locked.asStateFlow()

    @Volatile private var enabled = false
    @Volatile private var timeoutMs = 60_000L
    @Volatile private var backgroundSince = 0L
    @Volatile private var externalUntil = 0L

    /** Aus den Einstellungen; beim ersten Aufruf (App-Start) wird bei aktiver Sperre gesperrt. */
    fun configure(enabled: Boolean, timeoutSeconds: Int) {
        this.enabled = enabled
        timeoutMs = timeoutSeconds * 1000L
        when {
            _locked.value == null -> _locked.value = enabled
            !enabled -> _locked.value = false
        }
    }

    fun onBackground() {
        backgroundSince = SystemClock.elapsedRealtime()
    }

    fun onForeground() {
        if (!enabled) {
            _locked.value = _locked.value?.let { false }
            return
        }
        val now = SystemClock.elapsedRealtime()
        val returningFromOwnAction = externalUntil > now
        externalUntil = 0L
        if (returningFromOwnAction) return
        if (backgroundSince > 0 && now - backgroundSince >= timeoutMs) _locked.value = true
    }

    /**
     * Die App öffnet gleich selbst eine andere App (Kamera, Galerie, Einstellungen …):
     * Bei der Rückkehr innerhalb von [minutes] Minuten nicht erneut sperren.
     */
    fun allowExternal(minutes: Int = 10) {
        externalUntil = SystemClock.elapsedRealtime() + minutes * 60_000L
    }

    fun unlock() {
        _locked.value = false
        backgroundSince = 0L
    }

    companion object {
        /** Fingerabdruck/Gesicht oder – als Ausweichweg – PIN, Muster bzw. Passwort des Geräts. */
        const val AUTHENTICATORS = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

        /** Kann auf diesem Gerät entsperrt werden (Displaysperre eingerichtet)? */
        fun availability(context: Context): Availability =
            when (BiometricManager.from(context).canAuthenticate(AUTHENTICATORS)) {
                BiometricManager.BIOMETRIC_SUCCESS -> Availability.READY
                BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> Availability.NO_SCREEN_LOCK
                else -> Availability.UNSUPPORTED
            }

        /** Zeigt den System-Dialog zum Entsperren. */
        fun authenticate(
            activity: FragmentActivity,
            title: String,
            subtitle: String,
            onSuccess: () -> Unit,
            onError: (String?) -> Unit = {},
        ) {
            val prompt = BiometricPrompt(
                activity,
                ContextCompat.getMainExecutor(activity),
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        val cancelled = errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                            errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                            errorCode == BiometricPrompt.ERROR_CANCELED
                        onError(if (cancelled) null else errString.toString())
                    }
                },
            )
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setAllowedAuthenticators(AUTHENTICATORS)
                .setConfirmationRequired(false)
                .build()
            prompt.authenticate(info)
        }
    }

    enum class Availability { READY, NO_SCREEN_LOCK, UNSUPPORTED }
}
