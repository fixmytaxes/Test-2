package de.gutscheinwallet.ui

import android.net.Uri
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Wallet
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import de.gutscheinwallet.AppContainer
import de.gutscheinwallet.DeepLink
import de.gutscheinwallet.data.VoucherDirection
import de.gutscheinwallet.ui.detail.VoucherDetailScreen
import de.gutscheinwallet.ui.edit.VoucherEditScreen
import de.gutscheinwallet.ui.list.WalletScreen
import de.gutscheinwallet.ui.components.LocalIconOverrides
import de.gutscheinwallet.ui.map.VoucherMapScreen
import de.gutscheinwallet.ui.person.PersonScreen
import de.gutscheinwallet.ui.setup.SetupScreen
import de.gutscheinwallet.ui.photo.PhotoViewerScreen
import de.gutscheinwallet.ui.settings.SettingsScreen
import de.gutscheinwallet.ui.summary.SummaryScreen
import kotlinx.coroutines.flow.StateFlow

object Routes {
    const val WALLET = "wallet"
    const val MAP = "map"
    const val SUMMARY = "summary"
    const val SETTINGS = "settings"
    const val DETAIL = "detail/{id}"
    const val EDIT = "edit/{id}?direction={direction}"
    const val EDIT_SHARED = "edit-shared"
    const val PHOTO = "photo/{id}/{side}"
    const val SETUP = "setup?first={first}"
    const val PERSON = "person/{key}"

    fun detail(id: Long) = "detail/$id"
    fun edit(id: Long = 0, direction: VoucherDirection? = null) =
        "edit/$id" + (direction?.let { "?direction=${it.name}" } ?: "")
    fun photo(id: Long, side: String) = "photo/$id/$side"
    fun setup(first: Boolean) = "setup?first=$first"
    fun person(key: String) = "person/${Uri.encode(key)}"
}

private data class TopLevel(val route: String, val label: String, val icon: ImageVector)

private val topLevel = listOf(
    TopLevel(Routes.WALLET, "Wallet", Icons.Outlined.Wallet),
    TopLevel(Routes.MAP, "Karte", Icons.Outlined.Map),
    TopLevel(Routes.SUMMARY, "Übersicht", Icons.Outlined.CalendarMonth),
    TopLevel(Routes.SETTINGS, "Einstellungen", Icons.Outlined.Settings),
)

/** ViewModel mit Zugriff auf den App-Container. */
@Composable
inline fun <reified VM : ViewModel> appViewModel(key: String? = null, crossinline create: () -> VM): VM =
    viewModel(key = key, factory = viewModelFactory { initializer { create() } })

@Composable
fun AppRoot(
    container: AppContainer,
    deepLinks: StateFlow<DeepLink?>,
    onDeepLinkHandled: () -> Unit,
) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val pending by deepLinks.collectAsState()
    val settings by container.settings.settings.collectAsState(initial = null)

    // Beim ersten Start: Einrichtung (Benachrichtigungen, App nicht pausieren, Akku …)
    LaunchedEffect(settings?.onboardingDone) {
        if (settings?.onboardingDone == false && currentRoute?.startsWith("setup") != true) {
            nav.navigate(Routes.setup(first = true)) { launchSingleTop = true }
        }
    }

    LaunchedEffect(pending) {
        when (val link = pending) {
            is DeepLink.VoucherDetail -> nav.navigate(Routes.detail(link.id)) { launchSingleTop = true }
            DeepLink.Summary -> nav.switchTab(Routes.SUMMARY)
            DeepLink.FromShare -> nav.navigate(Routes.EDIT_SHARED)
            null -> return@LaunchedEffect
        }
        onDeepLinkHandled()
    }

    CompositionLocalProvider(LocalIconOverrides provides (settings?.iconOverrides ?: emptyMap())) {

    Scaffold(
        bottomBar = {
            if (topLevel.any { it.route == currentRoute }) {
                NavigationBar {
                    topLevel.forEach { item ->
                        NavigationBarItem(
                            selected = currentRoute == item.route,
                            onClick = { nav.switchTab(item.route) },
                            icon = { Icon(item.icon, contentDescription = null) },
                            label = { Text(item.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        // Nur unten auffüllen (Navigationsleiste); oben kümmern sich die einzelnen Seiten selbst.
        val bottom = PaddingValues(bottom = padding.calculateBottomPadding())
        NavHost(
            navController = nav,
            startDestination = Routes.WALLET,
            modifier = Modifier.padding(bottom).consumeWindowInsets(bottom),
        ) {
            composable(Routes.WALLET) {
                WalletScreen(
                    container = container,
                    onOpen = { nav.navigate(Routes.detail(it)) },
                    onAdd = { direction -> nav.navigate(Routes.edit(direction = direction)) },
                    onOpenSetup = { nav.navigate(Routes.setup(first = false)) },
                )
            }
            composable(Routes.MAP) {
                VoucherMapScreen(container = container, onOpen = { nav.navigate(Routes.detail(it)) })
            }
            composable(Routes.SUMMARY) {
                SummaryScreen(
                    container = container,
                    onOpen = { nav.navigate(Routes.detail(it)) },
                    onOpenPerson = { nav.navigate(Routes.person(it)) },
                )
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(container = container, onOpenSetup = { nav.navigate(Routes.setup(first = false)) })
            }
            composable(
                Routes.SETUP,
                arguments = listOf(navArgument("first") { type = NavType.BoolType; defaultValue = false }),
            ) { entry ->
                val first = entry.arguments?.getBoolean("first") ?: false
                SetupScreen(container = container, firstRun = first, onDone = {
                    if (!nav.popBackStack()) nav.navigate(Routes.WALLET)
                })
            }
            composable(Routes.PERSON, arguments = listOf(navArgument("key") { type = NavType.StringType })) { entry ->
                PersonScreen(
                    container = container,
                    personKey = entry.arguments?.getString("key").orEmpty(),
                    onBack = { nav.popBackStack() },
                    onOpen = { nav.navigate(Routes.detail(it)) },
                )
            }
            composable(Routes.EDIT_SHARED) {
                VoucherEditScreen(
                    container = container,
                    id = 0L,
                    initialDirection = VoucherDirection.RECEIVED,
                    fromShare = true,
                    onDone = { savedId ->
                        nav.popBackStack()
                        nav.navigate(Routes.detail(savedId))
                    },
                    onCancel = { nav.popBackStack() },
                    onOpenExisting = { existing ->
                        nav.popBackStack()
                        nav.navigate(Routes.detail(existing))
                    },
                )
            }
            composable(Routes.DETAIL, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                val id = entry.arguments?.getLong("id") ?: 0L
                VoucherDetailScreen(
                    container = container,
                    id = id,
                    onBack = { nav.popBackStack() },
                    onEdit = { nav.navigate(Routes.edit(id)) },
                    onShowPhoto = { side -> nav.navigate(Routes.photo(id, side)) },
                    onOpenPerson = { key -> nav.navigate(Routes.person(key)) },
                )
            }
            composable(
                Routes.EDIT,
                arguments = listOf(
                    navArgument("id") { type = NavType.LongType },
                    navArgument("direction") { type = NavType.StringType; nullable = true; defaultValue = null },
                ),
            ) { entry ->
                val id = entry.arguments?.getLong("id") ?: 0L
                val direction = entry.arguments?.getString("direction")
                    ?.let { runCatching { VoucherDirection.valueOf(it) }.getOrNull() }
                VoucherEditScreen(
                    container = container,
                    id = id,
                    initialDirection = direction ?: VoucherDirection.RECEIVED,
                    onDone = { savedId ->
                        nav.popBackStack()
                        if (id == 0L) nav.navigate(Routes.detail(savedId))
                    },
                    onCancel = { nav.popBackStack() },
                    onOpenExisting = { existing ->
                        nav.popBackStack()
                        nav.navigate(Routes.detail(existing))
                    },
                )
            }
            composable(
                Routes.PHOTO,
                arguments = listOf(
                    navArgument("id") { type = NavType.LongType },
                    navArgument("side") { type = NavType.StringType },
                ),
            ) { entry ->
                PhotoViewerScreen(
                    container = container,
                    id = entry.arguments?.getLong("id") ?: 0L,
                    initialSide = entry.arguments?.getString("side") ?: "front",
                    onBack = { nav.popBackStack() },
                )
            }
        }
    }
    }
}

private fun NavHostController.switchTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
