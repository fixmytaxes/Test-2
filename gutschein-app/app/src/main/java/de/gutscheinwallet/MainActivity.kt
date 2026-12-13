package de.gutscheinwallet

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import de.gutscheinwallet.reminders.Notifications
import de.gutscheinwallet.security.AppLock
import de.gutscheinwallet.share.ShareReader
import de.gutscheinwallet.ui.AppRoot
import de.gutscheinwallet.ui.lock.LockScreen
import de.gutscheinwallet.ui.theme.GutscheinTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Ziel, das eine Benachrichtigung oder „Teilen“ öffnen möchte. */
sealed interface DeepLink {
    data class VoucherDetail(val id: Long) : DeepLink
    data object Summary : DeepLink
    /** Neuer Gutschein aus geteiltem Inhalt (liegt in AppContainer.pendingShare). */
    data object FromShare : DeepLink
}

/** FragmentActivity, weil der System-Dialog zum Entsperren (BiometricPrompt) das voraussetzt. */
class MainActivity : FragmentActivity() {

    private val deepLinks = MutableStateFlow<DeepLink?>(null)
    private val container get() = (application as GutscheinApp).container

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handle(intent)
        val container = container
        setContent {
            GutscheinTheme {
                val locked by container.appLock.locked.collectAsState()
                val lockEnabled by remember { container.settings.settings.map { it.appLockEnabled } }
                    .collectAsState(initial = false)
                // Bei aktiver Sperre keine Vorschau des Inhalts in der App-Übersicht (Android 13+)
                LaunchedEffect(lockEnabled) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(!lockEnabled)
                }
                Box(Modifier.fillMaxSize()) {
                    AppRoot(
                        container = container,
                        deepLinks = deepLinks,
                        onDeepLinkHandled = { deepLinks.value = null },
                    )
                    when (locked) {
                        true -> LockScreen { onError ->
                            AppLock.authenticate(
                                activity = this@MainActivity,
                                title = "Gutschein-Wallet entsperren",
                                subtitle = "Fingerabdruck, Gesicht oder Displaysperre",
                                onSuccess = { container.appLock.unlock() },
                                onError = onError,
                            )
                        }
                        null -> Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {}
                        false -> Unit
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        intent ?: return
        if (ShareReader.isShare(intent)) {
            lifecycleScope.launch {
                val content = ShareReader.read(applicationContext, intent, container.photos.dir) ?: return@launch
                container.pendingShare.value = content
                deepLinks.value = DeepLink.FromShare
            }
            return
        }
        val id = intent.getLongExtra(Notifications.EXTRA_VOUCHER_ID, -1L)
        deepLinks.value = when {
            id > 0 -> DeepLink.VoucherDetail(id)
            intent.getStringExtra(Notifications.EXTRA_OPEN) == Notifications.OPEN_SUMMARY -> DeepLink.Summary
            else -> null
        }
    }
}
