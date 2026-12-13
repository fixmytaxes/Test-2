package de.gutscheinwallet.ui.person

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.People
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.gutscheinwallet.AppContainer
import de.gutscheinwallet.data.Voucher
import de.gutscheinwallet.domain.PersonSummary
import de.gutscheinwallet.domain.personSummaries
import de.gutscheinwallet.ui.appViewModel
import de.gutscheinwallet.ui.components.EmptyState
import de.gutscheinwallet.ui.components.SectionHeader
import de.gutscheinwallet.ui.components.StatTile
import de.gutscheinwallet.ui.components.VoucherBadge
import de.gutscheinwallet.ui.components.VoucherCard
import de.gutscheinwallet.ui.list.WalletViewModel
import de.gutscheinwallet.util.formatEuro
import java.time.LocalDate
import kotlin.math.absoluteValue

private val avatarColors = listOf(
    0xFF3F7D6E, 0xFF5B6BBF, 0xFFB5527A, 0xFFC27A2C, 0xFF2F8FB0, 0xFF7A5BBF, 0xFF4E8F3A, 0xFFB04A3F,
)

/** Runder Kreis mit Initialen – Farbe hängt fest am Namen. */
@Composable
fun PersonAvatar(name: String, modifier: Modifier = Modifier, size: Int = 44) {
    val color = Color(avatarColors[name.lowercase().hashCode().absoluteValue % avatarColors.size])
    val initials = name.split(' ', '&', '-').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    Box(
        modifier.size(size.dp).clip(CircleShape).background(color.copy(alpha = if (dark) 0.35f else 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(initials.ifEmpty { "?" }, color = if (dark) Color.White else color, fontWeight = FontWeight.SemiBold,
            style = if (size >= 56) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleSmall)
    }
}

/** Liste aller Personen für die Übersicht. */
fun LazyListScope.personList(persons: List<PersonSummary>, onOpenPerson: (String) -> Unit) {
    if (persons.isEmpty()) {
        item {
            EmptyState(
                Icons.Outlined.People,
                "Noch keine Personen",
                "Trage beim Gutschein ein, von wem er ist oder wem du ihn geschenkt hast – hier entsteht dann " +
                    "ein Überblick pro Person mit Anlässen und bisherigen Geschenken.",
            )
        }
        return
    }
    items(persons, key = { "p-" + it.key }) { person -> PersonCard(person, onClick = { onOpenPerson(person.key) }) }
}

@Composable
private fun PersonCard(person: PersonSummary, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            PersonAvatar(person.name)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(person.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(
                        person.received.size.takeIf { it > 0 }?.let { "$it von" },
                        person.gifted.size.takeIf { it > 0 }?.let { "$it an" },
                        person.occasions.take(2).joinToString(", ").ifEmpty { null },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val open = buildList {
                    if (person.openReceivedCents > 0) add("${formatEuro(person.openReceivedCents)} Guthaben offen")
                    else if (person.activeReceived.isNotEmpty()) add("${person.activeReceived.size} offen")
                    if (person.activeGifted.isNotEmpty()) add("${person.activeGifted.size} verschenkt offen")
                }
                if (open.isNotEmpty()) {
                    Text(open.joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                person.all.distinctBy { it.category.trim().lowercase() + it.type }.take(3).forEach { VoucherBadge(it, size = 28.dp) }
            }
        }
    }
}

/** Detailseite einer Person: offene und frühere Gutscheine in beide Richtungen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonScreen(container: AppContainer, personKey: String, onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val vm = appViewModel { WalletViewModel(container.repository) }
    val all by vm.vouchers.collectAsStateWithLifecycle()
    val person = remember(all, personKey) { personSummaries(all.orEmpty()).firstOrNull { it.key == personKey } }
    val today = remember { LocalDate.now() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(person?.name ?: "Person") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Zurück") }
                },
            )
        },
    ) { padding ->
        if (person == null) {
            if (all != null) EmptyState(Icons.Outlined.People, "Keine Gutscheine", "Zu dieser Person ist nichts gespeichert.",
                Modifier.padding(padding))
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PersonAvatar(person.name, size = 56)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(person.name, style = MaterialTheme.typography.headlineSmall)
                        person.lastDate?.let {
                            Text("Zuletzt: ${it.year}", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile("von ${person.name.firstWord()}", formatEuro(person.receivedCents), Modifier.weight(1f))
                    StatTile("an ${person.name.firstWord()}", formatEuro(person.giftedCents), Modifier.weight(1f),
                        accent = MaterialTheme.colorScheme.tertiary)
                }
            }
            if (person.occasions.isNotEmpty()) {
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        person.occasions.forEach { o ->
                            Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.secondaryContainer) {
                                Text(o, Modifier.padding(horizontal = 12.dp, vertical = 6.dp), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
            if (person.giftedCategories.isNotEmpty()) {
                item {
                    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Lightbulb, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                "Schon verschenkt: ${person.giftedCategories.joinToString(", ")} – hilft bei der nächsten Geschenkidee.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
            section("Offen – an ${person.name} verschenkt", person.activeGifted, today, onOpen)
            section("Offen – von ${person.name} erhalten", person.activeReceived, today, onOpen)
            section("Früher verschenkt", person.gifted.filter { !it.isActive }, today, onOpen)
            section("Früher erhalten", person.received.filter { !it.isActive }, today, onOpen)
        }
    }
}

private fun LazyListScope.section(title: String, list: List<Voucher>, today: LocalDate, onOpen: (Long) -> Unit) {
    if (list.isEmpty()) return
    item(key = "h-$title") { SectionHeader("$title (${list.size})") }
    items(list, key = { "$title-${it.id}" }) { v -> VoucherCard(v, today, onClick = { onOpen(v.id) }) }
}

private fun String.firstWord(): String = trim().split(' ').firstOrNull().orEmpty().ifEmpty { this }
