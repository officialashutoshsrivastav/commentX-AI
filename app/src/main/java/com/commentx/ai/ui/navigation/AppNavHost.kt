package com.commentx.ai.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.commentx.ai.domain.model.AppSettings
import com.commentx.ai.domain.model.ThemeMode
import com.commentx.ai.domain.repository.SettingsRepository
import com.commentx.ai.ui.dashboard.DashboardScreen
import com.commentx.ai.ui.history.HistoryScreen
import com.commentx.ai.ui.onboarding.OnboardingScreen
import com.commentx.ai.ui.profile.ProfileScreen
import com.commentx.ai.ui.settings.SettingsScreen
import com.commentx.ai.ui.splash.SplashScreen
import com.commentx.ai.ui.theme.CommentXTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

object Routes {
    const val SPLASH = "splash"
    const val ONBOARDING = "onboarding"
    const val DASHBOARD = "dashboard"
    const val HISTORY = "history"
    const val PROFILE = "profile"
    const val SETTINGS = "settings"
}

@HiltViewModel
class MainViewModel @Inject constructor(settingsRepo: SettingsRepository) : ViewModel() {
    /** null until DataStore has delivered the first value. */
    val settings: StateFlow<AppSettings?> =
        settingsRepo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.DASHBOARD, "Home", Icons.Rounded.AutoAwesome),
    Tab(Routes.HISTORY, "History", Icons.Rounded.History),
    Tab(Routes.PROFILE, "Profile", Icons.Rounded.Person),
    Tab(Routes.SETTINGS, "Settings", Icons.Rounded.Settings),
)

@Composable
fun AppRoot(vm: MainViewModel = hiltViewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    CommentXTheme(settings?.themeMode ?: ThemeMode.DARK) {
        AppNav(settings)
    }
}

@Composable
private fun AppNav(settings: AppSettings?) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val showBar = tabs.any { it.route == route }

    fun go(route: String) = nav.navigate(route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBar) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = route == tab.route,
                            onClick = { go(tab.route) },
                            icon = { Icon(tab.icon, null) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = Routes.SPLASH, modifier = Modifier.padding(padding)) {
            composable(Routes.SPLASH) {
                SplashScreen(ready = settings != null) {
                    val next = if (settings?.onboardingDone == true) Routes.DASHBOARD else Routes.ONBOARDING
                    nav.navigate(next) { popUpTo(Routes.SPLASH) { inclusive = true } }
                }
            }
            composable(Routes.ONBOARDING) {
                OnboardingScreen(onDone = {
                    nav.navigate(Routes.DASHBOARD) { popUpTo(Routes.ONBOARDING) { inclusive = true } }
                })
            }
            composable(Routes.DASHBOARD) { DashboardScreen(onOpenProfile = { go(Routes.PROFILE) }, onOpenSettings = { go(Routes.SETTINGS) }) }
            composable(Routes.HISTORY) { HistoryScreen() }
            composable(Routes.PROFILE) { ProfileScreen() }
            composable(Routes.SETTINGS) { SettingsScreen() }
        }
    }
}
