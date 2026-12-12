package de.gutscheinwallet.places

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import com.google.android.libraries.places.api.Places
import com.google.android.libraries.places.api.model.AutocompleteSessionToken
import com.google.android.libraries.places.api.model.Place
import com.google.android.libraries.places.api.net.FetchPlaceRequest
import com.google.android.libraries.places.api.net.FindAutocompletePredictionsRequest
import com.google.android.libraries.places.api.net.PlacesClient
import de.gutscheinwallet.BuildConfig
import de.gutscheinwallet.util.GERMAN
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/** Ein Vorschlag in der Adressliste. */
data class AddressSuggestion(
    val id: String,
    val primary: String,
    val secondary: String,
    /** Bei Geocoder-Vorschlägen sind die Koordinaten sofort bekannt. */
    val resolved: ResolvedPlace? = null,
)

data class ResolvedPlace(
    val name: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val website: String = "",
)

/**
 * Adressvorschläge beim Tippen.
 *  - Mit Google-API-Schlüssel: Google Places Autocomplete (findet auch Geschäfte, z. B. „Thalia Köln“).
 *  - Ohne Schlüssel: Android-Geocoder als kostenloser Notbehelf (nur Adressen, weniger treffsicher).
 */
class AddressSearch(private val context: Context) {

    val usesGooglePlaces: Boolean = BuildConfig.MAPS_API_KEY.isNotBlank()

    private val client: PlacesClient? by lazy {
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
        val places = client
        return if (places != null) {
            runCatching { suggestWithPlaces(places, query) }.getOrElse { suggestWithGeocoder(query) }
        } else {
            suggestWithGeocoder(query)
        }
    }

    suspend fun resolve(suggestion: AddressSuggestion): ResolvedPlace? {
        suggestion.resolved?.let { return it }
        val places = client ?: return null
        val fields = listOf(
            Place.Field.ID,
            Place.Field.DISPLAY_NAME,
            Place.Field.FORMATTED_ADDRESS,
            Place.Field.LOCATION,
            Place.Field.WEBSITE_URI,
        )
        val request = FetchPlaceRequest.builder(suggestion.id, fields)
            .apply { session?.let { setSessionToken(it) } }
            .build()
        return runCatching {
            val place = places.fetchPlace(request).await().place
            session = null // Sitzung endet mit der Auswahl
            val location = place.location ?: return null
            ResolvedPlace(
                name = place.displayName ?: suggestion.primary,
                address = place.formattedAddress ?: suggestion.secondary,
                latitude = location.latitude,
                longitude = location.longitude,
                website = place.websiteUri?.toString() ?: "",
            )
        }.getOrNull()
    }

    private suspend fun suggestWithPlaces(places: PlacesClient, query: String): List<AddressSuggestion> {
        val token = session ?: AutocompleteSessionToken.newInstance().also { session = it }
        val request = FindAutocompletePredictionsRequest.builder()
            .setSessionToken(token)
            .setCountries("DE", "AT", "CH")
            .setQuery(query)
            .build()
        return places.findAutocompletePredictions(request).await().autocompletePredictions.map {
            AddressSuggestion(
                id = it.placeId,
                primary = it.getPrimaryText(null).toString(),
                secondary = it.getSecondaryText(null).toString(),
            )
        }
    }

    private suspend fun suggestWithGeocoder(query: String): List<AddressSuggestion> {
        if (!Geocoder.isPresent()) return emptyList()
        val geocoder = Geocoder(context, GERMAN)
        val addresses: List<Address> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            suspendCancellableCoroutine { cont ->
                geocoder.getFromLocationName(query, 5, object : Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: MutableList<Address>) {
                        if (cont.isActive) cont.resume(addresses)
                    }

                    override fun onError(errorMessage: String?) {
                        if (cont.isActive) cont.resume(emptyList())
                    }
                })
            }
        } else {
            withContext(Dispatchers.IO) {
                @Suppress("DEPRECATION")
                runCatching { geocoder.getFromLocationName(query, 5) }.getOrNull().orEmpty()
            }
        }
        return addresses.filter { it.hasLatitude() && it.hasLongitude() }.map { a ->
            val line = (0..a.maxAddressLineIndex).joinToString(", ") { a.getAddressLine(it) }
            val primary = listOfNotNull(a.featureName?.takeIf { it != a.subThoroughfare }, a.thoroughfare)
                .firstOrNull() ?: line
            AddressSuggestion(
                id = "geo:${a.latitude},${a.longitude}",
                primary = primary,
                secondary = line,
                resolved = ResolvedPlace(
                    name = a.featureName ?: "",
                    address = line,
                    latitude = a.latitude,
                    longitude = a.longitude,
                ),
            )
        }
    }
}
