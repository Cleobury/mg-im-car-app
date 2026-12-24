package dev.mgwidget.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.material3.LocalContentColor
import androidx.activity.SystemBarStyle
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeChild
import dev.chrisbanes.haze.haze
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController

private enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    Home("home", "Home", Icons.Outlined.Home),
    Controls("controls", "Controls", Icons.Outlined.Tune),
    Climate("climate", "Climate", Icons.Outlined.Thermostat),
    Charging("charging", "Charging", Icons.Outlined.Bolt),
    Map("map", "Map", Icons.Outlined.LocationOn),
}

private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_DIAGNOSTICS = "diagnostics"
private const val ROUTE_EFFICIENCY = "efficiency"
private const val ROUTE_DETAILS = "details"

class MainActivity : ComponentActivity() {
    private val vm: CarViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The wave headers are dark blue in both themes, so the status bar icons are always light.
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        dev.mgwidget.BackgroundRefresh.schedule(this)
        setContent {
            val dark = when (vm.themeMode) {
                "light" -> false
                "system" -> isSystemInDarkTheme()
                else -> true
            }
            CarTheme(dark) { App(vm) }
        }
    }
}

@Composable
private fun App(vm: CarViewModel) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val tab = Tab.entries.firstOrNull { it.route == route }

    // Refresh on every return to the app and while it stays on screen; stops when it leaves the screen.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { vm.keepFresh() } }

    LaunchedEffect(vm.configured) {
        if (!vm.configured && route != ROUTE_SETTINGS) nav.navigate(ROUTE_SETTINGS)
    }

    fun goTab(t: Tab) = nav.navigate(t.route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    val showBar = vm.configured && (tab != null || route == null)
    val barSpace = if (showBar) 86.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() else WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val back = { nav.popBackStack(); Unit }
    val blur = remember { HazeState() }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().haze(blur)) {
            Backdrop()
            // Screens run on underneath the floating bar and leave room for it at their end.
            CompositionLocalProvider(LocalBottomSpace provides barSpace, LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                NavHost(nav, startDestination = Tab.Home.route) {
                    composable(Tab.Home.route) {
                        HomeScreen(
                            vm,
                            onEfficiency = { nav.navigate(ROUTE_EFFICIENCY) },
                            onSettings = { nav.navigate(ROUTE_SETTINGS) },
                            onDetails = { nav.navigate(ROUTE_DETAILS) },
                        )
                    }
                    composable(Tab.Controls.route) { Page("Controls", null) { ControlsScreen(vm) } }
                    composable(Tab.Climate.route) { Page("Climate", null) { ClimateScreen(vm) } }
                    composable(Tab.Charging.route) {
                        Page("Charging", null, hero = { BatteryHero(vm.snapshot, vm.useMiles) }) { ChargingScreen(vm) }
                    }
                    composable(Tab.Map.route) { Page("Map", null) { MapScreen(vm) } }
                    composable(ROUTE_DETAILS) { Page("Car details", back) { DetailsScreen(vm) } }
                    composable(ROUTE_EFFICIENCY) { Page("Efficiency", back) { EfficiencyScreen(vm) } }
                    composable(ROUTE_DIAGNOSTICS) { Page("Diagnostics", back) { DiagnosticsScreen(vm) } }
                    composable(ROUTE_SETTINGS) {
                        Page("Settings", back.takeIf { vm.configured }) {
                            SettingsScreen(vm, onSignedIn = { goTab(Tab.Home) }, onDiagnostics = { nav.navigate(ROUTE_DIAGNOSTICS) })
                        }
                    }
                }
            }
        }
        if (showBar) TabBar(tab, ::goTab, blur, Modifier.align(Alignment.BottomCenter))
    }
}

/** A floating pill; only the current tab spells out its name. */
@Composable
private fun TabBar(current: Tab?, onSelect: (Tab) -> Unit, blur: HazeState, modifier: Modifier) {
    val bg = MaterialTheme.colorScheme.background
    Box(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Box(
            Modifier
                .clip(CircleShape)
                .hazeChild(blur, HazeStyle(backgroundColor = bg, tint = HazeTint(bg.copy(alpha = 0.55f)), blurRadius = 24.dp, noiseFactor = 0f))
                .glass(CircleShape),
        ) {
            Row(Modifier.fillMaxWidth().padding(6.dp).selectableGroup(), Arrangement.SpaceBetween) {
                Tab.entries.forEach { t ->
                    val on = t == current
                    Row(
                        Modifier
                            .clip(CircleShape)
                            .then(if (on) Modifier.background(BlueFill) else Modifier)
                            .selectable(selected = on, role = Role.Tab) { onSelect(t) }
                            .semantics { contentDescription = t.label }
                            .animateContentSize()
                            .height(52.dp)
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val tint = if (on) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                        Icon(t.icon, null, tint = tint)
                        if (on) Text(t.label, style = MaterialTheme.typography.labelLarge, color = tint, maxLines = 1)
                    }
                }
            }
        }
    }
}
