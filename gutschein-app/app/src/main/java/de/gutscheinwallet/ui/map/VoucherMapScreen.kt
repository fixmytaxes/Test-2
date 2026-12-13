package de.gutscheinwallet.ui.map

import androidx.compose.material.icons.outlined.Close

import androidx.compose.material3.IconButton

import androidx.compose.foundation.layout.PaddingValues

import androidx.compose.foundation.layout.heightIn

import androidx.compose.foundation.lazy.items

import androidx.compose.foundation.lazy.LazyColumn

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.gutscheinwallet.AppContainer
import de.gutscheinwallet.BuildConfig
import de.gutscheinwallet.data.Voucher
import de.gutscheinwallet.data.VoucherDirection
import de.gutscheinwallet.domain.Category
import de.gutscheinwallet.domain.Urgency
import de.gutscheinwallet.domain.urgency
import de.gutscheinwallet.ui.appViewModel
import de.gutscheinwallet.ui.components.CategoryFilterRow
import de.gutscheinwallet.ui.components.VoucherCard
import de.gutscheinwallet.ui.components.LocalIconOverrides
import de.gutscheinwallet.ui.components.categoryOptions
import de.gutscheinwallet.ui.components.icon
import de.gutscheinwallet.ui.components.withCategory
import de.gutscheinwallet.ui.list.WalletViewModel
import de.gutscheinwallet.ui.theme.GiftBlue
import de.gutscheinwallet.ui.theme.Teal
import de.gutscheinwallet.ui.theme.Warning
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.CopyrightOverlay
import org.osmdroid.views.overlay.FolderOverlay
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay
import org.osmdroid.events.DelayedMapListener
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import kotlin.math.abs
import java.io.File
import java.time.LocalDate
import kotlin.math.acos
import kotlin.math.roundToInt

private val GERMANY_CENTER = GeoPoint(51.1657, 10.4515)
private const val GERMANY_ZOOM = 6.0

private enum class MapFilter(val label: String) { ALL("Alle"), RECEIVED("Erhalten"), GIFTED("Verschenkt") }

private val LOCATION_PERMISSIONS = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

/**
 * Interaktive Karte (OpenStreetMap, ohne API-Schlüssel): verschieben, zoomen (Pinch & Tasten),
 * Gutschein-Pins und der eigene Standort.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoucherMapScreen(container: AppContainer, onOpen: (Long) -> Unit) {
    val vm = appViewModel { WalletViewModel(container.repository) }
    val all by vm.vouchers.collectAsStateWithLifecycle()
    val today = remember { LocalDate.now() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var filter by rememberSaveable { mutableStateOf(MapFilter.ALL) }
    var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
    /** Gutscheine eines angetippten Bündels, die am selben Ort liegen (Liste unten). */
    var clusterIds by rememberSaveable { mutableStateOf<List<Long>>(emptyList()) }
    var categoryFilter by rememberSaveable { mutableStateOf<String?>(null) }
    val overrides = LocalIconOverrides.current

    val ofDirection = all.orEmpty().filter { it.isActive }.filter {
        when (filter) {
            MapFilter.ALL -> true
            MapFilter.RECEIVED -> it.direction == VoucherDirection.RECEIVED
            MapFilter.GIFTED -> it.direction == VoucherDirection.GIFTED
        }
    }
    val options = categoryOptions(ofDirection, LocalIconOverrides.current)
    val category = categoryFilter?.takeIf { key -> options.any { it.key == key } }
    val active = ofDirection.withCategory(category)
    val located = active.filter { it.hasLocation }
    val selected = located.firstOrNull { it.id == selectedId }
    val clusterList = clusterIds.mapNotNull { id -> located.firstOrNull { it.id == id } }

    val map = rememberMapController(context)

    var hasLocationPermission by remember { mutableStateOf(hasLocationPermission(context)) }
    var centerOnFix by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        hasLocationPermission = result.values.any { it }
        if (!hasLocationPermission && centerOnFix) {
            centerOnFix = false
            scope.launch { snackbar.showSnackbar("Ohne Standortfreigabe kann dein Standort nicht angezeigt werden.") }
        }
    }
    // Beim ersten Öffnen einmal nach dem Standort fragen (für „Du bist hier“ und Vorschläge in der Nähe)
    var askedOnce by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!hasLocationPermission && !askedOnce) {
            askedOnce = true
            permissionLauncher.launch(LOCATION_PERMISSIONS)
        }
    }
    LaunchedEffect(hasLocationPermission) {
        if (hasLocationPermission) map.enableMyLocation()
    }
    LaunchedEffect(centerOnFix, hasLocationPermission) {
        if (centerOnFix && hasLocationPermission) {
            centerOnFix = false
            if (!map.centerOnMyLocation()) snackbar.showSnackbar("Standort wird ermittelt …")
        }
    }

    val pinColors = PinColors(received = Teal.toArgb(), gifted = GiftBlue.toArgb(), urgent = Warning.toArgb())
    LaunchedEffect(located, selectedId, overrides) {
        map.showVouchers(
            located, selectedId, today, pinColors, overrides,
            onSelect = { selectedId = it; clusterIds = emptyList() },
            onClusterList = { ids -> clusterIds = ids; selectedId = null },
        )
    }
    // Startansicht: alle Gutscheine mit Ort (sonst ganz Deutschland)
    var fitted by remember { mutableStateOf(false) }
    LaunchedEffect(all, filter, category) {
        if (all == null) return@LaunchedEffect
        if (!fitted || located.isNotEmpty()) {
            map.fitTo(located)
            fitted = true
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Gutschein-Karte") }) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MapFilter.entries.forEach { f ->
                    FilterChip(selected = filter == f, onClick = { filter = f; selectedId = null; clusterIds = emptyList() },
                        label = { Text(f.label) })
                }
            }
            CategoryFilterRow(
                options,
                category,
                onSelect = { categoryFilter = it; selectedId = null; clusterIds = emptyList() },
                contentPadding = 16.dp,
            )
            Text(
                "${located.size} von ${active.size} aktiven Gutscheinen mit Ort",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            Box(Modifier.fillMaxSize().clipToBounds()) {
                MapViewHost(map, onMapTap = { selectedId = null; clusterIds = emptyList() })

                Legend(Modifier.align(Alignment.TopStart).padding(10.dp))

                Column(
                    Modifier.align(Alignment.BottomEnd).padding(
                        end = 12.dp,
                        bottom = when {
                            clusterList.isNotEmpty() -> 300.dp
                            selected != null -> 150.dp
                            else -> 40.dp
                        },
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SmallFloatingActionButton(onClick = { selectedId = null; clusterIds = emptyList(); map.fitTo(located) }) {
                        Icon(Icons.Outlined.CenterFocusStrong, contentDescription = "Alle Gutscheine zeigen")
                    }
                    SmallFloatingActionButton(onClick = {
                        centerOnFix = true
                        if (!hasLocationPermission) permissionLauncher.launch(LOCATION_PERMISSIONS)
                    }) {
                        Icon(Icons.Outlined.MyLocation, contentDescription = "Mein Standort")
                    }
                }

                if (clusterList.isNotEmpty()) {
                    ClusterPanel(
                        vouchers = clusterList,
                        today = today,
                        onOpen = onOpen,
                        onClose = { clusterIds = emptyList() },
                        modifier = Modifier.align(Alignment.BottomCenter).padding(start = 12.dp, end = 12.dp, bottom = 20.dp),
                    )
                } else if (selected != null) {
                    VoucherCard(
                        voucher = selected,
                        today = today,
                        onClick = { onOpen(selected.id) },
                        modifier = Modifier.align(Alignment.BottomCenter).padding(start = 12.dp, end = 12.dp, bottom = 28.dp),
                    )
                } else if (located.isEmpty() && all != null) {
                    Surface(
                        modifier = Modifier.align(Alignment.BottomCenter).padding(start = 12.dp, end = 64.dp, bottom = 28.dp),
                        shape = RoundedCornerShape(14.dp),
                        tonalElevation = 3.dp,
                        shadowElevation = 3.dp,
                    ) {
                        Text(
                            "Noch keine Gutscheine mit Ort. Beim Erfassen den Händler aus den Vorschlägen wählen – " +
                                "dann erscheint er hier.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Liste der Gutscheine eines Bündels, die am selben Ort liegen (z. B. Einkaufszentrum). */
@Composable
private fun ClusterPanel(vouchers: List<Voucher>, today: LocalDate, onOpen: (Long) -> Unit, onClose: () -> Unit, modifier: Modifier) {
    Surface(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), tonalElevation = 3.dp, shadowElevation = 6.dp) {
        Column(Modifier.padding(top = 4.dp, bottom = 8.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${vouchers.size} Gutscheine an diesem Ort", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, contentDescription = "Schließen") }
            }
            LazyColumn(
                Modifier.heightIn(max = 260.dp),
                contentPadding = PaddingValues(horizontal = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(vouchers, key = { it.id }) { v -> VoucherCard(v, today, onClick = { onOpen(v.id) }) }
            }
        }
    }
}

@Composable
private fun Legend(modifier: Modifier) {
    Surface(modifier = modifier, shape = RoundedCornerShape(12.dp), tonalElevation = 3.dp, shadowElevation = 3.dp) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            LegendRow("Erhalten", Teal)
            LegendRow("Verschenkt", GiftBlue)
            LegendRow("≤ 30 Tage / abgelaufen", Warning)
            Text("Zahl = gebündelte Pins", style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun LegendRow(text: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(color = color, shape = CircleShape, modifier = Modifier.size(10.dp)) {}
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun MapViewHost(map: MapController, onMapTap: () -> Unit) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val tap by rememberUpdatedState(onMapTap)
    DisposableEffect(map) {
        map.onMapTap = { tap() }
        onDispose { map.dispose() }
    }
    DisposableEffect(lifecycleOwner, map) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> map.resume()
                Lifecycle.Event.ON_PAUSE -> map.pause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // osmdroid zeichnet sonst über die eigenen Grenzen hinaus (z. B. über die Filterleiste)
    AndroidView(factory = { map.view }, modifier = Modifier.fillMaxSize().clipToBounds())
}

@Composable
private fun rememberMapController(context: Context): MapController = remember { MapController(context) }

private data class PinColors(val received: Int, val gifted: Int, val urgent: Int)

/** Kapselt die osmdroid-MapView (klassisches Android-View) für Compose. */
private class MapController(context: Context) {

    init {
        // Pflicht laut OSM-Nutzungsrichtlinie: eindeutiger User-Agent; Kachel-Cache im App-Cache
        Configuration.getInstance().apply {
            load(context, context.getSharedPreferences("osmdroid", Context.MODE_PRIVATE))
            userAgentValue = "${BuildConfig.APPLICATION_ID}/${BuildConfig.VERSION_NAME}"
            osmdroidBasePath = File(context.cacheDir, "osmdroid")
            osmdroidTileCache = File(context.cacheDir, "osmdroid/tiles")
        }
    }

    var onMapTap: () -> Unit = {}

    val view: MapView = MapView(context).apply {
        setTileSource(TileSourceFactory.MAPNIK)
        setMultiTouchControls(true)
        isTilesScaledToDpi = true
        isHorizontalMapRepetitionEnabled = false
        isVerticalMapRepetitionEnabled = false
        setScrollableAreaLimitLatitude(MapView.getTileSystem().maxLatitude, MapView.getTileSystem().minLatitude, 0)
        setMinZoomLevel(3.0)
        setMaxZoomLevel(19.0)
        zoomController.setVisibility(CustomZoomButtonsController.Visibility.SHOW_AND_FADEOUT)
        controller.setZoom(GERMANY_ZOOM)
        controller.setCenter(GERMANY_CENTER)
    }

    private val markers = FolderOverlay()
    private var myLocation: MyLocationNewOverlay? = null
    private val pinCache = HashMap<Triple<Int, Boolean, Category>, BitmapDrawable>()
    private val clusterCache = HashMap<Pair<Int, Int>, BitmapDrawable>()

    // Zuletzt gezeigte Daten – beim Zoomen werden die Bündel neu berechnet
    private var vouchers: List<Voucher> = emptyList()
    private var selectedId: Long? = null
    private var today: LocalDate = LocalDate.now()
    private var colors = PinColors(0, 0, 0)
    private var overrides: Map<String, Category> = emptyMap()
    private var onSelect: (Long) -> Unit = {}
    private var onClusterList: (List<Long>) -> Unit = {}
    private var clusteredAtZoom = Double.NaN

    init {
        // Tipp auf freie Kartenfläche schließt die Gutschein-Karte unten (liegt unter den Pins)
        view.overlays.add(MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean { onMapTap(); return false }
            override fun longPressHelper(p: GeoPoint?): Boolean = false
        }))
        view.overlays.add(markers)
        view.overlays.add(CopyrightOverlay(context))
        view.addMapListener(DelayedMapListener(object : MapListener {
            override fun onScroll(event: ScrollEvent?): Boolean = false
            override fun onZoom(event: ZoomEvent?): Boolean {
                if (abs(view.zoomLevelDouble - clusteredAtZoom) >= 0.25) rebuild()
                return false
            }
        }, 120))
    }

    fun showVouchers(
        vouchers: List<Voucher>,
        selectedId: Long?,
        today: LocalDate,
        colors: PinColors,
        overrides: Map<String, Category>,
        onSelect: (Long) -> Unit,
        onClusterList: (List<Long>) -> Unit,
    ) {
        this.vouchers = vouchers
        this.selectedId = selectedId
        this.today = today
        this.colors = colors
        this.overrides = overrides
        this.onSelect = onSelect
        this.onClusterList = onClusterList
        rebuild()
    }

    private fun colorOf(v: Voucher): Int = when {
        v.urgency(today) == Urgency.CRITICAL || v.urgency(today) == Urgency.EXPIRED -> colors.urgent
        v.direction == VoucherDirection.GIFTED -> colors.gifted
        else -> colors.received
    }

    /** Pins nach Bildschirmabstand bündeln: nahe beieinander → ein Kreis mit Anzahl. */
    private fun rebuild() {
        val zoom = view.zoomLevelDouble
        clusteredAtZoom = zoom
        markers.items.toList().forEach { (it as? Marker)?.onDetach(view) }
        markers.items.clear()

        val selected = vouchers.firstOrNull { it.id == selectedId }
        // Dringende zuerst, damit sie Mittelpunkt eines Bündels werden
        val points = vouchers.filter { it.id != selectedId }
            .sortedBy { colorOf(it) != colors.urgent }
            .map { v ->
                val (x, y) = mercatorPixels(v.latitude!!, v.longitude!!, zoom)
                ClusterPoint(v, x, y)
            }
        val clusters = clusterPoints(points, radiusPx = CLUSTER_RADIUS_DP)
        clusters.forEach { cluster ->
            if (cluster.size == 1) addPin(cluster.items.first(), large = false) else addCluster(cluster.items)
        }
        // Ausgewählter Pin zuletzt, damit er oben liegt
        selected?.let { addPin(it, large = true) }
        view.invalidate()
    }

    private fun addPin(v: Voucher, large: Boolean) {
        markers.add(Marker(view).apply {
            position = GeoPoint(v.latitude!!, v.longitude!!)
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            icon = pin(colorOf(v), large = large, category = Category.forVoucher(v, overrides))
            title = v.displayTitle
            setInfoWindow(null)
            setOnMarkerClickListener { _, _ -> onSelect(v.id); true }
        })
    }

    private fun addCluster(members: List<Voucher>) {
        val points = members.map { GeoPoint(it.latitude!!, it.longitude!!) }
        val box = BoundingBox.fromGeoPointsSafe(points)
        val color = when {
            members.any { colorOf(it) == colors.urgent } -> colors.urgent
            members.count { it.direction == VoucherDirection.GIFTED } > members.size / 2 -> colors.gifted
            else -> colors.received
        }
        markers.add(Marker(view).apply {
            position = GeoPoint(points.sumOf { it.latitude } / points.size, points.sumOf { it.longitude } / points.size)
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            icon = clusterCache.getOrPut(color to members.size) {
                BitmapDrawable(view.resources, drawCluster(view.context, color, members.size))
            }
            title = "${members.size} Gutscheine"
            setInfoWindow(null)
            setOnMarkerClickListener { _, _ ->
                // Alles am selben Ort (oder schon ganz nah dran): Liste zeigen, sonst hineinzoomen
                val samePlace = box.latitudeSpan < 0.0004 && box.longitudeSpanWithDateLine < 0.0006
                if (samePlace || view.zoomLevelDouble >= 17.5) {
                    onClusterList(members.map { it.id })
                } else {
                    view.zoomToBoundingBox(box.increaseByScale(1.6f), true, (64 * view.resources.displayMetrics.density).roundToInt())
                }
                true
            }
        })
    }

    fun fitTo(vouchers: List<Voucher>) {
        val points = vouchers.map { GeoPoint(it.latitude!!, it.longitude!!) }
        val action = {
            when {
                points.isEmpty() -> {
                    view.controller.setZoom(GERMANY_ZOOM)
                    view.controller.setCenter(GERMANY_CENTER)
                }
                points.size == 1 -> {
                    view.controller.setZoom(14.0)
                    view.controller.setCenter(points.first())
                }
                else -> {
                    val box = BoundingBox.fromGeoPointsSafe(points)
                    // kleiner Rand, damit Pins nicht am Kartenrand kleben
                    val padded = box.increaseByScale(1.25f)
                    view.zoomToBoundingBox(padded, false, (48 * view.resources.displayMetrics.density).roundToInt())
                    if (view.zoomLevelDouble > 15.0) view.controller.setZoom(15.0)
                }
            }
        }
        if (view.isLayoutOccurred) action() else view.addOnFirstLayoutListener { _, _, _, _, _ -> action() }
    }

    fun enableMyLocation() {
        if (myLocation != null) return
        val overlay = MyLocationNewOverlay(GpsMyLocationProvider(view.context), view)
        overlay.enableMyLocation()
        view.overlays.add(overlay)
        myLocation = overlay
        view.invalidate()
    }

    /** @return false, wenn der Standort noch nicht bekannt ist (dann wird beim ersten Fix zentriert). */
    fun centerOnMyLocation(): Boolean {
        val overlay = myLocation ?: return false
        overlay.myLocation?.let {
            view.controller.animateTo(it, 15.0, 700L)
            return true
        }
        overlay.runOnFirstFix {
            view.post { overlay.myLocation?.let { view.controller.animateTo(it, 15.0, 700L) } }
        }
        return false
    }

    private var resumed = false

    fun resume() {
        resumed = true
        view.onResume()
        myLocation?.enableMyLocation()
    }

    /** GPS aus, solange die Karte nicht sichtbar ist (Akku). */
    fun pause() {
        resumed = false
        myLocation?.disableMyLocation()
        view.onPause()
    }

    fun dispose() {
        myLocation?.disableMyLocation()
        view.onDetach()
    }

    private fun pin(color: Int, large: Boolean, category: Category): BitmapDrawable =
        pinCache.getOrPut(Triple(color, large, category)) {
            BitmapDrawable(view.resources, drawPin(view.context, color, large, category.icon))
        }
}

/** Bündel-Radius in dp (Kacheln sind auf die Bildschirmdichte skaliert, daher dp = Mercator-Pixel). */
private const val CLUSTER_RADIUS_DP = 46.0

/** Runder Bündel-Pin mit Anzahl, hellem Hof und weißem Rand. */
private fun drawCluster(context: Context, color: Int, count: Int): Bitmap {
    val density = context.resources.displayMetrics.density
    val diameter = ((if (count < 10) 40 else if (count < 100) 46 else 52) * density).roundToInt()
    val halo = 5f * density
    val size = (diameter + 2 * halo).roundToInt()
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    val c = size / 2f
    val r = diameter / 2f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    paint.color = (color and 0x00FFFFFF) or 0x40000000
    canvas.drawCircle(c, c, r + halo, paint)
    paint.color = color
    canvas.drawCircle(c, c, r, paint)
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 2.5f * density
    paint.color = android.graphics.Color.WHITE
    canvas.drawCircle(c, c, r - 1.25f * density, paint)
    paint.style = Paint.Style.FILL
    paint.textAlign = Paint.Align.CENTER
    paint.textSize = (if (count < 100) 16 else 14) * density
    paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
    val text = if (count > 999) "999+" else count.toString()
    canvas.drawText(text, c, c - (paint.descent() + paint.ascent()) / 2, paint)
    return bitmap
}

/** Tropfenförmiger Kartenpin mit weißem Rand und dem weißen Kategorie-Piktogramm. */
private fun drawPin(context: Context, color: Int, large: Boolean, icon: ImageVector): Bitmap {
    val density = context.resources.displayMetrics.density
    val w = ((if (large) 44 else 34) * density).roundToInt()
    val h = (w * 1.4f).roundToInt()
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    val stroke = 2f * density
    val shadow = 2f * density
    val r = w / 2f - stroke - shadow
    val cx = w / 2f
    val cy = r + stroke + shadow / 2
    val tipY = h - stroke - shadow
    val distance = tipY - cy
    val phi = Math.toDegrees(acos((r / distance).toDouble())).toFloat()
    val path = Path().apply {
        moveTo(cx, tipY)
        arcTo(RectF(cx - r, cy - r, cx + r, cy + r), 90f + phi, 360f - 2 * phi)
        close()
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        this.color = color
        setShadowLayer(shadow, 0f, shadow / 2, 0x55000000)
    }
    canvas.drawPath(path, paint)
    paint.clearShadowLayer()
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = stroke
    paint.color = android.graphics.Color.WHITE
    canvas.drawPath(path, paint)
    paint.style = Paint.Style.FILL
    drawVectorIcon(canvas, icon, cx, cy, size = r * 1.3f, paint)
    return bitmap
}

/** Zeichnet ein Compose-[ImageVector] (Material-Symbol, 24×24) mittig in ein klassisches Canvas. */
private fun drawVectorIcon(canvas: android.graphics.Canvas, icon: ImageVector, cx: Float, cy: Float, size: Float, paint: Paint) {
    val scale = size / icon.viewportWidth
    canvas.save()
    canvas.translate(cx - icon.viewportWidth * scale / 2, cy - icon.viewportHeight * scale / 2)
    canvas.scale(scale, scale)
    fun draw(group: VectorGroup) {
        group.forEach { node ->
            when (node) {
                is VectorGroup -> draw(node)
                is VectorPath -> {
                    val path = node.pathData.toPath().asAndroidPath()
                    path.fillType = if (node.pathFillType == PathFillType.EvenOdd) android.graphics.Path.FillType.EVEN_ODD
                    else android.graphics.Path.FillType.WINDING
                    canvas.drawPath(path, paint)
                }
            }
        }
    }
    draw(icon.root)
    canvas.restore()
}

private fun hasLocationPermission(context: Context): Boolean = LOCATION_PERMISSIONS.any {
    ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
}
