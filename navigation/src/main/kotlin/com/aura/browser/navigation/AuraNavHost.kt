package com.aura.browser.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.aura.browser.feature.bookmarks.ui.BookmarksScreen
import com.aura.browser.feature.browser.ui.BrowserScreen
import com.aura.browser.feature.downloads.ui.DownloadsScreen
import com.aura.browser.feature.extensions.ui.ExtensionsScreen
import com.aura.browser.feature.filemanager.ui.FileManagerScreen
import com.aura.browser.feature.history.ui.HistoryScreen
import com.aura.browser.feature.home.ui.HomeScreen
import com.aura.browser.feature.privacy.ui.PasswordsScreen
import com.aura.browser.feature.privacy.ui.PrivacyDashboardScreen
import com.aura.browser.feature.settings.ui.SettingsScreen
import com.aura.browser.feature.tabs.ui.TabsScreen

@Composable
fun AuraNavHost(
    navController: NavHostController,
    onOpenUrl: (String) -> Unit,
    onOpenSite: (String) -> Unit,
    onRequestPip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val openInBrowser: (String) -> Unit = { url ->
        onOpenUrl(url)
        navController.openBrowser()
    }
    val openSite: (String) -> Unit = { url ->
        onOpenSite(url)
        navController.openBrowser()
    }

    NavHost(
        navController = navController,
        startDestination = AuraDestination.HOME.route,
        modifier = modifier,
    ) {
        composable(AuraDestination.HOME.route) {
            HomeScreen(
                onLaunchUrl = openInBrowser,
                onOpenSite = openSite,
                onNavigateTabs = { navController.navigate(AuraDestination.TABS.route) },
                onNavigatePasswords = { navController.navigate(AuraDestination.PASSWORDS.route) },
                onNavigateExtensions = { navController.navigate(AuraDestination.EXTENSIONS.route) },
                onNavigateBookmarks = { navController.navigate(AuraDestination.BOOKMARKS.route) },
                onNavigateHistory = { navController.navigate(AuraDestination.HISTORY.route) },
                onNavigateDownloads = { navController.navigate(AuraDestination.DOWNLOADS.route) },
                onNavigateFileManager = { navController.navigate(AuraDestination.FILE_MANAGER.route) },
                onNavigatePrivacy = { navController.navigate(AuraDestination.PRIVACY.route) },
                onNavigateSettings = { navController.navigate(AuraDestination.SETTINGS.route) },
            )
        }

        composable(AuraDestination.BROWSER.route) {
            BrowserScreen(
                onExit = {
                    if (!navController.popBackStack(AuraDestination.HOME.route, inclusive = false)) {
                        navController.navigateTopLevel(AuraDestination.HOME.route)
                    }
                },
                onOpenTabs = { navController.navigate(AuraDestination.TABS.route) },
                onOpenExtensions = { navController.navigate(AuraDestination.EXTENSIONS.route) },
                onOpenDownloads = { navController.navigate(AuraDestination.DOWNLOADS.route) },
                onOpenPrivacy = { navController.navigate(AuraDestination.PRIVACY.route) },
                onOpenPasswords = { navController.navigate(AuraDestination.PASSWORDS.route) },
                onOpenSettings = { navController.navigate(AuraDestination.SETTINGS.route) },
                onRequestPip = onRequestPip,
            )
        }

        composable(AuraDestination.TABS.route) {
            TabsScreen(
                onTabSelected = { navController.openBrowser() },
            )
        }

        composable(AuraDestination.EXTENSIONS.route) {
            ExtensionsScreen()
        }

        composable(AuraDestination.BOOKMARKS.route) {
            BookmarksScreen(onOpenUrl = openInBrowser)
        }

        composable(AuraDestination.HISTORY.route) {
            HistoryScreen(onOpenUrl = openInBrowser)
        }

        composable(AuraDestination.DOWNLOADS.route) {
            DownloadsScreen()
        }

        composable(AuraDestination.FILE_MANAGER.route) {
            FileManagerScreen()
        }

        composable(AuraDestination.PRIVACY.route) {
            PrivacyDashboardScreen()
        }

        composable(AuraDestination.PASSWORDS.route) {
            PasswordsScreen(
                onBack = { navController.popBackStack() },
                onOpenSite = openSite,
            )
        }

        composable(AuraDestination.SETTINGS.route) {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                onOpenGoogleSignIn = { openSite("https://accounts.google.com/ServiceLogin?continue=https%3A%2F%2Fmail.google.com%2Fmail%2Fu%2F0%2F") },
                onOpenPasswords = { navController.navigate(AuraDestination.PASSWORDS.route) },
            )
        }
    }
}

fun NavHostController.openBrowser() {
    if (!popBackStack(AuraDestination.BROWSER.route, inclusive = false)) {
        navigate(AuraDestination.BROWSER.route) { launchSingleTop = true }
    }
}

fun NavHostController.navigateTopLevel(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
