package com.apkmodifier.app.ui.navigation

import android.net.Uri
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.apkmodifier.app.R
import com.apkmodifier.app.core.di.AppViewModelFactory
import com.apkmodifier.app.ui.screens.analysis.ApkAnalysisScreen
import com.apkmodifier.app.ui.screens.analysis.ApkAnalysisViewModel
import com.apkmodifier.app.ui.screens.details.ModificationDetailsScreen
import com.apkmodifier.app.ui.screens.details.ModificationDetailsViewModel
import com.apkmodifier.app.ui.screens.home.HomeScreen
import com.apkmodifier.app.ui.screens.home.HomeViewModel
import com.apkmodifier.app.ui.screens.library.LibraryScreen
import com.apkmodifier.app.ui.screens.library.LibraryViewModel
import com.apkmodifier.app.ui.screens.processing.ProcessingScreen
import com.apkmodifier.app.ui.screens.processing.ProcessingViewModel
import com.apkmodifier.app.ui.screens.results.ResultsScreen
import com.apkmodifier.app.ui.screens.results.ResultsViewModel
import com.apkmodifier.app.ui.screens.settings.SettingsScreen
import com.apkmodifier.app.ui.screens.settings.SettingsViewModel
import com.apkmodifier.app.ui.theme.LocalExtendedColors

private data class TopLevelNavItem(
    val routePattern: String,
    val navigateRoute: String,
    val labelRes: Int,
    val icon: ImageVector
)

@Composable
fun ApkModifierNavHost(
    viewModelFactory: AppViewModelFactory
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val topLevelItems = listOf(
        TopLevelNavItem(Screen.Home.route, Screen.Home.route, R.string.nav_home, Icons.Outlined.Home),
        TopLevelNavItem(Screen.Library.route, Screen.Library.createRoute(false), R.string.nav_library, Icons.AutoMirrored.Outlined.LibraryBooks),
        TopLevelNavItem(Screen.Results.route, Screen.Results.createRoute(), R.string.nav_results, Icons.Outlined.Assessment),
        TopLevelNavItem(Screen.Settings.route, Screen.Settings.route, R.string.nav_settings, Icons.Outlined.Settings)
    )

    val showChromeNav = topLevelItems.any { it.routePattern == currentRoute }

    val navigateTopLevel: (String) -> Unit = { targetRoute ->
        navController.navigate(targetRoute) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 760.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (showChromeNav && useRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.background
                ) {
                    val railColors = NavigationRailItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer
                    )
                    topLevelItems.forEach { item ->
                        NavigationRailItem(
                            selected = currentRoute == item.routePattern,
                            onClick = { navigateTopLevel(item.navigateRoute) },
                            icon = { Icon(item.icon, contentDescription = null) },
                            label = { Text(stringResource(item.labelRes)) },
                            colors = railColors
                        )
                    }
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Box(modifier = Modifier.weight(1f)) {
                    NavHost(
                        navController = navController,
                        startDestination = Screen.Home.route,
                        enterTransition = { fadeIn() },
                        exitTransition = { fadeOut() },
                        popEnterTransition = { EnterTransition.None + fadeIn() },
                        popExitTransition = { ExitTransition.None + fadeOut() }
                    ) {
                        composable(Screen.Home.route) {
                            val vm: HomeViewModel = viewModel(factory = viewModelFactory)
                            HomeScreen(
                                viewModel = vm,
                                onOpenAnalysis = { navController.navigate(Screen.ApkAnalysis.route) },
                                onOpenLibrary = { compatOnly ->
                                    navController.navigate(Screen.Library.createRoute(compatOnly))
                                },
                                onOpenModificationDetails = { modId ->
                                    navController.navigate(Screen.ModificationDetails.createRoute(modId))
                                }
                            )
                        }

                        composable(
                            route = Screen.Library.route,
                            arguments = listOf(
                                navArgument("compatibleOnly") {
                                    type = NavType.BoolType
                                    defaultValue = false
                                }
                            )
                        ) { entry ->
                            val compatibleOnly = entry.arguments?.getBoolean("compatibleOnly") ?: false
                            val vm: LibraryViewModel = viewModel(factory = viewModelFactory)
                            LibraryScreen(
                                viewModel = vm,
                                initialCompatibleOnly = compatibleOnly,
                                onOpenModificationDetails = { modId ->
                                    navController.navigate(Screen.ModificationDetails.createRoute(modId))
                                }
                            )
                        }

                        composable(Screen.ApkAnalysis.route) {
                            val vm: ApkAnalysisViewModel = viewModel(factory = viewModelFactory)
                            ApkAnalysisScreen(
                                viewModel = vm,
                                onBack = { navController.popBackStack() },
                                onBrowseCompatibleMods = {
                                    navController.navigate(Screen.Library.createRoute(compatibleOnly = true))
                                }
                            )
                        }

                        composable(
                            route = Screen.ModificationDetails.route,
                            arguments = listOf(
                                navArgument("modificationId") { type = NavType.StringType }
                            )
                        ) { entry ->
                            val modId = Uri.decode(entry.arguments?.getString("modificationId").orEmpty())
                            val vm: ModificationDetailsViewModel = viewModel(factory = viewModelFactory)
                            ModificationDetailsScreen(
                                viewModel = vm,
                                modificationId = modId,
                                onBack = { navController.popBackStack() },
                                onApplyModification = { id ->
                                    navController.navigate(Screen.Processing.createRoute(id))
                                }
                            )
                        }

                        composable(
                            route = Screen.Processing.route,
                            arguments = listOf(
                                navArgument("modificationId") { type = NavType.StringType }
                            )
                        ) { entry ->
                            val modId = Uri.decode(entry.arguments?.getString("modificationId").orEmpty())
                            val vm: ProcessingViewModel = viewModel(factory = viewModelFactory)
                            ProcessingScreen(
                                viewModel = vm,
                                modificationId = modId,
                                onBack = { navController.popBackStack() },
                                onOpenResults = { runId ->
                                    navController.navigate(Screen.Results.createRoute(runId)) {
                                        popUpTo(Screen.Processing.route) { inclusive = true }
                                    }
                                }
                            )
                        }

                        composable(
                            route = Screen.Results.route,
                            arguments = listOf(
                                navArgument("runId") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                }
                            )
                        ) { entry ->
                            val runId = entry.arguments?.getString("runId")?.let(Uri::decode)
                            val vm: ResultsViewModel = viewModel(factory = viewModelFactory)
                            ResultsScreen(
                                viewModel = vm,
                                initialRunId = runId
                            )
                        }

                        composable(Screen.Settings.route) {
                            val vm: SettingsViewModel = viewModel(factory = viewModelFactory)
                            SettingsScreen(viewModel = vm)
                        }
                    }
                }

                if (showChromeNav && !useRail) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(LocalExtendedColors.current.border)
                    )
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.background
                    ) {
                        val barColors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer
                        )
                        topLevelItems.forEach { item ->
                            NavigationBarItem(
                                selected = currentRoute == item.routePattern,
                                onClick = { navigateTopLevel(item.navigateRoute) },
                                icon = { Icon(item.icon, contentDescription = null) },
                                label = { Text(stringResource(item.labelRes)) },
                                colors = barColors
                            )
                        }
                    }
                }
            }
        }
    }
}
