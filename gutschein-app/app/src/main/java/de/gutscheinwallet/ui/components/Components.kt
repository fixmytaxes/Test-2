package de.gutscheinwallet.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Celebration
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Redeem
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import de.gutscheinwallet.data.Voucher
import de.gutscheinwallet.data.VoucherDirection
import de.gutscheinwallet.data.VoucherType
import de.gutscheinwallet.domain.Urgency
import de.gutscheinwallet.domain.daysUntil
import de.gutscheinwallet.domain.relevantDeadline
import de.gutscheinwallet.domain.urgency
import de.gutscheinwallet.ui.theme.Calm
import de.gutscheinwallet.ui.theme.Danger
import de.gutscheinwallet.ui.theme.Warning
import de.gutscheinwallet.util.formatDe
import de.gutscheinwallet.util.formatEuro
import de.gutscheinwallet.util.relativeDays
import java.io.File
import java.time.LocalDate

fun Urgency.color(): Color = when (this) {
    Urgency.EXPIRED -> Danger
    Urgency.CRITICAL -> Warning
    Urgency.SOON -> Color(0xFFCA8A04)
    Urgency.LATER -> Calm
    Urgency.NONE -> Color.Gray
}

fun VoucherType.icon(): ImageVector = when (this) {
    VoucherType.VALUE -> Icons.Outlined.CardGiftcard
    VoucherType.SERVICE -> Icons.Outlined.Celebration
    VoucherType.PERSONAL -> Icons.Outlined.Favorite
}

/** Farbiger Hinweis zur nächsten Frist, z. B. „noch 12 Tage“. */
@Composable
fun DeadlineChip(voucher: Voucher, today: LocalDate, modifier: Modifier = Modifier) {
    if (!voucher.isActive) {
        Pill(
            text = "Eingelöst" + (voucher.redeemedDate?.let { " am ${it.formatDe()}" } ?: ""),
            color = MaterialTheme.colorScheme.outline,
            modifier = modifier,
        )
        return
    }
    val deadline = voucher.relevantDeadline(today)
    if (deadline == null) {
        Pill(text = "ohne Frist", color = MaterialTheme.colorScheme.outline, modifier = modifier)
        return
    }
    val days = daysUntil(deadline.date, today)
    Pill(
        text = if (days < 0) "abgelaufen am ${deadline.date.formatDe()}" else "${relativeDays(days)} · ${deadline.date.formatDe()}",
        color = voucher.urgency(today).color(),
        modifier = modifier,
    )
}

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        color = color.copy(alpha = 0.14f),
        contentColor = color,
        shape = RoundedCornerShape(50),
        modifier = modifier,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun VoucherCard(
    voucher: Voucher,
    photoDir: File,
    today: LocalDate,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val gifted = voucher.direction == VoucherDirection.GIFTED
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        shape = RoundedCornerShape(18.dp),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            val photo = voucher.photoFront?.let { File(photoDir, it) }?.takeIf { it.exists() }
            Box(
                Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (gifted) MaterialTheme.colorScheme.tertiaryContainer
                        else MaterialTheme.colorScheme.primaryContainer,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (photo != null) {
                    AsyncImage(
                        model = photo,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(56.dp),
                    )
                } else {
                    Icon(
                        voucher.type.icon(),
                        contentDescription = null,
                        tint = if (gifted) MaterialTheme.colorScheme.onTertiaryContainer
                        else MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    voucher.displayTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textDecoration = if (voucher.isActive) null else TextDecoration.LineThrough,
                )
                val subtitle = listOfNotNull(
                    voucher.issuer.takeIf { it.isNotBlank() && it != voucher.title },
                    voucher.person.takeIf { it.isNotBlank() }?.let { if (gifted) "für $it" else "von $it" },
                ).joinToString(" · ")
                if (subtitle.isNotBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                DeadlineChip(voucher, today)
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                voucher.currentCents?.let {
                    Text(
                        formatEuro(it),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    if (voucher.remainingCents != null && voucher.valueCents != null && voucher.remainingCents != voucher.valueCents) {
                        Text(
                            "von ${formatEuro(voucher.valueCents)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    val tint = MaterialTheme.colorScheme.onSurfaceVariant
                    if (voucher.barcodeValue != null) {
                        Icon(Icons.Outlined.QrCode2, contentDescription = "Code hinterlegt", Modifier.size(18.dp), tint = tint)
                    }
                    if (voucher.hasLocation) {
                        Icon(Icons.Outlined.Place, contentDescription = "Ort hinterlegt", Modifier.size(18.dp), tint = tint)
                    }
                    if (gifted) {
                        Icon(Icons.Outlined.Redeem, contentDescription = "Verschenkt", Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.tertiary)
                    }
                }
            }
        }
    }
}

/** Kleine Statistik-Kachel. */
@Composable
fun StatTile(label: String, value: String, modifier: Modifier = Modifier, accent: Color = MaterialTheme.colorScheme.primary) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = accent, maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier, dotColor: Color? = null) {
    Row(modifier.padding(top = 12.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (dotColor != null) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(dotColor))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, text: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, contentDescription = null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
fun ClickableRow(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().clickable(onClick = onClick)) { content() }
}
