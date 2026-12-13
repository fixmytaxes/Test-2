package de.gutscheinwallet.ui.summary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.gutscheinwallet.AppContainer
import de.gutscheinwallet.data.Voucher
import de.gutscheinwallet.data.VoucherDirection
import de.gutscheinwallet.domain.Urgency
import de.gutscheinwallet.domain.personSummaries
import de.gutscheinwallet.domain.relevantDeadline
import de.gutscheinwallet.ui.person.personList
import de.gutscheinwallet.domain.urgency
import de.gutscheinwallet.ui.appViewModel
import de.gutscheinwallet.ui.components.EmptyState
import de.gutscheinwallet.ui.components.SectionHeader
import de.gutscheinwallet.ui.components.StatTile
import de.gutscheinwallet.ui.components.CategoryFilterRow
import de.gutscheinwallet.ui.components.VoucherCard
import de.gutscheinwallet.ui.components.LocalIconOverrides
import de.gutscheinwallet.ui.components.categoryOptions
import de.gutscheinwallet.ui.components.withCategory
import de.gutscheinwallet.ui.components.color
import de.gutscheinwallet.ui.list.WalletViewModel
import de.gutscheinwallet.ui.theme.Warning
import de.gutscheinwallet.util.formatEuro
import de.gutscheinwallet.util.monthNameDe
import java.time.LocalDate

private val groups = listOf(
    Urgency.EXPIRED to "Abgelaufen – prüfen, ob noch einlösbar",
    Urgency.CRITICAL to "In den nächsten 30 Tagen",
    Urgency.SOON to "In 1 bis 3 Monaten",
    Urgency.LATER to "Später",
    Urgency.NONE to "Ohne Frist",
)

/** Monatsübersicht: alle aktiven Gutscheine nach Dringlichkeit. Ziel der monatlichen Benachrichtigung. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SummaryScreen(container: AppContainer, onOpen: (Long) -> Unit, onOpenPerson: (String) -> Unit = {}) {
    val vm = appViewModel { WalletViewModel(container.repository) }
    val all by vm.vouchers.collectAsStateWithLifecycle()
    val today = remember { LocalDate.now() }
    var categoryFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var showPersons by rememberSaveable { mutableStateOf(false) }
    val persons = remember(all) { personSummaries(all.orEmpty()) }
    val allActive = all.orEmpty().filter { it.isActive }
    val options = categoryOptions(allActive, LocalIconOverrides.current)
    val category = categoryFilter?.takeIf { key -> options.any { it.key == key } }
    val active = allActive.withCategory(category)
    val received = active.filter { it.direction == VoucherDirection.RECEIVED }
    val gifted = active.filter { it.direction == VoucherDirection.GIFTED }
    val urgentCount = active.count { it.urgency(today) in setOf(Urgency.CRITICAL, Urgency.EXPIRED) }

    Scaffold(topBar = { TopAppBar(title = { Text("Übersicht ${today.monthNameDe()} ${today.year}") }) }) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf(false to "Fristen", true to "Personen (${persons.size})").forEachIndexed { index, (value, label) ->
                        SegmentedButton(
                            selected = showPersons == value,
                            onClick = { showPersons = value },
                            shape = SegmentedButtonDefaults.itemShape(index, 2),
                        ) { Text(label) }
                    }
                }
            }
            if (showPersons) {
                personList(persons, onOpenPerson)
                return@LazyColumn
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile("Guthaben", formatEuro(received.sumOf { it.currentCents ?: 0L }), Modifier.weight(1.2f))
                    StatTile("verschenkt", gifted.size.toString(), Modifier.weight(1f),
                        accent = MaterialTheme.colorScheme.tertiary)
                    StatTile("dringend", urgentCount.toString(), Modifier.weight(0.8f),
                        accent = if (urgentCount > 0) Warning else MaterialTheme.colorScheme.primary)
                }
            }
            item {
                CategoryFilterRow(options, category, onSelect = { categoryFilter = it })
            }
            if (all != null && active.isEmpty()) {
                item {
                    EmptyState(Icons.Outlined.CalendarMonth, "Alles erledigt", "Keine aktiven Gutscheine – nichts verfällt.")
                }
            }
            groups.forEach { (urgency, title) ->
                val list = active.filter { it.urgency(today) == urgency }
                    .sortedWith(compareBy<Voucher> { it.relevantDeadline(today)?.date ?: LocalDate.MAX }.thenBy { it.displayTitle })
                if (list.isNotEmpty()) {
                    item(key = "h-$urgency") { SectionHeader("$title (${list.size})", dotColor = urgency.color()) }
                    items(list, key = { it.id }) { v ->
                        VoucherCard(v, today, onClick = { onOpen(v.id) })
                    }
                }
            }
            item {
                Text(
                    "Zu Beginn jedes Monats erscheint diese Übersicht auch als Benachrichtigung (einstellbar).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}
