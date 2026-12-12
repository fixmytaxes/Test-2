package de.gutscheinwallet

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import kotlinx.coroutines.flow.MutableStateFlow
import de.gutscheinwallet.reminders.Notifications
import de.gutscheinwallet.ui.AppRoot
import de.gutscheinwallet.ui.theme.GutscheinTheme

/** Ziel, das eine Benachrichtigung öffnen möchte. */
sealed interface DeepLink {
    data class VoucherDetail(val id: Long) : DeepLink
    data object Summary : DeepLink
}

class MainActivity : ComponentActivity() {

    private val deepLinks = MutableStateFlow<DeepLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handle(intent)
        val container = (application as GutscheinApp).container
        setContent {
            GutscheinTheme {
                AppRoot(
                    container = container,
                    deepLinks = deepLinks,
                    onDeepLinkHandled = { deepLinks.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        intent ?: return
        val id = intent.getLongExtra(Notifications.EXTRA_VOUCHER_ID, -1L)
        deepLinks.value = when {
            id > 0 -> DeepLink.VoucherDetail(id)
            intent.getStringExtra(Notifications.EXTRA_OPEN) == Notifications.OPEN_SUMMARY -> DeepLink.Summary
            else -> null
        }
    }
}
