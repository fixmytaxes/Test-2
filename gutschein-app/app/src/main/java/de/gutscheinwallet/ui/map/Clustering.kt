package de.gutscheinwallet.ui.map

import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.tan

/** Ein Punkt in Weltpixeln der aktuellen Zoomstufe. */
data class ClusterPoint<T>(val item: T, val x: Double, val y: Double)

/** Gruppe nahe beieinanderliegender Punkte; bei einem Element ein normaler Pin. */
data class Cluster<T>(val items: List<T>, val x: Double, val y: Double) {
    val size: Int get() = items.size
}

/**
 * Web-Mercator-Weltpixel (256-px-Kacheln) – unabhängig vom Bildausschnitt,
 * damit sich die Gruppen beim Verschieben der Karte nicht ändern.
 */
fun mercatorPixels(latitude: Double, longitude: Double, zoom: Double): Pair<Double, Double> {
    val size = 256.0 * 2.0.pow(zoom)
    val lat = latitude.coerceIn(-85.05112878, 85.05112878) * PI / 180.0
    val x = (longitude + 180.0) / 360.0 * size
    val y = (1.0 - ln(tan(lat) + 1.0 / kotlin.math.cos(lat)) / PI) / 2.0 * size
    return x to y
}

/**
 * Einfaches gieriges Clustering: Jeder noch freie Punkt sammelt alle freien Punkte
 * im Umkreis [radiusPx] ein. Reihenfolge der Eingabe = Priorität (z. B. dringende zuerst).
 */
fun <T> clusterPoints(points: List<ClusterPoint<T>>, radiusPx: Double): List<Cluster<T>> {
    val used = BooleanArray(points.size)
    val result = mutableListOf<Cluster<T>>()
    for (i in points.indices) {
        if (used[i]) continue
        used[i] = true
        val seed = points[i]
        val members = mutableListOf(seed)
        for (j in i + 1 until points.size) {
            if (!used[j] && hypot(points[j].x - seed.x, points[j].y - seed.y) <= radiusPx) {
                used[j] = true
                members += points[j]
            }
        }
        result += Cluster(
            items = members.map { it.item },
            x = members.sumOf { it.x } / members.size,
            y = members.sumOf { it.y } / members.size,
        )
    }
    return result
}
