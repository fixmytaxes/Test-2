package de.gutscheinwallet.domain

import de.gutscheinwallet.data.Voucher
import de.gutscheinwallet.data.VoucherType
import java.util.Locale

/**
 * Feste Kategorien mit je einem Piktogramm (siehe ui/components/CategoryStyle.kt).
 * Frei eingetippte Kategorien werden über Stichwörter zugeordnet – dieselbe Kategorie
 * bekommt so immer dasselbe Piktogramm. Reihenfolge = Priorität (Spezielles vor Allgemeinem).
 */
enum class Category(val label: String, val keywords: List<String>, val suggested: Boolean = true) {
    HAIR("Friseur", listOf("friseur", "frisör", "barbier", "barber", "haarstudio", "haare")),
    BAR("Bar", listOf("bar", "kneipe", "pub", "cocktail", "biergarten", "lounge")),
    WINE("Wein & Getränke", listOf("wein", "getränk", "spirituose", "whisky", "brauerei", "bier")),
    BAKERY("Bäckerei", listOf("bäcker", "bäckerei", "konditor", "patisserie", "kuchen", "backwaren")),
    CAFE("Café", listOf("café", "cafe", "kaffee", "eiscafé", "eisdiele", "eis", "tee")),
    RESTAURANT("Restaurant", listOf("restaurant", "essen", "gastro", "pizz", "sushi", "burger", "imbiss", "dinner", "brunch", "kochkurs", "kulinar", "lieferdienst")),
    GROCERY("Lebensmittel", listOf("lebensmittel", "supermarkt", "edeka", "rewe", "aldi", "lidl", "feinkost", "bio-markt", "biomarkt")),
    WELLNESS("Wellness", listOf("wellness", "spa", "therme", "sauna", "massage", "day spa", "entspann", "bad ")),
    BEAUTY("Beauty", listOf("beauty", "kosmetik", "drogerie", "parfüm", "parfum", "nagel", "make-up", "dm ", "rossmann", "douglas")),
    CINEMA("Kino", listOf("kino", "cinema", "film", "cinemaxx", "cineplex", "cinestar", "uci")),
    CONCERT("Konzert & Musik", listOf("konzert", "musik", "festival", "philharmonie", "elbphilharmonie", "oper ")),
    CULTURE("Kultur", listOf("kultur", "theater", "oper", "museum", "ausstellung", "kabarett", "musical", "galerie", "comedy")),
    PETS("Tiere", listOf("tierbedarf", "haustier", "zoohandlung", "fressnapf", "hund", "katze", "reitstall", "pferd")),
    LEISURE("Freizeitpark", listOf("freizeitpark", "freizeit", "zoo", "tierpark", "aquarium", "minigolf", "bowling", "kletter", "trampolin", "europa-park", "phantasialand")),
    EXPERIENCE("Erlebnis", listOf("erlebnis", "event", "abenteuer", "escape", "fallschirm", "ballon", "rundflug", "jochen schweizer", "mydays")),
    SPORT("Sport", listOf("sport", "fitness", "yoga", "golf", "tennis", "schwimm", "fahrrad", "ski", "lauf", "decathlon", "pilates", "tanz")),
    HOTEL("Hotel", listOf("hotel", "übernachtung", "pension", "ferienwohnung", "airbnb", "booking", "wochenendtrip", "kurzurlaub")),
    TRAIN("Bahn & ÖPNV", listOf("bahn", "zug", "db", "öpnv", "flixbus", "bus", "ticket")),
    TRAVEL("Reisen", listOf("reise", "urlaub", "flug", "ferien", "kreuzfahrt", "lufthansa", "tui")),
    FUEL("Tankstelle", listOf("tank", "sprit", "aral", "shell", "esso", "jet")),
    CAR("Auto & Mobilität", listOf("auto", "mobilität", "carsharing", "taxi", "werkstatt", "waschanlage", "reifen", "kfz")),
    PHOTO("Foto", listOf("foto", "fotograf", "kamera", "fotobuch", "cewe", "photo")),
    BOOKS("Bücher", listOf("buch", "bücher", "lesen", "literatur", "thalia", "hugendubel", "ebook", "e-book", "tolino", "kindle")),
    GAMING("Gaming", listOf("gaming", "games", "playstation", "xbox", "nintendo", "steam", "videospiel", "konsole")),
    STREAMING("Streaming & Abo", listOf("streaming", "netflix", "spotify", "disney", "abo", "app store", "google play", "itunes", "audible", "zeitschrift", "zeitung")),
    ELECTRONICS("Elektronik", listOf("elektronik", "technik", "handy", "computer", "mediamarkt", "media markt", "saturn", "apple", "smartphone")),
    TOYS("Kinder & Spielzeug", listOf("spielzeug", "kinder", "baby", "lego", "spielwaren", "toys")),
    FURNITURE("Wohnen", listOf("wohnen", "möbel", "einrichtung", "deko", "haushalt", "ikea", "küche", "depot")),
    DIY("Baumarkt", listOf("baumarkt", "heimwerk", "werkzeug", "obi", "hornbach", "bauhaus", "toom")),
    GARDEN("Garten & Blumen", listOf("garten", "blume", "pflanze", "florist", "gärtnerei")),
    OPTICS("Optik", listOf("optik", "optiker", "brille", "fielmann", "kontaktlinse")),
    JEWELRY("Schmuck & Uhren", listOf("schmuck", "juwel", "uhren", "goldschmied", "pandora")),
    FASHION("Mode", listOf("mode", "fashion", "kleidung", "bekleidung", "schuh", "zalando", "h&m", "zara", "boutique", "textil")),
    EDUCATION("Kurse & Bildung", listOf("kurs", "workshop", "seminar", "bildung", "sprach", "volkshochschule", "vhs", "unterricht", "coaching")),
    HEALTH("Gesundheit", listOf("gesundheit", "apotheke", "arzt", "physio", "praxis", "therapie", "osteopath")),
    SHOPPING("Shopping", listOf("shopping", "einkauf", "kaufhaus", "warenhaus", "amazon", "online", "shop", "galeria", "ebay")),
    GIFT("Geschenk", listOf("geschenk", "universal", "wunschgutschein", "allgemein", "cadooz")),

    // ohne Stichwörter: nur als Rückfall
    PERSONAL("Persönlich", emptyList(), suggested = false),
    OTHER("Sonstiges", emptyList(), suggested = false),
    ;

    companion object {
        /** Kategorien, die beim Erfassen als Schnellauswahl angeboten werden. */
        val suggestions: List<Category> = listOf(
            SHOPPING, FASHION, RESTAURANT, CAFE, WELLNESS, EXPERIENCE, TRAVEL, HOTEL, CULTURE, CINEMA, CONCERT,
            SPORT, BOOKS, ELECTRONICS, FURNITURE, BEAUTY, FUEL, GIFT,
        )

        /** Ordnet einen frei eingetippten Kategorienamen zu; null bei leerem Text. */
        fun of(text: String): Category? {
            val normalized = " " + text.trim().lowercase(Locale.GERMAN) + " "
            if (normalized.isBlank()) return null
            entries.firstOrNull { it.label.lowercase(Locale.GERMAN) == normalized.trim() }?.let { return it }
            val tokens = normalized.split(Regex("[^\\p{L}\\p{N}&]+")).filter { it.isNotEmpty() }.toSet()
            return entries.firstOrNull { category ->
                category.keywords.any { keyword ->
                    when {
                        keyword.endsWith(" ") -> normalized.contains(" $keyword") // ganzes Wort am Anfang
                        keyword.length <= 3 -> keyword in tokens                  // kurze Wörter nur exakt
                        else -> normalized.contains(keyword)
                    }
                }
            } ?: OTHER
        }

        /**
         * Gutschein → Piktogramm-Kategorie: selbst gewähltes Piktogramm der Kategorie,
         * sonst erkannte Kategorie, sonst nach Art des Gutscheins.
         */
        fun forVoucher(v: Voucher, overrides: Map<String, Category> = emptyMap()): Category =
            forText(v.category, overrides) ?: when (v.type) {
                VoucherType.VALUE -> GIFT
                VoucherType.SERVICE -> EXPERIENCE
                VoucherType.PERSONAL -> PERSONAL
            }

        /** Kategorie-Text → Piktogramm unter Berücksichtigung selbst gewählter Piktogramme. */
        fun forText(text: String, overrides: Map<String, Category> = emptyMap()): Category? {
            val key = categoryKeyOf(text)
            if (key.isEmpty()) return null
            return overrides[key] ?: of(text)
        }

        /** Kategorie aus einem OpenStreetMap-Objekt (z. B. shop=books → Bücher); "" wenn unklar. */
        fun fromOsm(key: String, value: String): String {
            val v = value.lowercase(Locale.ROOT)
            val category = when (key) {
                "shop" -> when (v) {
                    "books" -> BOOKS
                    "clothes", "shoes", "fashion", "boutique", "fabric", "bag", "fashion_accessories" -> FASHION
                    "electronics", "computer", "mobile_phone", "hifi", "camera" -> if (v == "camera") PHOTO else ELECTRONICS
                    "supermarket", "convenience", "greengrocer", "deli", "organic", "butcher", "cheese", "farm" -> GROCERY
                    "bakery", "pastry", "confectionery" -> BAKERY
                    "wine", "alcohol", "beverages", "tea", "coffee" -> if (v == "tea" || v == "coffee") CAFE else WINE
                    "chemist", "cosmetics", "beauty", "perfumery", "nail_salon" -> BEAUTY
                    "hairdresser", "barber" -> HAIR
                    "massage" -> WELLNESS
                    "furniture", "interior_decoration", "houseware", "kitchen", "bed", "lighting" -> FURNITURE
                    "doityourself", "hardware", "trade", "paint" -> DIY
                    "garden_centre", "florist" -> GARDEN
                    "toys", "baby_goods" -> TOYS
                    "sports", "outdoor", "bicycle", "ski" -> SPORT
                    "jewelry", "watches" -> JEWELRY
                    "optician" -> OPTICS
                    "pet" -> PETS
                    "video_games", "games" -> GAMING
                    "car", "car_repair", "tyres", "car_parts" -> CAR
                    "travel_agency" -> TRAVEL
                    "ticket" -> CULTURE
                    else -> SHOPPING
                }
                "amenity" -> when (v) {
                    "restaurant", "fast_food", "food_court" -> RESTAURANT
                    "cafe", "ice_cream" -> CAFE
                    "bar", "pub", "biergarten", "nightclub" -> BAR
                    "cinema" -> CINEMA
                    "theatre", "arts_centre" -> CULTURE
                    "concert_hall", "music_venue" -> CONCERT
                    "fuel", "charging_station" -> FUEL
                    "car_wash", "car_rental", "car_sharing", "taxi" -> CAR
                    "pharmacy", "doctors", "dentist", "clinic" -> HEALTH
                    "spa", "public_bath", "sauna", "massage" -> WELLNESS
                    "language_school", "music_school", "school", "driving_school", "college" -> EDUCATION
                    else -> null
                }
                "leisure" -> when (v) {
                    "sauna", "spa", "water_park" -> WELLNESS
                    "fitness_centre", "sports_centre", "golf_course", "stadium", "swimming_pool", "dance", "horse_riding" -> SPORT
                    "escape_game" -> EXPERIENCE
                    "amusement_arcade", "bowling_alley", "miniature_golf", "trampoline_park", "climbing", "adult_gaming_centre" -> LEISURE
                    else -> null
                }
                "tourism" -> when (v) {
                    "hotel", "guest_house", "hostel", "motel", "apartment", "chalet" -> HOTEL
                    "museum", "gallery" -> CULTURE
                    "theme_park", "zoo", "aquarium", "attraction" -> LEISURE
                    else -> null
                }
                "healthcare" -> HEALTH
                "craft" -> when (v) {
                    "photographer" -> PHOTO
                    "brewery", "winery", "distillery" -> WINE
                    "confectionery" -> BAKERY
                    else -> null
                }
                "railway", "public_transport" -> TRAIN
                else -> null
            }
            return category?.label ?: ""
        }

        /** Kategorie aus Google-Places-Typen (z. B. book_store → Bücher); "" wenn unklar. */
        fun fromGoogleTypes(types: List<String>): String {
            val t = types.map { it.lowercase(Locale.ROOT) }.toSet()
            val category = when {
                "book_store" in t -> BOOKS
                "clothing_store" in t || "shoe_store" in t -> FASHION
                "electronics_store" in t -> ELECTRONICS
                "supermarket" in t || "grocery_or_supermarket" in t -> GROCERY
                "bakery" in t -> BAKERY
                "cafe" in t -> CAFE
                "bar" in t || "night_club" in t -> BAR
                "restaurant" in t || "meal_takeaway" in t || "meal_delivery" in t -> RESTAURANT
                "spa" in t -> WELLNESS
                "beauty_salon" in t || "drugstore" in t -> BEAUTY
                "hair_care" in t -> HAIR
                "movie_theater" in t -> CINEMA
                "museum" in t || "art_gallery" in t -> CULTURE
                "amusement_park" in t || "zoo" in t || "aquarium" in t || "bowling_alley" in t -> LEISURE
                "gym" in t || "stadium" in t -> SPORT
                "lodging" in t -> HOTEL
                "travel_agency" in t -> TRAVEL
                "gas_station" in t -> FUEL
                "car_repair" in t || "car_wash" in t || "car_dealer" in t || "car_rental" in t -> CAR
                "train_station" in t || "transit_station" in t -> TRAIN
                "furniture_store" in t || "home_goods_store" in t -> FURNITURE
                "hardware_store" in t -> DIY
                "florist" in t -> GARDEN
                "jewelry_store" in t -> JEWELRY
                "pet_store" in t -> PETS
                "pharmacy" in t || "doctor" in t || "physiotherapist" in t -> HEALTH
                "department_store" in t || "shopping_mall" in t || "store" in t -> SHOPPING
                else -> null
            }
            return category?.label ?: ""
        }
    }
}

/** Schlüssel zum Gruppieren/Filtern: gleiche Kategorie trotz anderer Groß-/Kleinschreibung. */
val Voucher.categoryKey: String get() = categoryKeyOf(category)

fun categoryKeyOf(text: String): String = text.trim().lowercase(Locale.GERMAN)
