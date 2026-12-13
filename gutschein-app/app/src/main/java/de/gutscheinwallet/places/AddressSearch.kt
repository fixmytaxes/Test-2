package de.gutscheinwallet.places

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import com.google.android.libraries.places.api.Places
import com.google.android.libraries.places.api.model.AutocompleteSessionToken
import com.google.android.libraries.places.api.model.Place
import com.google.android.libraries.places.api.net.FetchPlaceRequest
import com.google.android.libraries.places.api.net.FindAutocompletePredictionsRequest
import com.google.android.libraries.places.api.net.PlacesClient
import de.gutscheinwallet.BuildConfig
import de.gutscheinwallet.domain.Category
import de.gutscheinwallet.info.parsePhoton
import de.gutscheinwallet.net.Http
import de.gutscheinwallet.util.GERMAN
import kotlinx.coroutines.tasks.await
import java.util.Locale

/** Ein Vorschlag in der Händler- bzw. Adressliste. */
data class AddressSuggestion(
    val id: String,
    val primary: String,
    val secondary: String,
    /** Geschäft/Lokal (übernimmt den Händlernamen) statt reiner Adresse. */
    val isBusiness: Boolean,
    /** Bei OpenStreetMap-Vorschlägen sind Ort und Koordinaten sofort bekannt. */
    val resolved: ResolvedPlace? = null,
    /** Vermutete Kategorie (z. B. „Bücher“ für eine Buchhandlung). */
    val category: String = "",
)

data class ResolvedPlace(
    val name: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val isBusiness: Boolean,
    val website: String = "",
    val phone: String = "",
    val osmRef: String = "",
    val category: String = "",
)

/**
 * Vorschläge beim Tippen – für Händler (Geschäfte, Restaurants …) und Adressen.
 *  - Standard: OpenStreetMap über den freien Dienst Photon (kein Schlüssel, keine Kosten).
 *  - Optional mit Google-API-Schlüssel: Google Places Autocomplete.
 * Mit Standortfreigabe werden Treffer in der Nähe bevorzugt.
 */
class AddressSearch(private val context: Context) {

    val usesGooglePlaces: Boolean = BuildConfig.MAPS_API_KEY.isNotBlank()
    val providerName: String get() = if (usesGooglePlaces) "Google" else "OpenStreetMap"

    private val google: PlacesClient? by lazy {
        if (!usesGooglePlaces) return@lazy null
        runCatching {
            if (!Places.isInitialized()) {
                Places.initializeWithNewPlacesApiEnabled(context.applicationContext, BuildConfig.MAPS_API_KEY, GERMAN)
            }
            Places.createClient(context.applicationContext)
        }.getOrNull()
    }
    private var session: AutocompleteSessionToken? = null

    suspend fun suggest(query: String): List<AddressSuggestion> {
        if (query.trim().length < 3) return emptyList()
        val client = google
        if (client != null) {
            runCatching { return suggestWithGoogle(client, query) }
        }
        return suggestWithPhoton(query)
    }

    suspend fun resolve(suggestion: AddressSuggestion): ResolvedPlace? {
        suggestion.resolved?.let { return it }
        val client = google ?: return null
        val fields = listOf(
            Place.Field.ID, Place.Field.DISPLAY_NAME, Place.Field.FORMATTED_ADDRESS, Place.Field.LOCATION,
            Place.Field.WEBSITE_URI, Place.Field.NATIONAL_PHONE_NUMBER,
        )
        val request = FetchPlaceRequest.builder(suggestion.id, fields).apply { session?.let { setSessionToken(it) } }.build()
        return runCatching {
            val place = client.fetchPlace(request).await().place
            session = null
            val location = place.location ?: return null
            ResolvedPlace(
                name = place.displayName ?: suggestion.primary,
                address = place.formattedAddress ?: suggestion.secondary,
                latitude = location.latitude,
                longitude = location.longitude,
                isBusiness = suggestion.isBusiness,
                category = suggestion.category,
                website = place.websiteUri?.toString() ?: "",
                phone = place.nationalPhoneNumber ?: "",
            )
        }.getOrNull()
    }

    private suspend fun suggestWithGoogle(client: PlacesClient, query: String): List<AddressSuggestion> {
        val token = session ?: AutocompleteSessionToken.newInstance().also { session = it }
        val request = FindAutocompletePredictionsRequest.builder()
            .setSessionToken(token)
            .setCountries("DE", "AT", "CH")
            .setQuery(query)
            .build()
        return client.findAutocompletePredictions(request).await().autocompletePredictions.map { p ->
            val types = p.types.map { it.uppercase() }
            AddressSuggestion(
                id = p.placeId,
                primary = p.getPrimaryText(null).toString(),
                secondary = p.getSecondaryText(null).toString(),
                isBusiness = "ESTABLISHMENT" in types || "POINT_OF_INTEREST" in types,
                category = Category.fromGoogleTypes(p.types),
            )
        }
    }

    private suspend fun suggestWithPhoton(query: String): List<AddressSuggestion> {
        val bias = lastKnownLocation()?.let { "&lat=${it.latitude}&lon=${it.longitude}" } ?: ""
        val url = "https://photon.komoot.io/api/?q=${Http.encode(query)}&lang=de&limit=8" +
            "&bbox=5.5,45.7,17.3,55.2$bias"
        val body = Http.get(url) ?: return emptyList()
        val hits = runCatching { parsePhoton(body) }.getOrDefault(emptyList())
        return hits
            .filter { it.isBusiness || it.streetLine.isNotBlank() || it.city.isNotBlank() }
            .sortedByDescending { it.isBusiness }
            .map { hit ->
                val primary = if (hit.isBusiness) hit.name else hit.streetLine.ifBlank { hit.name.ifBlank { hit.city } }
                val secondary = if (hit.isBusiness) hit.address else hit.cityLine
                AddressSuggestion(
                    id = hit.osmRef.ifBlank { "${hit.latitude},${hit.longitude}" },
                    primary = primary,
                    secondary = secondary,
                    isBusiness = hit.isBusiness,
                    resolved = ResolvedPlace(
                        name = if (hit.isBusiness) hit.name else "",
                        address = hit.address.ifBlank { listOf(primary, secondary).filter { it.isNotBlank() }.joinToString(", ") },
                        latitude = hit.latitude,
                        longitude = hit.longitude,
                        isBusiness = hit.isBusiness,
                        osmRef = hit.osmRef,
                        category = if (hit.isBusiness) Category.fromOsm(hit.osmKey, hit.osmValue) else "",
                    ),
                )
            }
            .distinctBy { it.primary.lowercase(Locale.GERMAN) + "|" + it.secondary }
    }

    /** Letzter bekannter Standort (ohne aktive Ortung), nur wenn freigegeben. */
    @SuppressLint("MissingPermission")
    fun lastKnownLocation(): Location? {
        val granted = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            .any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
        if (!granted) return null
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        return runCatching {
            manager.getProviders(true).mapNotNull { manager.getLastKnownLocation(it) }.maxByOrNull { it.time }
        }.getOrNull()
    }
}
