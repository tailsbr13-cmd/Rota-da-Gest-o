package br.com.rotadagestao.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import br.com.rotadagestao.ui.screens.AboutScreen
import br.com.rotadagestao.ui.screens.BackupScreen
import br.com.rotadagestao.ui.screens.ExpenseFormScreen
import br.com.rotadagestao.ui.screens.ExpensesScreen
import br.com.rotadagestao.ui.screens.FuelFormScreen
import br.com.rotadagestao.ui.screens.HomeScreen
import br.com.rotadagestao.ui.screens.MaintenanceFormScreen
import br.com.rotadagestao.ui.screens.PrivacyScreen
import br.com.rotadagestao.ui.screens.RecurringFormScreen
import br.com.rotadagestao.ui.screens.ReportsScreen
import br.com.rotadagestao.ui.screens.SettingsScreen
import br.com.rotadagestao.ui.screens.TripDetailScreen
import br.com.rotadagestao.ui.screens.TripFormScreen
import br.com.rotadagestao.ui.screens.TripsScreen
import br.com.rotadagestao.ui.screens.TruckFormScreen
import br.com.rotadagestao.ui.screens.TrucksScreen
import br.com.rotadagestao.ui.screens.UpdateScreen
import br.com.rotadagestao.ui.screens.SupportScreen
import br.com.rotadagestao.ui.theme.RotaTheme

/** Rotas de navegação. Parâmetros opcionais usam -1 como "nenhum". */
object Routes {
    const val HOME = "home"
    const val TRIPS = "trips"
    const val EXPENSES = "expenses"
    const val REPORTS = "reports"
    const val SETTINGS = "settings"
    const val TRUCKS = "trucks"
    const val BACKUP = "backup"
    const val PRIVACY = "privacy"
    const val ABOUT = "about"
    const val UPDATES = "updates"
    const val SUPPORT = "support"

    fun tripForm(id: Long = -1, returnOf: Long = -1) = "trip/edit?id=$id&returnOf=$returnOf"
    fun tripDetail(id: Long) = "tripdetail/$id"
    fun fuelForm(id: Long = -1, tripId: Long = -1) = "fuel/edit?id=$id&tripId=$tripId"
    fun expenseForm(id: Long = -1, tripId: Long = -1) = "expense/edit?id=$id&tripId=$tripId"
    fun maintForm(id: Long = -1) = "maint/edit?id=$id"
    fun recurringForm(id: Long = -1) = "recurring/edit?id=$id"
    fun truckForm(id: Long = -1) = "truck/edit?id=$id"
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.HOME, "Início", Icons.Default.Home),
    Tab(Routes.TRIPS, "Viagens", Icons.Default.LocalShipping),
    Tab(Routes.EXPENSES, "Despesas", Icons.Default.ReceiptLong),
    Tab(Routes.REPORTS, "Relatórios", Icons.Default.Assessment),
    Tab(Routes.SETTINGS, "Ajustes", Icons.Default.Settings)
)

@Composable
/**
 * @param startRoute aba inicial (padrão: Início).
 * @param openRoute tela aberta logo em seguida (usado para gerar as capturas da loja).
 * @param tripsTab aba inicial da tela de Viagens (0 = viagens, 1 = abastecimentos).
 */
fun RotaApp(vm: AppViewModel, startRoute: String = Routes.HOME, openRoute: String? = null, tripsTab: Int = 0) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val openReport by vm.openReport.collectAsStateWithLifecycle()
    val openUpdates by vm.openUpdates.collectAsStateWithLifecycle()
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }

    // Pede a permissão de notificação uma única vez (Android 13+), para o fechamento mensal.
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.setAskedNotificationPermission()
        if (!granted) vm.toast("Sem permissão, o fechamento mensal não aparecerá nas notificações. Ative em Ajustes quando quiser.")
    }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 && !settings.askedNotificationPermission) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(message) {
        val m = message
        if (m != null) {
            snackbar.showSnackbar(m)
            vm.messageShown()
        }
    }
    LaunchedEffect(openUpdates) {
        if (openUpdates) nav.navigate(Routes.UPDATES) { launchSingleTop = true }
    }
    LaunchedEffect(openReport) {
        if (openReport != null) nav.navigate(Routes.REPORTS) { launchSingleTop = true }
    }

    RotaTheme(settings.theme) {
        val backStack by nav.currentBackStackEntryAsState()
        val current = backStack?.destination?.route
        val showBar = tabs.any { it.route == current }
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                if (showBar) NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    tabs.forEach { t ->
                        NavigationBarItem(
                            selected = current == t.route,
                            onClick = { nav.goTab(t.route) },
                            icon = { Icon(t.icon, contentDescription = t.label) },
                            label = { Text(t.label, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary
                            )
                        )
                    }
                }
            }
        ) { inner ->
            Box(Modifier.fillMaxSize().padding(bottom = inner.calculateBottomPadding()).consumeWindowInsets(inner)) {
                AppNavHost(nav, vm, startRoute, tripsTab, openRoute)
            }
        }
    }
}

private fun NavHostController.goTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
private fun AppNavHost(nav: NavHostController, vm: AppViewModel, startRoute: String, tripsTab: Int, openRoute: String?) {
    val back: () -> Unit = { nav.popBackStack() }
    val idArg = navArgument("id") { type = NavType.LongType; defaultValue = -1L }
    val tripArg = navArgument("tripId") { type = NavType.LongType; defaultValue = -1L }

    NavHost(
        navController = nav,
        startDestination = startRoute,
        enterTransition = { fadeIn() + slideInHorizontally { it / 12 } },
        exitTransition = { fadeOut() },
        popEnterTransition = { fadeIn() },
        popExitTransition = { fadeOut() + slideOutHorizontally { it / 12 } }
    ) {
        composable(Routes.HOME) {
            HomeScreen(vm, onNewTrip = { nav.navigate(Routes.tripForm()) }, onNewTruck = { nav.navigate(Routes.truckForm()) },
                onOpenTrips = { nav.goTab(Routes.TRIPS) }, onRestore = { nav.navigate(Routes.BACKUP) },
                onUpdates = { nav.navigate(Routes.UPDATES) })
        }
        composable(Routes.TRIPS) {
            TripsScreen(
                vm,
                initialTab = tripsTab,
                onNewTrip = { nav.navigate(Routes.tripForm()) },
                onOpenTrip = { nav.navigate(Routes.tripDetail(it)) },
                onNewFuel = { nav.navigate(Routes.fuelForm()) },
                onOpenFuel = { nav.navigate(Routes.fuelForm(id = it)) },
                onNewTruck = { nav.navigate(Routes.truckForm()) }
            )
        }
        composable(Routes.EXPENSES) {
            ExpensesScreen(
                vm,
                onNewExpense = { nav.navigate(Routes.expenseForm()) },
                onOpenExpense = { nav.navigate(Routes.expenseForm(id = it)) },
                onNewMaint = { nav.navigate(Routes.maintForm()) },
                onOpenMaint = { nav.navigate(Routes.maintForm(it)) },
                onNewRecurring = { nav.navigate(Routes.recurringForm()) },
                onOpenRecurring = { nav.navigate(Routes.recurringForm(it)) }
            )
        }
        composable(Routes.REPORTS) { ReportsScreen(vm) }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                vm,
                onTrucks = { nav.navigate(Routes.TRUCKS) },
                onBackup = { nav.navigate(Routes.BACKUP) },
                onReports = { nav.goTab(Routes.REPORTS) },
                onPrivacy = { nav.navigate(Routes.PRIVACY) },
                onAbout = { nav.navigate(Routes.ABOUT) },
                onUpdates = { nav.navigate(Routes.UPDATES) },
                onSupport = { nav.navigate(Routes.SUPPORT) }
            )
        }
        composable(Routes.TRUCKS) {
            TrucksScreen(vm, onBack = back, onNew = { nav.navigate(Routes.truckForm()) }, onOpen = { nav.navigate(Routes.truckForm(it)) })
        }
        composable("truck/edit?id={id}", arguments = listOf(idArg)) { e ->
            TruckFormScreen(vm, id = e.arguments?.getLong("id") ?: -1L, onBack = back)
        }
        composable(
            "trip/edit?id={id}&returnOf={returnOf}",
            arguments = listOf(idArg, navArgument("returnOf") { type = NavType.LongType; defaultValue = -1L })
        ) { e ->
            TripFormScreen(
                vm,
                id = e.arguments?.getLong("id") ?: -1L,
                returnOf = e.arguments?.getLong("returnOf") ?: -1L,
                onBack = back,
                onSavedWithFuel = { tripId ->
                    nav.popBackStack()
                    nav.navigate(Routes.fuelForm(tripId = tripId))
                }
            )
        }
        composable("tripdetail/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { e ->
            val id = e.arguments?.getLong("id") ?: -1L
            TripDetailScreen(
                vm, id = id, onBack = back,
                onEdit = { nav.navigate(Routes.tripForm(id = id)) },
                onAddFuel = { nav.navigate(Routes.fuelForm(tripId = id)) },
                onAddExpense = { nav.navigate(Routes.expenseForm(tripId = id)) },
                onOpenFuel = { nav.navigate(Routes.fuelForm(id = it)) },
                onOpenExpense = { nav.navigate(Routes.expenseForm(id = it)) },
                onRegisterReturn = { nav.navigate(Routes.tripForm(returnOf = id)) },
                onOpenTrip = { nav.navigate(Routes.tripDetail(it)) }
            )
        }
        composable("fuel/edit?id={id}&tripId={tripId}", arguments = listOf(idArg, tripArg)) { e ->
            FuelFormScreen(vm, id = e.arguments?.getLong("id") ?: -1L, tripId = e.arguments?.getLong("tripId") ?: -1L, onBack = back)
        }
        composable("expense/edit?id={id}&tripId={tripId}", arguments = listOf(idArg, tripArg)) { e ->
            ExpenseFormScreen(vm, id = e.arguments?.getLong("id") ?: -1L, tripId = e.arguments?.getLong("tripId") ?: -1L, onBack = back)
        }
        composable("maint/edit?id={id}", arguments = listOf(idArg)) { e ->
            MaintenanceFormScreen(vm, id = e.arguments?.getLong("id") ?: -1L, onBack = back)
        }
        composable("recurring/edit?id={id}", arguments = listOf(idArg)) { e ->
            RecurringFormScreen(vm, id = e.arguments?.getLong("id") ?: -1L, onBack = back)
        }
        composable(Routes.BACKUP) { BackupScreen(vm, onBack = back) }
        composable(Routes.PRIVACY) { PrivacyScreen(onBack = back) }
        composable(Routes.ABOUT) { AboutScreen(onBack = back) }
        composable(Routes.UPDATES) { UpdateScreen(vm, onBack = back) }
        composable(Routes.SUPPORT) { SupportScreen(vm, onBack = back) }
    }
    // Abre uma tela específica logo depois de montar a navegação (usado nas capturas da loja).
    LaunchedEffect(openRoute) { if (openRoute != null) nav.navigate(openRoute) }
}
