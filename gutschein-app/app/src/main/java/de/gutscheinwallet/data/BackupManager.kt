package de.gutscheinwallet.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Sicherung als ZIP-Datei: gutscheine.json plus alle Fotos. Damit lassen sich die Daten auf ein
 * neues Handy übertragen oder nach einer Neuinstallation wiederherstellen.
 */
class BackupManager(
    private val context: Context,
    private val repository: VoucherRepository,
    private val photos: PhotoStorage,
) {
    suspend fun export(target: Uri): Int = withContext(Dispatchers.IO) {
        val vouchers = repository.getAll()
        val json = JSONObject()
            .put("format", "gutschein-wallet")
            .put("version", 1)
            .put("exportedAt", System.currentTimeMillis())
            .put("vouchers", JSONArray().apply { vouchers.forEach { put(it.toJson()) } })
        context.contentResolver.openOutputStream(target)?.use { raw ->
            ZipOutputStream(raw.buffered()).use { zip ->
                zip.putNextEntry(ZipEntry(JSON_NAME))
                zip.write(json.toString(2).toByteArray())
                zip.closeEntry()
                vouchers.flatMap { listOfNotNull(it.photoFront, it.photoBack) }
                    .distinct()
                    .map(photos::file)
                    .filter(File::exists)
                    .forEach { file ->
                        zip.putNextEntry(ZipEntry("photos/${file.name}"))
                        file.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
            }
        } ?: error("Datei konnte nicht geschrieben werden")
        vouchers.size
    }

    /** Ersetzt alle Gutscheine durch den Inhalt der Sicherung. Rückgabe: Anzahl. */
    suspend fun import(source: Uri): Int = withContext(Dispatchers.IO) {
        var json: JSONObject? = null
        context.contentResolver.openInputStream(source)?.use { raw ->
            ZipInputStream(raw.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    when {
                        entry.name == JSON_NAME -> json = JSONObject(zip.readBytes().decodeToString())
                        entry.name.startsWith("photos/") && !entry.isDirectory -> {
                            val name = File(entry.name).name
                            // nur einfache Dateinamen zulassen (Schutz vor Pfadangaben im ZIP)
                            if (name.matches(Regex("[A-Za-z0-9_.-]+"))) {
                                photos.file(name).outputStream().use { zip.copyTo(it) }
                            }
                        }
                    }
                    zip.closeEntry()
                }
            }
        } ?: error("Datei konnte nicht gelesen werden")
        val root = json ?: error("Keine gültige Gutschein-Sicherung")
        require(root.optString("format") == "gutschein-wallet") { "Keine gültige Gutschein-Sicherung" }
        val array = root.getJSONArray("vouchers")
        val vouchers = (0 until array.length()).map { array.getJSONObject(it).toVoucher() }
        repository.replaceAll(vouchers)
        // Fotos, die zu keinem Gutschein mehr gehören, entfernen
        val referenced = vouchers.flatMap { listOfNotNull(it.photoFront, it.photoBack) }.toSet()
        photos.dir.listFiles()?.filter { it.name !in referenced }?.forEach { it.delete() }
        vouchers.size
    }

    companion object {
        private const val JSON_NAME = "gutscheine.json"
    }
}

private fun Voucher.toJson(): JSONObject = JSONObject()
    .put("direction", direction.name)
    .put("type", type.name)
    .put("title", title)
    .put("issuer", issuer)
    .put("category", category)
    .put("person", person)
    .put("occasion", occasion)
    .putOpt("valueCents", valueCents)
    .putOpt("remainingCents", remainingCents)
    .put("code", code)
    .put("pin", pin)
    .putOpt("barcodeValue", barcodeValue)
    .putOpt("barcodeFormat", barcodeFormat?.name)
    .putOpt("issueDate", issueDate?.toString())
    .putOpt("expiryDate", expiryDate?.toString())
    .putOpt("limitationDate", limitationDate?.toString())
    .put("limitationAuto", limitationAuto)
    .put("placeName", placeName)
    .put("address", address)
    .putOpt("latitude", latitude)
    .putOpt("longitude", longitude)
    .put("website", website)
    .put("phone", phone)
    .put("openingHours", openingHours)
    .put("companyInfo", companyInfo)
    .put("infoSource", infoSource)
    .put("infoSourceUrl", infoSourceUrl)
    .put("osmRef", osmRef)
    .put("infoLookedUp", infoLookedUp)
    .put("onlineRedeemable", onlineRedeemable)
    .put("notes", notes)
    .putOpt("photoFront", photoFront)
    .putOpt("photoBack", photoBack)
    .put("status", status.name)
    .putOpt("redeemedDate", redeemedDate?.toString())
    .put("remindersEnabled", remindersEnabled)
    .put("createdAt", createdAt)
    .put("updatedAt", updatedAt)

private fun JSONObject.str(key: String): String = optString(key, "")
private fun JSONObject.strOrNull(key: String): String? = if (has(key) && !isNull(key)) getString(key) else null
private fun JSONObject.longOrNull(key: String): Long? = if (has(key) && !isNull(key)) getLong(key) else null
private fun JSONObject.doubleOrNull(key: String): Double? = if (has(key) && !isNull(key)) getDouble(key) else null
private fun JSONObject.date(key: String): LocalDate? = strOrNull(key)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

private fun JSONObject.toVoucher(): Voucher = Voucher(
    direction = runCatching { VoucherDirection.valueOf(str("direction")) }.getOrDefault(VoucherDirection.RECEIVED),
    type = runCatching { VoucherType.valueOf(str("type")) }.getOrDefault(VoucherType.VALUE),
    title = str("title"),
    issuer = str("issuer"),
    category = str("category"),
    person = str("person"),
    occasion = str("occasion"),
    valueCents = longOrNull("valueCents"),
    remainingCents = longOrNull("remainingCents"),
    code = str("code"),
    pin = str("pin"),
    barcodeValue = strOrNull("barcodeValue"),
    barcodeFormat = strOrNull("barcodeFormat")?.let { n -> CodeFormat.entries.firstOrNull { it.name == n } },
    issueDate = date("issueDate"),
    expiryDate = date("expiryDate"),
    limitationDate = date("limitationDate"),
    limitationAuto = optBoolean("limitationAuto", true),
    placeName = str("placeName"),
    address = str("address"),
    latitude = doubleOrNull("latitude"),
    longitude = doubleOrNull("longitude"),
    website = str("website"),
    phone = str("phone"),
    openingHours = str("openingHours"),
    companyInfo = str("companyInfo"),
    infoSource = str("infoSource"),
    infoSourceUrl = str("infoSourceUrl"),
    osmRef = str("osmRef"),
    infoLookedUp = optBoolean("infoLookedUp", false),
    onlineRedeemable = optBoolean("onlineRedeemable", false),
    notes = str("notes"),
    photoFront = strOrNull("photoFront"),
    photoBack = strOrNull("photoBack"),
    status = runCatching { VoucherStatus.valueOf(str("status")) }.getOrDefault(VoucherStatus.ACTIVE),
    redeemedDate = date("redeemedDate"),
    remindersEnabled = optBoolean("remindersEnabled", true),
    createdAt = optLong("createdAt", System.currentTimeMillis()),
    updatedAt = optLong("updatedAt", System.currentTimeMillis()),
)
