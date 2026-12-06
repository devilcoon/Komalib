package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.model.AppThemeMode
import com.example.data.preferences.UserSettings
import com.example.ui.detail.TitleDetailScreen
import com.example.ui.detail.TitleDetailViewModel
import com.example.ui.library.LibraryScreen
import com.example.ui.library.LibraryViewModel
import com.example.ui.reader.ReaderScreen
import com.example.ui.reader.ReaderViewModel
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.SettingsViewModel
import com.example.ui.theme.KomaLibTheme

object AppRoutes {
    const val LIBRARY = "library"
    const val SETTINGS = "settings"
    const val TITLE_DETAIL = "title/{titleId}"
    const val READER = "reader/{chapterId}"

    fun titleDetail(titleId: Long) = "title/$titleId"
    fun reader(chapterId: Long) = "reader/$chapterId"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as KomaLibApp

        setContent {
            val settings by app.settingsRepository.settingsFlow.collectAsStateWithLifecycle(
                initialValue = UserSettings()
            )
            val isDark = when (settings.themeMode) {
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            LaunchedEffect(isDark) {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !isDark
                    isAppearanceLightNavigationBars = !isDark
                }
            }

            KomaLibTheme(themeMode = settings.themeMode) {
                KomaLibAppContent(app = app)
            }
        }
    }
}

@Composable
private fun KomaLibAppContent(app: KomaLibApp) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val showTopLevelNav = currentRoute == AppRoutes.LIBRARY || currentRoute == AppRoutes.SETTINGS

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            bottomBar = {
                if (showTopLevelNav && !useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        NavigationBarItem(
                            selected = currentRoute == AppRoutes.LIBRARY,
                            onClick = {
                                navController.navigate(AppRoutes.LIBRARY) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == AppRoutes.LIBRARY) {
                                        Icons.Filled.CollectionsBookmark
                                    } else {
                                        Icons.Outlined.CollectionsBookmark
                                    },
                                    contentDescription = stringResource(R.string.nav_library)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_library)) },
                            modifier = Modifier.testTag("nav_library_tab")
                        )
                        NavigationBarItem(
                            selected = currentRoute == AppRoutes.SETTINGS,
                            onClick = {
                                navController.navigate(AppRoutes.SETTINGS) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == AppRoutes.SETTINGS) {
                                        Icons.Filled.Settings
                                    } else {
                                        Icons.Outlined.Settings
                                    },
                                    contentDescription = stringResource(R.string.nav_settings)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_settings)) },
                            modifier = Modifier.testTag("nav_settings_tab")
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = if (showTopLevelNav && !useRail) innerPadding.calculateBottomPadding() else 0.dp)
            ) {
                if (showTopLevelNav && useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        NavigationRailItem(
                            selected = currentRoute == AppRoutes.LIBRARY,
                            onClick = {
                                navController.navigate(AppRoutes.LIBRARY) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == AppRoutes.LIBRARY) {
                                        Icons.Filled.CollectionsBookmark
                                    } else {
                                        Icons.Outlined.CollectionsBookmark
                                    },
                                    contentDescription = stringResource(R.string.nav_library)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_library)) }
                        )
                        NavigationRailItem(
                            selected = currentRoute == AppRoutes.SETTINGS,
                            onClick = {
                                navController.navigate(AppRoutes.SETTINGS) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == AppRoutes.SETTINGS) {
                                        Icons.Filled.Settings
                                    } else {
                                        Icons.Outlined.Settings
                                    },
                                    contentDescription = stringResource(R.string.nav_settings)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_settings)) }
                        )
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = AppRoutes.LIBRARY,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(AppRoutes.LIBRARY) {
                        val vm: LibraryViewModel = viewModel(
                            factory = LibraryViewModel.Factory(
                                repository = app.mangaRepository,
                                settingsRepository = app.settingsRepository
                            )
                        )
                        LibraryScreen(
                            viewModel = vm,
                            onTitleClick = { titleId ->
                                navController.navigate(AppRoutes.titleDetail(titleId))
                            }
                        )
                    }

                    composable(
                        route = AppRoutes.TITLE_DETAIL,
                        arguments = listOf(navArgument("titleId") { type = NavType.LongType })
                    ) { entry ->
                        val titleId = entry.arguments?.getLong("titleId") ?: return@composable
                        val vm: TitleDetailViewModel = viewModel(
                            key = "title_$titleId",
                            factory = TitleDetailViewModel.Factory(
                                titleId = titleId,
                                repository = app.mangaRepository,
                                settingsRepository = app.settingsRepository
                            )
                        )
                        TitleDetailScreen(
                            viewModel = vm,
                            onBack = { navController.popBackStack() },
                            onOpenChapter = { chapterId ->
                                navController.navigate(AppRoutes.reader(chapterId))
                            }
                        )
                    }

                    composable(
                        route = AppRoutes.READER,
                        arguments = listOf(navArgument("chapterId") { type = NavType.LongType })
                    ) { entry ->
                        val chapterId = entry.arguments?.getLong("chapterId") ?: return@composable
                        val vm: ReaderViewModel = viewModel(
                            key = "reader_$chapterId",
                            factory = ReaderViewModel.Factory(
                                chapterId = chapterId,
                                repository = app.mangaRepository,
                                settingsRepository = app.settingsRepository
                            )
                        )
                        ReaderScreen(
                            viewModel = vm,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(AppRoutes.SETTINGS) {
                        val vm: SettingsViewModel = viewModel(
                            factory = SettingsViewModel.Factory(
                                settingsRepository = app.settingsRepository,
                                fileImporter = app.fileImporter,
                                contentResolver = app.contentResolver
                            )
                        )
                        SettingsScreen(viewModel = vm)
                    }
                }
            }
        }
    }
}
