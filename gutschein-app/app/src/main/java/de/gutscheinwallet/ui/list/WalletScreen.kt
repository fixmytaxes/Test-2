package de.gutscheinwallet.ui.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Redeem
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Wallet
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import de.gutscheinwallet.AppContainer
import de.gutscheinwallet.data.Voucher
import de.gutscheinwallet.data.VoucherDirection
import de.gutscheinwallet.data.VoucherRepository
import de.gutscheinwallet.domain.Urgency
import de.gutscheinwallet.domain.relevantDeadline
import de.gutscheinwallet.domain.urgency
import de.gutscheinwallet.ui.appViewModel
import de.gutscheinwallet.ui.components.EmptyState
import de.gutscheinwallet.ui.components.StatTile
import de.gutscheinwallet.ui.components.CategoryFilterRow
import de.gutscheinwallet.ui.components.VoucherCard
import de.gutscheinwallet.ui.components.LocalIconOverrides
import de.gutscheinwallet.ui.setup.SetupBanner
import de.gutscheinwallet.ui.setup.rememberSetupStatus
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import de.gutscheinwallet.ui.components.categoryOptions
import de.gutscheinwallet.ui.components.withCategory
import de.gutscheinwallet.ui.theme.Warning
import de.gutscheinwallet.util.formatEuro
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

class WalletViewModel(repository: VoucherRepository) : ViewModel() {
    val vouchers: StateFlow<List<Voucher>?> =
        repository.vouchers.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

enum class SortOrder(val label: String) {
    DEADLINE("Nach Frist"),
    VALUE("Nach Wert"),
    NEWEST("Zuletzt hinzugefügt"),
    NAME("Nach Name"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletScreen(
    container: AppContainer,
    onOpen: (Long) -> Unit,
    onAdd: (VoucherDirection) -> Unit,
    onOpenSetup: () -> Unit = {},
) {
    val vm = appViewModel { WalletViewModel(container.repository) }
    val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = null)
    val setup = rememberSetupStatus()
    val scope = rememberCoroutineScope()
    val showSetupBanner = settings?.let { it.onboardingDone && !it.setupBannerDismissed } == true &&
        setup != null && !setup.criticalOk
    val all by vm.vouchers.collectAsStateWithLifecycle()
    val today = remember { LocalDate.now() }

    var tab by rememberSaveable { mutableStateOf(VoucherDirection.RECEIVED) }
    var showRedeemed by rememberSaveable { mutableStateOf(false) }
    var sort by rememberSaveable { mutableStateOf(SortOrder.DEADLINE) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var sortMenu by remember { mutableStateOf(false) }
    var categoryFilter by rememberSaveable { mutableStateOf<String?>(null) }

    val vouchers = all.orEmpty()
    val ofTab = vouchers.filter { it.direction == tab }
    val options = categoryOptions(ofTab.filter { it.isActive != showRedeemed }, LocalIconOverrides.current)
    // Kategorie aus anderem Reiter/Archiv, die es hier nicht gibt -> wie „Alle“
    val category = categoryFilter?.takeIf { key -> options.any { it.key == key } }
    val active = ofTab.filter { it.isActive }.withCategory(category)
    val shown = ofTab
        .filter { it.isActive != showRedeemed }
        .withCategory(category)
        .filter { v ->
            query.isBlank() || listOf(v.title, v.issuer, v.person, v.category, v.occasion, v.notes, v.address, v.code)
                .any { it.contains(query.trim(), ignoreCase = true) }
        }
        .let { list ->
            when (sort) {
                SortOrder.DEADLINE -> list.sortedWith(
                    compareBy<Voucher> { it.relevantDeadline(today)?.date ?: LocalDate.MAX }.thenBy { it.displayTitle.lowercase() },
                )
                SortOrder.VALUE -> list.sortedByDescending { it.currentCents ?: -1 }
                SortOrder.NEWEST -> list.sortedByDescending { it.createdAt }
                SortOrder.NAME -> list.sortedBy { it.displayTitle.lowercase() }
            }
        }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    if (searching) {
                        TextField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = { Text("Suchen: Händler, Person, Notiz …") },
                            singleLine = true,
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        Text("Meine Gutscheine")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        if (searching) query = ""
                        searching = !searching
                    }) {
                        Icon(if (searching) Icons.Outlined.Close else Icons.Outlined.Search, contentDescription = "Suchen")
                    }
                    IconButton(onClick = { sortMenu = true }) {
                        Icon(Icons.AutoMirrored.Outlined.Sort, contentDescription = "Sortieren")
                    }
                    DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                        SortOrder.entries.forEach { order ->
                            DropdownMenuItem(
                                text = { Text((if (order == sort) "✓ " else "    ") + order.label) },
                                onClick = { sort = order; sortMenu = false },
                            )
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onAdd(tab) },
                icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                text = { Text(if (tab == VoucherDirection.RECEIVED) "Gutschein" else "Verschenkt") },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (showSetupBanner) {
                item(key = "setup-banner") {
                    SetupBanner(
                        onOpen = onOpenSetup,
                        onDismiss = { scope.launch { container.settings.setSetupBannerDismissed(true) } },
                    )
                }
            }
            item {
                PrimaryTabRow(selectedTabIndex = tab.ordinal, containerColor = Color.Transparent) {
                    VoucherDirection.entries.forEach { d ->
                        val count = vouchers.count { it.direction == d && it.isActive }
                        Tab(
                            selected = tab == d,
                            onClick = { tab = d },
                            text = { Text("${d.label} ($count)") },
                        )
                    }
                }
            }
            item {
                val received = tab == VoucherDirection.RECEIVED
                val total = active.sumOf { it.currentCents ?: 0L }
                val urgent = active.count { it.urgency(today) in setOf(Urgency.CRITICAL, Urgency.EXPIRED) }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    StatTile(if (received) "Guthaben" else "Wert verschenkt", formatEuro(total), Modifier.weight(1f))
                    StatTile("aktiv", active.size.toString(), Modifier.weight(0.7f))
                    StatTile("≤ 30 Tage", urgent.toString(), Modifier.weight(0.8f),
                        accent = if (urgent > 0) Warning else MaterialTheme.colorScheme.primary)
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(selected = !showRedeemed, onClick = { showRedeemed = false }, label = { Text("Aktiv") })
                    FilterChip(selected = showRedeemed, onClick = { showRedeemed = true }, label = { Text("Eingelöst") })
                    Spacer(Modifier.weight(1f))
                    Text(sort.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                CategoryFilterRow(options, category, onSelect = { categoryFilter = it })
            }
            if (all != null && shown.isEmpty()) {
                item {
                    when {
                        query.isNotBlank() -> EmptyState(Icons.Outlined.Search, "Nichts gefunden", "Kein Gutschein passt zu „$query“.")
                        category != null -> EmptyState(Icons.Outlined.Search, "Nichts in dieser Kategorie", "Tippe auf „Alle Kategorien“.")
                        showRedeemed -> EmptyState(Icons.Outlined.Redeem, "Noch nichts eingelöst", "Eingelöste Gutscheine landen hier im Archiv.")
                        tab == VoucherDirection.RECEIVED -> EmptyState(
                            Icons.Outlined.Wallet, "Dein Wallet ist leer",
                            "Tippe auf „+ Gutschein“, fotografiere den Gutschein und trage Wert, Frist und Ort ein.",
                        )
                        else -> EmptyState(
                            Icons.Outlined.Redeem, "Keine verschenkten Gutscheine",
                            "Halte fest, wem du was geschenkt hast – auch selbst gemachte Gutscheine, die du noch einlösen musst.",
                        )
                    }
                }
            }
            items(shown, key = { it.id }) { voucher ->
                VoucherCard(voucher, today, onClick = { onOpen(voucher.id) })
            }
            item { Spacer(Modifier.height(8.dp)) }
        }
    }
}
