package de.gutscheinwallet.info

import org.json.JSONArray
import org.json.JSONObject

/**
 * Auswertung der Antworten freier Webdienste. Reine Funktionen ohne Netzwerk, damit sie sich
 * mit Beispielantworten testen lassen.
 */

/** Ein Treffer der Ortssuche (Photon / OpenStreetMap). */
data class PlaceHit(
    val name: String,
    val street: String,
    val houseNumber: String,
    val postcode: String,
    val city: String,
    val latitude: Double,
    val longitude: Double,
    /** z. B. „N123456“ */
    val osmRef: String,
    val osmKey: String,
    val osmValue: String,
) {
    /** Geschäft, Restaurant, Freizeiteinrichtung … – also ein möglicher Händler. */
    val isBusiness: Boolean
        get() = name.isNotBlank() && osmKey in BUSINESS_KEYS

    val streetLine: String get() = listOf(street, houseNumber).filter { it.isNotBlank() }.joinToString(" ")
    val cityLine: String get() = listOf(postcode, city).filter { it.isNotBlank() }.joinToString(" ")
    val address: String get() = listOf(streetLine, cityLine).filter { it.isNotBlank() }.joinToString(", ")

    companion object {
        val BUSINESS_KEYS = setOf("shop", "amenity", "tourism", "leisure", "office", "craft", "healthcare", "club", "sport")
    }
}

/** Photon-GeoJSON (https://photon.komoot.io) → Treffer. */
fun parsePhoton(json: String): List<PlaceHit> {
    val features = JSONObject(json).optJSONArray("features") ?: return emptyList()
    return (0 until features.length()).mapNotNull { i ->
        val feature = features.optJSONObject(i) ?: return@mapNotNull null
        val p = feature.optJSONObject("properties") ?: return@mapNotNull null
        val coords = feature.optJSONObject("geometry")?.optJSONArray("coordinates") ?: return@mapNotNull null
        if (coords.length() < 2) return@mapNotNull null
        val type = p.optString("osm_type")
        val id = p.optLong("osm_id", 0)
        PlaceHit(
            name = p.optString("name"),
            street = p.optString("street"),
            houseNumber = p.optString("housenumber"),
            postcode = p.optString("postcode"),
            city = p.optString("city").ifBlank { p.optString("town").ifBlank { p.optString("village") } },
            latitude = coords.getDouble(1),
            longitude = coords.getDouble(0),
            osmRef = if (type.isNotBlank() && id != 0L) "$type$id" else "",
            osmKey = p.optString("osm_key"),
            osmValue = p.optString("osm_value"),
        )
    }
}

/** Zusatzangaben eines OpenStreetMap-Objekts (Nominatim mit extratags=1). */
data class OsmDetails(
    val name: String = "",
    val website: String = "",
    val phone: String = "",
    val openingHours: String = "",
    val wikidata: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val address: String = "",
    /** OSM-Hauptschlüssel und Wert, z. B. shop / books */
    val osmKey: String = "",
    val osmValue: String = "",
)

/** Erstes Ergebnis einer Nominatim-Antwort (lookup oder search, format=jsonv2). */
fun parseNominatim(json: String): OsmDetails? {
    val array = JSONArray(json)
    if (array.length() == 0) return null
    val o = array.getJSONObject(0)
    val tags = o.optJSONObject("extratags") ?: JSONObject()
    fun tag(vararg keys: String) = keys.firstNotNullOfOrNull { k -> tags.optString(k).takeIf { it.isNotBlank() } } ?: ""
    return OsmDetails(
        name = o.optString("name"),
        website = normalizeUrl(tag("website", "contact:website", "url", "brand:website")),
        phone = tag("phone", "contact:phone"),
        openingHours = tag("opening_hours"),
        wikidata = tag("brand:wikidata", "wikidata", "operator:wikidata"),
        latitude = o.optString("lat").toDoubleOrNull(),
        longitude = o.optString("lon").toDoubleOrNull(),
        address = o.optString("display_name"),
        osmKey = o.optString("category"),
        osmValue = o.optString("type"),
    )
}

/** Ein Wikidata-Eintrag (Special:EntityData/Q….json). */
data class WikidataEntity(
    val id: String,
    val label: String,
    val description: String,
    val website: String,
    val dewikiTitle: String,
)

fun parseWikidataEntity(json: String): WikidataEntity? {
    val entities = JSONObject(json).optJSONObject("entities") ?: return null
    val key = entities.keys().asSequence().firstOrNull() ?: return null
    val e = entities.getJSONObject(key)
    fun lang(field: String) = e.optJSONObject(field)?.let { o ->
        (o.optJSONObject("de") ?: o.optJSONObject("en"))?.optString("value")
    } ?: ""
    val website = e.optJSONObject("claims")?.optJSONArray("P856")?.let { claims ->
        (0 until claims.length()).asSequence()
            .mapNotNull { claims.optJSONObject(it) }
            // bevorzugte Angabe zuerst
            .sortedBy { if (it.optString("rank") == "preferred") 0 else 1 }
            .mapNotNull { it.optJSONObject("mainsnak")?.optJSONObject("datavalue")?.optString("value") }
            .firstOrNull { it.isNotBlank() }
    } ?: ""
    return WikidataEntity(
        id = e.optString("id", key),
        label = lang("labels"),
        description = lang("descriptions"),
        website = normalizeUrl(website),
        dewikiTitle = e.optJSONObject("sitelinks")?.optJSONObject("dewiki")?.optString("title") ?: "",
    )
}

data class WikidataHit(val id: String, val label: String, val description: String)

fun parseWikidataSearch(json: String): List<WikidataHit> {
    val array = JSONObject(json).optJSONArray("search") ?: return emptyList()
    return (0 until array.length()).mapNotNull { i ->
        val o = array.optJSONObject(i) ?: return@mapNotNull null
        WikidataHit(o.optString("id"), o.optString("label"), o.optString("description"))
    }
}

private val BUSINESS_WORDS = listOf(
    "unternehmen", "kette", "händler", "handel", "konzern", "firma", "marke", "restaurant", "café", "cafe",
    "hotel", "kaufhaus", "warenhaus", "buchhandlung", "therme", "kino", "versand", "onlineshop", "online-shop",
    "discounter", "supermarkt", "drogerie", "baumarkt", "möbel", "mode", "elektronik", "parfümerie", "optiker",
    "brauerei", "bäckerei", "freizeitpark", "spa", "fitness", "company", "retailer", "chain", "brand", "store",
    "gmbh", " ag", "betreiber", "anbieter", "dienstleister", "plattform",
)

/**
 * Wählt aus einer Wikidata-Suche den Treffer, der wirklich zum Händler passt: Der Name muss
 * übereinstimmen und die Beschreibung nach Unternehmen klingen (vermeidet z. B. Personen oder Orte).
 */
fun pickBusinessHit(name: String, hits: List<WikidataHit>): WikidataHit? {
    val wanted = name.normalizedName()
    if (wanted.length < 2) return null
    return hits.firstOrNull { hit ->
        val label = hit.label.normalizedName()
        val nameMatches = label == wanted || label.startsWith("$wanted ") || wanted.startsWith("$label ")
        val desc = " " + hit.description.lowercase()
        nameMatches && BUSINESS_WORDS.any { desc.contains(it) }
    }
}

/** Wikipedia-Kurzfassung (REST /page/summary). */
data class WikipediaSummary(val extract: String, val url: String)

fun parseWikipediaSummary(json: String): WikipediaSummary? {
    val o = JSONObject(json)
    if (o.optString("type") == "disambiguation") return null
    val extract = o.optString("extract").trim()
    if (extract.isBlank()) return null
    val url = o.optJSONObject("content_urls")?.optJSONObject("desktop")?.optString("page") ?: ""
    return WikipediaSummary(shortenText(extract, 420), url)
}

/** Kürzt auf ganze Sätze, höchstens [max] Zeichen. */
fun shortenText(text: String, max: Int): String {
    if (text.length <= max) return text
    val cut = text.substring(0, max)
    val end = cut.lastIndexOf(". ")
    return if (end > max / 3) cut.substring(0, end + 1) else cut.trimEnd() + " …"
}

fun normalizeUrl(url: String): String {
    val trimmed = url.trim().substringBefore(';').trim()
    if (trimmed.isBlank()) return ""
    val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) trimmed else "https://$trimmed"
    return withScheme.trimEnd('/')
}

/** „https://www.thalia.de/“ → „thalia.de“ (für die Anzeige). */
fun displayHost(url: String): String =
    url.removePrefix("https://").removePrefix("http://").removePrefix("www.").substringBefore('/')

private fun String.normalizedName(): String =
    lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

private val OSM_DAYS = mapOf(
    "Mo" to "Mo", "Tu" to "Di", "We" to "Mi", "Th" to "Do", "Fr" to "Fr", "Sa" to "Sa", "Su" to "So", "PH" to "Feiertag",
)

/**
 * OSM-Öffnungszeiten lesbar machen: „Mo-Sa 09:30-20:00; Su off“ → „Mo–Sa 09:30–20:00\nSo geschlossen“.
 * Unbekannte Teile bleiben unverändert.
 */
fun formatOpeningHours(osm: String): String {
    if (osm.isBlank()) return ""
    if (osm.trim() == "24/7") return "rund um die Uhr geöffnet"
    return osm.split(';').map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n") { part ->
        part.replace(Regex("\\b(Mo|Tu|We|Th|Fr|Sa|Su|PH)\\b")) { OSM_DAYS.getValue(it.value) }
            .replace(Regex("\\b(off|closed)\\b"), "geschlossen")
            .replace(Regex("(?<=[\\p{L}\\d])-(?=[\\p{L}\\d])"), "–")
            .replace(",", ", ")
            .replace(Regex(" {2,}"), " ")
    }
}
