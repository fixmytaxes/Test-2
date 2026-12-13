package de.gutscheinwallet.info

import de.gutscheinwallet.domain.Category
import de.gutscheinwallet.net.Http

/** Ergebnis der Online-Recherche zu einem Händler. */
data class CompanyInfo(
    val website: String = "",
    val phone: String = "",
    val openingHours: String = "",
    val description: String = "",
    val source: String = "",
    val sourceUrl: String = "",
    val category: String = "",
) {
    val isEmpty: Boolean
        get() = website.isBlank() && phone.isBlank() && openingHours.isBlank() && description.isBlank() && category.isBlank()
}

/**
 * Recherchiert Website und Unternehmensinfos anhand von Händlername und Ort:
 *  1. OpenStreetMap (Nominatim): Website, Telefon, Öffnungszeiten der Filiale, Verweis auf Wikidata
 *  2. Wikidata: offizielle Website und Kurzbeschreibung der Marke/des Unternehmens
 *  3. Wikipedia: kurzer Einleitungstext
 * Alle Dienste sind frei und ohne Schlüssel nutzbar.
 *
 * @return null, wenn keiner der Dienste erreichbar war (dann später erneut versuchen)
 */
class CompanyInfoLookup {

    suspend fun lookup(name: String, city: String, osmRef: String = ""): CompanyInfo? {
        if (name.isBlank()) return CompanyInfo()
        var reachable = false
        val sources = mutableListOf<String>()

        // 1. OpenStreetMap: erst das gewählte Objekt, sonst Suche nach „Name Ort“
        var osm: OsmDetails? = null
        if (osmRef.isNotBlank()) {
            Http.get("$NOMINATIM/lookup?osm_ids=${Http.encode(osmRef)}&format=jsonv2&extratags=1&accept-language=de")?.let {
                reachable = true
                osm = runCatching { parseNominatim(it) }.getOrNull()
            }
        }
        if (osm == null && city.isNotBlank()) {
            Http.get(
                "$NOMINATIM/search?q=${Http.encode("$name $city")}&format=jsonv2&extratags=1&limit=1" +
                    "&countrycodes=de,at,ch&accept-language=de",
            )?.let { body ->
                reachable = true
                osm = runCatching { parseNominatim(body) }.getOrNull()?.takeIf { namesMatch(name, it.name) }
            }
        }
        if (osm != null) sources += "OpenStreetMap"

        // 2. Wikidata: verknüpfter Eintrag oder Suche nach dem Namen
        var wikidataId = osm?.wikidata.orEmpty()
        if (wikidataId.isBlank()) {
            Http.get("$WIKIDATA_API?action=wbsearchentities&search=${Http.encode(name)}&language=de&uselang=de&type=item&limit=7&format=json")
                ?.let { body ->
                    reachable = true
                    wikidataId = runCatching { pickBusinessHit(name, parseWikidataSearch(body))?.id }.getOrNull().orEmpty()
                }
        }
        val entity = wikidataId.takeIf { it.matches(Regex("Q\\d+")) }?.let { id ->
            Http.get("https://www.wikidata.org/wiki/Special:EntityData/$id.json")?.let { body ->
                reachable = true
                runCatching { parseWikidataEntity(body) }.getOrNull()
            }
        }

        // 3. Wikipedia-Einleitung
        val summary = entity?.dewikiTitle?.takeIf { it.isNotBlank() }?.let { title ->
            Http.get("https://de.wikipedia.org/api/rest_v1/page/summary/${Http.encode(title.replace(' ', '_'))}")?.let { body ->
                runCatching { parseWikipediaSummary(body) }.getOrNull()
            }
        }
        if (summary != null) sources += "Wikipedia" else if (entity != null) sources += "Wikidata"

        if (!reachable) return null
        val description = summary?.extract
            ?: entity?.description?.takeIf { it.isNotBlank() }?.replaceFirstChar { it.uppercase() }
            ?: ""
        return CompanyInfo(
            // Filial-Website aus OSM vor der allgemeinen Marken-Website
            website = osm?.website.orEmpty().ifBlank { entity?.website.orEmpty() },
            phone = osm?.phone.orEmpty(),
            openingHours = formatOpeningHours(osm?.openingHours.orEmpty()),
            // Art des Geschäfts laut OSM, sonst aus der Wikidata-Beschreibung („Buchhandelskette“ → Bücher)
            category = osm?.let { Category.fromOsm(it.osmKey, it.osmValue) }.orEmpty().ifBlank {
                entity?.description?.let { Category.of(it) }?.takeIf { it != Category.OTHER }?.label.orEmpty()
            },
            description = description,
            source = sources.joinToString(", "),
            sourceUrl = summary?.url?.takeIf { it.isNotBlank() }
                ?: entity?.let { "https://www.wikidata.org/wiki/${it.id}" }
                ?: osmRef.takeIf { it.isNotBlank() }?.let(::osmUrl)
                ?: "",
        )
    }

    companion object {
        private const val NOMINATIM = "https://nominatim.openstreetmap.org"
        private const val WIKIDATA_API = "https://www.wikidata.org/w/api.php"

        fun osmUrl(ref: String): String {
            val type = when (ref.firstOrNull()) { 'N' -> "node"; 'W' -> "way"; 'R' -> "relation"; else -> return "" }
            return "https://www.openstreetmap.org/$type/${ref.drop(1)}"
        }

        /** „Thalia“ passt zu „Thalia Buchhandlung“, aber nicht zu „Thaliastraße“. */
        fun namesMatch(wanted: String, found: String): Boolean {
            val a = wanted.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 1 }
            val b = found.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).toSet()
            return a.isNotEmpty() && a.first() in b
        }

        /** Ort aus einer Adresse wie „Schildergasse 31, 50667 Köln, Deutschland“ → „Köln“. */
        fun cityFromAddress(address: String): String {
            val parts = address.split(',').map { it.trim() }.filter { it.isNotBlank() }
                .filterNot { it.lowercase() in setOf("deutschland", "germany", "österreich", "austria", "schweiz", "switzerland") }
            val last = parts.lastOrNull() ?: return ""
            return last.replace(Regex("^(D-|A-|CH-)?\\d{4,5}\\s*"), "").trim()
        }
    }
}
