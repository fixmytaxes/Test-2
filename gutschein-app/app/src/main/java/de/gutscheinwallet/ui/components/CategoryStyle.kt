package de.gutscheinwallet.ui.components

import androidx.compose.foundation.background
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Attractions
import androidx.compose.material.icons.outlined.BakeryDining
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Celebration
import androidx.compose.material.icons.outlined.Chair
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Diamond
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.FaceRetouchingNatural
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.Handyman
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.Hotel
import androidx.compose.material.icons.outlined.LocalBar
import androidx.compose.material.icons.outlined.LocalCafe
import androidx.compose.material.icons.outlined.LocalFlorist
import androidx.compose.material.icons.outlined.LocalGasStation
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Pets
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.TheaterComedy
import androidx.compose.material.icons.outlined.Toys
import androidx.compose.material.icons.outlined.Train
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WineBar
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.gutscheinwallet.data.Voucher
import de.gutscheinwallet.domain.Category
import de.gutscheinwallet.domain.categoryKey

/** Piktogramm je Kategorie – überall gleich (Liste, Übersicht, Karte, Filter, Erfassen). */
val Category.icon: ImageVector
    get() = when (this) {
        Category.HAIR -> Icons.Outlined.ContentCut
        Category.BAR -> Icons.Outlined.LocalBar
        Category.WINE -> Icons.Outlined.WineBar
        Category.BAKERY -> Icons.Outlined.BakeryDining
        Category.CAFE -> Icons.Outlined.LocalCafe
        Category.RESTAURANT -> Icons.Outlined.Restaurant
        Category.GROCERY -> Icons.Outlined.ShoppingCart
        Category.WELLNESS -> Icons.Outlined.Spa
        Category.BEAUTY -> Icons.Outlined.FaceRetouchingNatural
        Category.CINEMA -> Icons.Outlined.Movie
        Category.CONCERT -> Icons.Outlined.MusicNote
        Category.CULTURE -> Icons.Outlined.TheaterComedy
        Category.PETS -> Icons.Outlined.Pets
        Category.LEISURE -> Icons.Outlined.Attractions
        Category.EXPERIENCE -> Icons.Outlined.Celebration
        Category.SPORT -> Icons.Outlined.FitnessCenter
        Category.HOTEL -> Icons.Outlined.Hotel
        Category.TRAIN -> Icons.Outlined.Train
        Category.TRAVEL -> Icons.Outlined.Flight
        Category.FUEL -> Icons.Outlined.LocalGasStation
        Category.CAR -> Icons.Outlined.DirectionsCar
        Category.PHOTO -> Icons.Outlined.PhotoCamera
        Category.BOOKS -> Icons.AutoMirrored.Outlined.MenuBook
        Category.GAMING -> Icons.Outlined.SportsEsports
        Category.STREAMING -> Icons.Outlined.Subscriptions
        Category.ELECTRONICS -> Icons.Outlined.Devices
        Category.TOYS -> Icons.Outlined.Toys
        Category.FURNITURE -> Icons.Outlined.Chair
        Category.DIY -> Icons.Outlined.Handyman
        Category.GARDEN -> Icons.Outlined.LocalFlorist
        Category.OPTICS -> Icons.Outlined.Visibility
        Category.JEWELRY -> Icons.Outlined.Diamond
        Category.FASHION -> Icons.Outlined.Checkroom
        Category.EDUCATION -> Icons.Outlined.School
        Category.HEALTH -> Icons.Outlined.HealthAndSafety
        Category.SHOPPING -> Icons.Outlined.ShoppingBag
        Category.GIFT -> Icons.Outlined.CardGiftcard
        Category.PERSONAL -> Icons.Outlined.Favorite
        Category.OTHER -> Icons.Outlined.Sell
    }

/** Zurückhaltende Akzentfarbe je Themenfeld (hell / dunkel). */
private enum class Tone(val light: Long, val dark: Long) {
    TEAL(0xFF0F766E, 0xFF5EEAD4),
    BLUE(0xFF2563EB, 0xFF93C5FD),
    INDIGO(0xFF4F46E5, 0xFFA5B4FC),
    VIOLET(0xFF7C3AED, 0xFFC4B5FD),
    PINK(0xFFDB2777, 0xFFF9A8D4),
    RED(0xFFDC2626, 0xFFFCA5A5),
    ORANGE(0xFFEA580C, 0xFFFDBA74),
    AMBER(0xFFB45309, 0xFFFCD34D),
    GREEN(0xFF15803D, 0xFF86EFAC),
    SKY(0xFF0284C7, 0xFF7DD3FC),
    BROWN(0xFF92400E, 0xFFE0B98A),
    SLATE(0xFF475569, 0xFFCBD5E1),
}

private val Category.tone: Tone
    get() = when (this) {
        Category.RESTAURANT, Category.BAKERY, Category.CAFE, Category.GROCERY -> Tone.ORANGE
        Category.BAR, Category.WINE -> Tone.VIOLET
        Category.WELLNESS, Category.HEALTH -> Tone.TEAL
        Category.BEAUTY, Category.HAIR, Category.TOYS -> Tone.PINK
        Category.CINEMA, Category.CONCERT, Category.CULTURE, Category.PHOTO -> Tone.INDIGO
        Category.LEISURE, Category.EXPERIENCE -> Tone.AMBER
        Category.SPORT, Category.GARDEN -> Tone.GREEN
        Category.HOTEL, Category.TRAVEL, Category.TRAIN -> Tone.SKY
        Category.FUEL, Category.CAR -> Tone.SLATE
        Category.BOOKS, Category.PETS, Category.FURNITURE, Category.DIY -> Tone.BROWN
        Category.GAMING, Category.STREAMING, Category.ELECTRONICS, Category.EDUCATION -> Tone.BLUE
        Category.OPTICS, Category.JEWELRY -> Tone.VIOLET
        Category.FASHION, Category.SHOPPING -> Tone.RED
        Category.GIFT -> Tone.TEAL
        Category.PERSONAL -> Tone.PINK
        Category.OTHER -> Tone.SLATE
    }

@Composable
fun Category.color(): Color {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return Color(if (dark) tone.dark else tone.light)
}

/** Rundes Kästchen mit dem Piktogramm der Kategorie. */
@Composable
fun CategoryBadge(category: Category, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    val color = category.color()
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f))
            .background(color.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(category.icon, contentDescription = category.label, tint = color, modifier = Modifier.size(size * 0.5f))
    }
}

/** Selbst gewählte Piktogramme je Kategorie-Schlüssel (aus den Einstellungen). */
val LocalIconOverrides = staticCompositionLocalOf<Map<String, Category>> { emptyMap() }

@Composable
fun VoucherBadge(voucher: Voucher, modifier: Modifier = Modifier, size: Dp = 48.dp) =
    CategoryBadge(Category.forVoucher(voucher, LocalIconOverrides.current), modifier, size)

/** Eine Kategorie in der Filterleiste. key = "" steht für „ohne Kategorie“. */
data class CategoryOption(val key: String, val label: String, val category: Category, val count: Int)

/** Kategorien der gezeigten Gutscheine – häufigste zuerst, gleiche Schreibweisen zusammengefasst. */
fun categoryOptions(vouchers: List<Voucher>, overrides: Map<String, Category> = emptyMap()): List<CategoryOption> =
    vouchers.groupBy { it.categoryKey }
        .map { (key, list) ->
            val label = if (key.isEmpty()) "Ohne Kategorie"
            else list.groupingBy { it.category.trim() }.eachCount().maxByOrNull { it.value }!!.key
            CategoryOption(
                key = key,
                label = label,
                category = if (key.isEmpty()) Category.OTHER else Category.forText(label, overrides) ?: Category.OTHER,
                count = list.size,
            )
        }
        .sortedWith(compareBy<CategoryOption> { it.key.isEmpty() }.thenByDescending { it.count }.thenBy { it.label.lowercase() })

/** Filtert nach dem gewählten Kategorie-Schlüssel (null = alle). */
fun List<Voucher>.withCategory(key: String?): List<Voucher> = if (key == null) this else filter { it.categoryKey == key }

/**
 * Waagrecht scrollbare Filterleiste: „Alle“ plus je Kategorie ein Chip mit Piktogramm und Anzahl.
 * Erscheint erst, wenn es mindestens zwei Kategorien gibt.
 */
@Composable
fun CategoryFilterRow(
    options: List<CategoryOption>,
    selected: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: Dp = 0.dp,
) {
    if (options.size < 2 && selected == null) return
    Row(
        modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = contentPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilterChip(
            selected = selected == null,
            onClick = { onSelect(null) },
            label = { Text("Alle Kategorien") },
        )
        options.forEach { option ->
            val color = option.category.color()
            FilterChip(
                selected = selected == option.key,
                onClick = { onSelect(if (selected == option.key) null else option.key) },
                label = { Text("${option.label} ${option.count}") },
                leadingIcon = {
                    Icon(option.category.icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
                },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = color.copy(alpha = 0.18f)),
            )
        }
    }
}
