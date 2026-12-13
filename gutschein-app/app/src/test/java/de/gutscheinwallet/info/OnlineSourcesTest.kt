package de.gutscheinwallet.info

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Beispielantworten im Format der echten Dienste (gekürzt). */
class OnlineSourcesTest {

    @Test
    fun photonBusinessAndAddress() {
        val json = """
            {"type":"FeatureCollection","features":[
              {"type":"Feature","geometry":{"type":"Point","coordinates":[6.9532,50.9375]},
               "properties":{"osm_type":"N","osm_id":123456,"osm_key":"shop","osm_value":"books","name":"Thalia",
                 "street":"Schildergasse","housenumber":"31","postcode":"50667","city":"Köln","country":"Deutschland"}},
              {"type":"Feature","geometry":{"type":"Point","coordinates":[11.9,48.3]},
               "properties":{"osm_type":"W","osm_id":42,"osm_key":"highway","osm_value":"residential","name":"Thaliastraße",
                 "postcode":"85435","town":"Erding"}}
            ]}
        """.trimIndent()
        val hits = parsePhoton(json)
        assertEquals(2, hits.size)
        val shop = hits[0]
        assertTrue(shop.isBusiness)
        assertEquals("N123456", shop.osmRef)
        assertEquals("Schildergasse 31, 50667 Köln", shop.address)
        assertEquals(50.9375, shop.latitude, 1e-6)
        assertEquals(6.9532, shop.longitude, 1e-6)
        val street = hits[1]
        assertFalse(street.isBusiness)
        assertEquals("Erding", street.city)
        assertEquals("85435 Erding", street.address)
    }

    @Test
    fun photonEmptyOrBroken() {
        assertTrue(parsePhoton("""{"features":[]}""").isEmpty())
        assertTrue(parsePhoton("""{"features":[{"properties":{"name":"x"}}]}""").isEmpty())
    }

    @Test
    fun nominatimExtratags() {
        val json = """
            [{"place_id":1,"osm_type":"node","osm_id":123456,"lat":"50.9375","lon":"6.9532","name":"Thalia","category":"shop","type":"books",
              "display_name":"Thalia, 31, Schildergasse, Köln, Deutschland",
              "extratags":{"contact:website":"https://www.thalia.de/","opening_hours":"Mo-Sa 09:30-20:00",
                "phone":"+49 221 123456","brand:wikidata":"Q2408854"}}]
        """.trimIndent()
        val d = parseNominatim(json)!!
        assertEquals("Thalia", d.name)
        assertEquals("https://www.thalia.de", d.website)
        assertEquals("+49 221 123456", d.phone)
        assertEquals("Q2408854", d.wikidata)
        assertEquals("Mo-Sa 09:30-20:00", d.openingHours)
        assertEquals("shop", d.osmKey)
        assertEquals("books", d.osmValue)
        assertNull(parseNominatim("[]"))
    }

    @Test
    fun wikidataEntityPrefersPreferredWebsite() {
        val json = """
            {"entities":{"Q2408854":{"id":"Q2408854",
              "labels":{"de":{"language":"de","value":"Thalia"}},
              "descriptions":{"de":{"language":"de","value":"deutsche Buchhandelskette"}},
              "claims":{"P856":[
                {"mainsnak":{"datavalue":{"value":"http://www.thalia.at"}},"rank":"normal"},
                {"mainsnak":{"datavalue":{"value":"https://www.thalia.de/"}},"rank":"preferred"}]},
              "sitelinks":{"dewiki":{"site":"dewiki","title":"Thalia Bücher"}}}}}
        """.trimIndent()
        val e = parseWikidataEntity(json)!!
        assertEquals("Q2408854", e.id)
        assertEquals("Thalia", e.label)
        assertEquals("deutsche Buchhandelskette", e.description)
        assertEquals("https://www.thalia.de", e.website)
        assertEquals("Thalia Bücher", e.dewikiTitle)
    }

    @Test
    fun wikidataSearchPicksOnlyBusinesses() {
        val json = """
            {"search":[
              {"id":"Q1","label":"Thalia","description":"Muse der Komödie in der griechischen Mythologie"},
              {"id":"Q2408854","label":"Thalia","description":"deutsche Buchhandelskette"},
              {"id":"Q3","label":"Thalia Theater","description":"Theater in Hamburg"}]}
        """.trimIndent()
        val hits = parseWikidataSearch(json)
        assertEquals(3, hits.size)
        assertEquals("Q2408854", pickBusinessHit("Thalia", hits)?.id)
        assertNull(pickBusinessHit("Bäckerei Schmitz", hits))
        assertNull(pickBusinessHit("X", hits))
    }

    @Test
    fun wikipediaSummary() {
        val json = """
            {"type":"standard","title":"Thalia Bücher","extract":"Die Thalia Bücher GmbH ist ein Buchhandelsunternehmen mit Sitz in Hagen und Münster.",
             "content_urls":{"desktop":{"page":"https://de.wikipedia.org/wiki/Thalia_B%C3%BCcher"}}}
        """.trimIndent()
        val s = parseWikipediaSummary(json)!!
        assertTrue(s.extract.startsWith("Die Thalia Bücher GmbH"))
        assertEquals("https://de.wikipedia.org/wiki/Thalia_B%C3%BCcher", s.url)
        assertNull(parseWikipediaSummary("""{"type":"disambiguation","extract":"Thalia steht für:"}"""))
    }

    @Test
    fun shortenAndUrls() {
        val long = "Erster Satz ist hier. " + "Zweiter Satz ist deutlich länger und wird abgeschnitten. ".repeat(10)
        val short = shortenText(long, 80)
        assertTrue(short.length <= 80)
        assertTrue(short.endsWith("."))
        assertEquals("https://example.de", normalizeUrl("example.de/"))
        assertEquals("http://example.de/shop", normalizeUrl(" http://example.de/shop; https://other.de"))
        assertEquals("", normalizeUrl("  "))
        assertEquals("thalia.de", displayHost("https://www.thalia.de/filialen"))
    }

    @Test
    fun openingHoursInGerman() {
        assertEquals("Mo–Sa 09:30–20:00\nSo geschlossen", formatOpeningHours("Mo-Sa 09:30-20:00; Su off"))
        assertEquals("Mo, Di 10:00–18:00", formatOpeningHours("Mo,Tu 10:00-18:00"))
        assertEquals("Feiertag geschlossen", formatOpeningHours("PH off"))
        assertEquals("rund um die Uhr geöffnet", formatOpeningHours("24/7"))
        assertEquals("", formatOpeningHours(""))
    }

    @Test
    fun cityAndNameMatching() {
        assertEquals("Köln", CompanyInfoLookup.cityFromAddress("Schildergasse 31, 50667 Köln"))
        assertEquals("Köln", CompanyInfoLookup.cityFromAddress("Schildergasse 31, 50667 Köln, Deutschland"))
        assertEquals("Wien", CompanyInfoLookup.cityFromAddress("Mariahilfer Str. 1, A-1060 Wien"))
        assertEquals("", CompanyInfoLookup.cityFromAddress(""))
        assertTrue(CompanyInfoLookup.namesMatch("Thalia", "Thalia Buchhandlung"))
        assertTrue(CompanyInfoLookup.namesMatch("Therme Erding", "Therme Erding"))
        assertFalse(CompanyInfoLookup.namesMatch("Thalia", "Thaliastraße"))
        assertEquals("https://www.openstreetmap.org/node/123", CompanyInfoLookup.osmUrl("N123"))
        assertEquals("", CompanyInfoLookup.osmUrl("X1"))
    }
}
