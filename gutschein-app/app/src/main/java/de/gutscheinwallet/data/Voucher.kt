package de.gutscheinwallet.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.LocalDate

/** Erhalten (gehört mir) oder verschenkt (habe ich jemandem gegeben). */
enum class VoucherDirection(val label: String) {
    RECEIVED("Erhalten"),
    GIFTED("Verschenkt"),
}

/** Art des Gutscheins. */
enum class VoucherType(val label: String, val hint: String) {
    VALUE("Wertgutschein", "Fester Geldbetrag, z. B. 50 € bei einem Händler"),
    SERVICE("Leistung / Erlebnis", "z. B. Massage, Konzert, Restaurantbesuch"),
    PERSONAL("Persönlich", "Selbst gemachter Gutschein / Versprechen, z. B. „1× Kochen“"),
}

enum class VoucherStatus(val label: String) {
    ACTIVE("Aktiv"),
    REDEEMED("Eingelöst"),
}

/** Strichcode-Typen, die die App erkennen und wieder anzeigen kann. */
enum class CodeFormat(val label: String) {
    QR_CODE("QR-Code"),
    EAN_13("EAN-13"),
    EAN_8("EAN-8"),
    UPC_A("UPC-A"),
    UPC_E("UPC-E"),
    CODE_128("Code 128"),
    CODE_39("Code 39"),
    CODE_93("Code 93"),
    CODABAR("Codabar"),
    ITF("ITF"),
    PDF_417("PDF417"),
    AZTEC("Aztec"),
    DATA_MATRIX("Data Matrix"),
}

@Entity(tableName = "vouchers")
data class Voucher(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val direction: VoucherDirection = VoucherDirection.RECEIVED,
    val type: VoucherType = VoucherType.VALUE,
    /** Bezeichnung, z. B. „Thalia-Gutschein“ oder „Wellness-Wochenende“. */
    val title: String = "",
    /** Händler / Anbieter / Aussteller. */
    val issuer: String = "",
    val category: String = "",
    /** Erhalten: von wem. Verschenkt: an wen. */
    val person: String = "",
    /** Anlass, z. B. Geburtstag, Weihnachten. */
    val occasion: String = "",
    val valueCents: Long? = null,
    val remainingCents: Long? = null,
    val code: String = "",
    val pin: String = "",
    val barcodeValue: String? = null,
    val barcodeFormat: CodeFormat? = null,
    /** Kauf- bzw. Ausstellungsdatum, maßgeblich für die Verjährung. */
    val issueDate: LocalDate? = null,
    /** Aufgedrucktes Ablaufdatum („gültig bis“). */
    val expiryDate: LocalDate? = null,
    /** Datum, an dem der Anspruch verjährt. */
    val limitationDate: LocalDate? = null,
    /** Verjährung automatisch aus dem Kaufdatum berechnen (§§ 195, 199 BGB). */
    val limitationAuto: Boolean = true,
    val placeName: String = "",
    val address: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val website: String = "",
    @ColumnInfo(defaultValue = "") val phone: String = "",
    @ColumnInfo(defaultValue = "") val openingHours: String = "",
    /** Kurzinfo zum Unternehmen (automatisch recherchiert oder selbst eingetragen). */
    @ColumnInfo(defaultValue = "") val companyInfo: String = "",
    /** Quelle der automatisch ergänzten Infos, z. B. „Wikipedia“, mit Link. */
    @ColumnInfo(defaultValue = "") val infoSource: String = "",
    @ColumnInfo(defaultValue = "") val infoSourceUrl: String = "",
    /** OpenStreetMap-Objekt des Geschäfts, z. B. „N123456“ (für die Recherche). */
    @ColumnInfo(defaultValue = "") val osmRef: String = "",
    /** Online-Recherche wurde bereits durchgeführt. */
    @ColumnInfo(defaultValue = "0") val infoLookedUp: Boolean = false,
    val onlineRedeemable: Boolean = false,
    val notes: String = "",
    /** Dateinamen im App-Speicher (Ordner photos/). */
    val photoFront: String? = null,
    val photoBack: String? = null,
    val status: VoucherStatus = VoucherStatus.ACTIVE,
    val redeemedDate: LocalDate? = null,
    val remindersEnabled: Boolean = true,
    /** Für welche Frist (Epoch-Tag) zuletzt erinnert wurde und mit welcher Vorlaufstufe. */
    val notifiedDeadline: Long? = null,
    val notifiedLevel: Int? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val isActive: Boolean get() = status == VoucherStatus.ACTIVE
    val hasLocation: Boolean get() = latitude != null && longitude != null

    /** Für Anzeige: Restwert, sonst Nennwert. */
    val currentCents: Long? get() = remainingCents ?: valueCents

    val displayTitle: String
        get() = title.ifBlank { issuer.ifBlank { "Gutschein" } }

    /** Händler ist Pflicht – außer bei persönlichen Gutscheinen (dort zählt die Bezeichnung). */
    val needsIssuer: Boolean get() = type != VoucherType.PERSONAL
}
