package de.gutscheinwallet.ui.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import de.gutscheinwallet.AppContainer
import de.gutscheinwallet.BuildConfig
import de.gutscheinwallet.data.Voucher
import de.gutscheinwallet.data.VoucherDirection
import de.gutscheinwallet.domain.Urgency
import de.gutscheinwallet.domain.urgency
import de.gutscheinwallet.ui.appViewModel
import de.gutscheinwallet.ui.components.EmptyState
import de.gutscheinwallet.ui.components.VoucherCard
import de.gutscheinwallet.ui.list.WalletViewModel
import de.gutscheinwallet.util.formatEuro
import java.time.LocalDate

private val GERMANY_CENTER = LatLng(51.1657, 10.4515)

private enum class MapFilter(val label: String) { ALL("Alle"), RECEIVED("Erhalten"), GIFTED("Verschenkt") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoucherMapScreen(container: AppContainer, onOpen: (Long) -> Unit) {
    val vm = appViewModel { WalletViewModel(container.repository) }
    val all by vm.vouchers.collectAsStateWithLifecycle()
    val today = remember { LocalDate.now() }
    var filter by rememberSaveable { mutableStateOf(MapFilter.ALL) }

    val active = all.orEmpty().filter { it.isActive }.filter {
        when (filter) {
            MapFilter.ALL -> true
            MapFilter.RECEIVED -> it.direction == VoucherDirection.RECEIVED
            MapFilter.GIFTED -> it.direction == VoucherDirection.GIFTED
        }
    }
    val located = active.filter { it.hasLocation }

    Scaffold(topBar = { TopAppBar(title = { Text("Gutschein-Karte") }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MapFilter.entries.forEach { f ->
                    FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label) },
                        colors = FilterChipDefaults.filterChipColors())
                }
            }
            Text(
                "${located.size} von ${active.size} aktiven Gutscheinen mit Ort",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            if (BuildConfig.MAPS_API_KEY.isBlank()) {
                NoKeyPlaceholder(located, today, container, onOpen)
            } else {
                VoucherMap(located, today, onOpen)
            }
        }
    }
}

@Composable
private fun VoucherMap(vouchers: List<Voucher>, today: LocalDate, onOpen: (Long) -> Unit) {
    val camera = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(GERMANY_CENTER, 5.3f)
    }
    var loaded by remember { mutableStateOf(false) }

    // Beim ersten Laden auf alle Gutscheine zoomen (sonst ganz Deutschland zeigen)
    LaunchedEffect(loaded, vouchers.map { it.id }) {
        if (!loaded || vouchers.isEmpty()) return@LaunchedEffect
        runCatching {
            if (vouchers.size == 1) {
                val v = vouchers.first()
                camera.animate(CameraUpdateFactory.newLatLngZoom(LatLng(v.latitude!!, v.longitude!!), 13f))
            } else {
                val bounds = LatLngBounds.builder().apply {
                    vouchers.forEach { include(LatLng(it.latitude!!, it.longitude!!)) }
                }.build()
                camera.animate(CameraUpdateFactory.newLatLngBounds(bounds, 120))
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        GoogleMap(
            modifier = Modifier.fillMaxSize(),
            cameraPositionState = camera,
            uiSettings = MapUiSettings(zoomControlsEnabled = true, mapToolbarEnabled = true),
            onMapLoaded = { loaded = true },
        ) {
            vouchers.forEach { v ->
                key(v.id) {
                    val state = remember(v.latitude, v.longitude) { MarkerState(LatLng(v.latitude!!, v.longitude!!)) }
                    val hue = when {
                        v.urgency(today) in setOf(Urgency.CRITICAL, Urgency.EXPIRED) -> BitmapDescriptorFactory.HUE_ORANGE
                        v.direction == VoucherDirection.GIFTED -> BitmapDescriptorFactory.HUE_AZURE
                        else -> BitmapDescriptorFactory.HUE_GREEN
                    }
                    Marker(
                        state = state,
                        title = v.displayTitle,
                        snippet = listOfNotNull(
                            v.currentCents?.let(::formatEuro),
                            v.placeName.ifBlank { v.address }.takeIf { it.isNotBlank() },
                            "Tippen für Details",
                        ).joinToString(" · "),
                        icon = BitmapDescriptorFactory.defaultMarker(hue),
                        onInfoWindowClick = { onOpen(v.id) },
                    )
                }
            }
        }
        Surface(
            modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
            shape = RoundedCornerShape(12.dp),
            tonalElevation = 3.dp,
            shadowElevation = 3.dp,
        ) {
            Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                Legend("● Erhalten", MaterialTheme.colorScheme.primary)
                Legend("● Verschenkt", MaterialTheme.colorScheme.tertiary)
                Legend("● ≤ 30 Tage / abgelaufen", de.gutscheinwallet.ui.theme.Warning)
            }
        }
    }
}

@Composable
private fun Legend(text: String, color: androidx.compose.ui.graphics.Color) {
    Text(text, color = color, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun NoKeyPlaceholder(vouchers: List<Voucher>, today: LocalDate, container: AppContainer, onOpen: (Long) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                shape = RoundedCornerShape(18.dp),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Karte noch nicht eingerichtet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Für die interaktive Google-Karte und die Geschäftssuche braucht die App einen eigenen " +
                            "Google-Maps-API-Schlüssel. Er wird beim Bauen der App hinterlegt (siehe README). " +
                            "Bis dahin siehst du hier alle Gutscheine mit Ort als Liste – „Route“ in der Detailansicht " +
                            "öffnet trotzdem Google Maps.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
        if (vouchers.isEmpty()) {
            item { EmptyState(Icons.Outlined.Map, "Noch keine Orte", "Wähle beim Erfassen einen Adressvorschlag aus, dann erscheint der Gutschein hier.") }
        }
        items(vouchers.sortedBy { it.address }, key = { it.id }) { v ->
            VoucherCard(v, container.photos.dir, today, onClick = { onOpen(v.id) })
        }
    }
}
