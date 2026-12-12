package de.gutscheinwallet.net

import de.gutscheinwallet.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Schlanker HTTP-GET für die freien Webdienste (OpenStreetMap, Wikidata, Wikipedia). */
object Http {
    /** Die Dienste verlangen eine erkennbare App-Kennung. */
    val USER_AGENT = "GutscheinWallet/${BuildConfig.VERSION_NAME} (Android; ${BuildConfig.APPLICATION_ID})"

    fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    suspend fun get(url: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.setRequestProperty("User-Agent", USER_AGENT)
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Accept-Language", "de")
            try {
                if (connection.responseCode !in 200..299) return@runCatching null
                connection.inputStream.bufferedReader().use { it.readText() }
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }
}
