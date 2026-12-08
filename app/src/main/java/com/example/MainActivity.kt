package com.example

import android.os.Bundle
import android.util.Base64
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
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Public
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
import com.example.ui.reader.ReaderTarget
import com.example.ui.reader.ReaderViewModel
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.SettingsViewModel
import com.example.ui.sources.CaptchaWebViewDialog
import com.example.ui.sources.OnlineTitleScreen
import com.example.ui.sources.OnlineTitleViewModel
import com.example.ui.sources.SourceSearchScreen
import com.example.ui.sources.SourceSearchViewModel
import com.example.ui.sources.SourcesScreen
import com.example.ui.theme.KomaLibTheme

object AppRoutes {
    const val LIBRARY = "library"
    const val SOURCES = "sources"
    const val SETTINGS = "settings"
    const val TITLE_DETAIL = "title/{titleId}"
    const val READER = "reader/{chapterId}"
    const val ONLINE_READER = "online_reader/{sourceId}/{encodedTitleUrl}/{encodedChapterUrl}"
    const val SOURCE_SEARCH = "source_search/{sourceId}"
    const val ONLINE_TITLE = "online_title/{sourceId}/{encodedUrl}"

    fun titleDetail(titleId: Long) = "title/$titleId"
    fun reader(chapterId: Long) = "reader/$chapterId"
    fun onlineReader(sourceId: String, titleUrl: String, chapterUrl: String): String {
        return "online_reader/$sourceId/${encodeUrl(titleUrl)}/${encodeUrl(chapterUrl)}"
    }
    fun sourceSearch(sourceId: String) = "source_search/$sourceId"
    fun onlineTitle(sourceId: String, titleUrl: String): String {
        return "online_title/$sourceId/${encodeUrl(titleUrl)}"
    }

    fun encodeUrl(url: String): String {
        return Base64.encodeToString(
            url.toByteArray(Charsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
    }

    fun decodeUrl(encoded: String): String {
        return String(
            Base64.decode(encoded, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING),
            Charsets.UTF_8
        )
    }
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

                val captchaChallenge by app.captchaController.currentChallenge.collectAsStateWithLifecycle()
                captchaChallenge?.let { challenge ->
                    CaptchaWebViewDialog(
                        challenge = challenge,
                        onSolved = { app.captchaController.resolveCurrentChallenge(true) },
                        onCancel = { app.captchaController.resolveCurrentChallenge(false) }
                    )
                }
            }
        }
    }
}

@Composable
private fun KomaLibAppContent(app: KomaLibApp) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val showTopLevelNav = currentRoute == AppRoutes.LIBRARY ||
        currentRoute == AppRoutes.SOURCES ||
        currentRoute == AppRoutes.SETTINGS

    val navigateTopLevel: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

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
                            onClick = { navigateTopLevel(AppRoutes.LIBRARY) },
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
                            selected = currentRoute == AppRoutes.SOURCES,
                            onClick = { navigateTopLevel(AppRoutes.SOURCES) },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == AppRoutes.SOURCES) {
                                        Icons.Filled.Public
                                    } else {
                                        Icons.Outlined.Public
                                    },
                                    contentDescription = stringResource(R.string.nav_sources)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_sources)) },
                            modifier = Modifier.testTag("nav_sources_tab")
                        )
                        NavigationBarItem(
                            selected = currentRoute == AppRoutes.SETTINGS,
                            onClick = { navigateTopLevel(AppRoutes.SETTINGS) },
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
                            onClick = { navigateTopLevel(AppRoutes.LIBRARY) },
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
                            selected = currentRoute == AppRoutes.SOURCES,
                            onClick = { navigateTopLevel(AppRoutes.SOURCES) },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == AppRoutes.SOURCES) {
                                        Icons.Filled.Public
                                    } else {
                                        Icons.Outlined.Public
                                    },
                                    contentDescription = stringResource(R.string.nav_sources)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_sources)) }
                        )
                        NavigationRailItem(
                            selected = currentRoute == AppRoutes.SETTINGS,
                            onClick = { navigateTopLevel(AppRoutes.SETTINGS) },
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

                    composable(AppRoutes.SOURCES) {
                        SourcesScreen(
                            sourceRegistry = app.sourceRegistry,
                            downloadManager = app.downloadManager,
                            onSourceClick = { sourceId ->
                                navController.navigate(AppRoutes.sourceSearch(sourceId))
                            }
                        )
                    }

                    composable(
                        route = AppRoutes.SOURCE_SEARCH,
                        arguments = listOf(navArgument("sourceId") { type = NavType.StringType })
                    ) { entry ->
                        val sourceId = entry.arguments?.getString("sourceId") ?: return@composable
                        val vm: SourceSearchViewModel = viewModel(
                            key = "search_$sourceId",
                            factory = SourceSearchViewModel.Factory(
                                sourceId = sourceId,
                                sourceRegistry = app.sourceRegistry,
                                networkClient = app.networkClient,
                                settingsRepository = app.settingsRepository
                            )
                        )
                        SourceSearchScreen(
                            viewModel = vm,
                            onBack = { navController.popBackStack() },
                            onTitleClick = { titleUrl ->
                                navController.navigate(AppRoutes.onlineTitle(sourceId, titleUrl))
                            }
                        )
                    }

                    composable(
                        route = AppRoutes.ONLINE_TITLE,
                        arguments = listOf(
                            navArgument("sourceId") { type = NavType.StringType },
                            navArgument("encodedUrl") { type = NavType.StringType }
                        )
                    ) { entry ->
                        val sourceId = entry.arguments?.getString("sourceId") ?: return@composable
                        val encodedUrl = entry.arguments?.getString("encodedUrl") ?: return@composable
                        val titleUrl = AppRoutes.decodeUrl(encodedUrl)
                        val vm: OnlineTitleViewModel = viewModel(
                            key = "online_${sourceId}_$encodedUrl",
                            factory = OnlineTitleViewModel.Factory(
                                sourceId = sourceId,
                                titleUrl = titleUrl,
                                sourceRegistry = app.sourceRegistry,
                                mangaRepository = app.mangaRepository,
                                downloadManager = app.downloadManager,
                                networkClient = app.networkClient,
                                onlineReaderSessionCache = app.onlineReaderSessionCache
                            )
                        )
                        OnlineTitleScreen(
                            viewModel = vm,
                            onBack = { navController.popBackStack() },
                            onOpenLocalTitle = { localId ->
                                navController.navigate(AppRoutes.titleDetail(localId))
                            },
                            onOpenLocalChapter = { chapterId ->
                                navController.navigate(AppRoutes.reader(chapterId))
                            },
                            onOpenOnlineChapter = { sId, tUrl, cUrl ->
                                navController.navigate(AppRoutes.onlineReader(sId, tUrl, cUrl))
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
                                target = ReaderTarget.Local(chapterId),
                                repository = app.mangaRepository,
                                settingsRepository = app.settingsRepository
                            )
                        )
                        ReaderScreen(
                            viewModel = vm,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(
                        route = AppRoutes.ONLINE_READER,
                        arguments = listOf(
                            navArgument("sourceId") { type = NavType.StringType },
                            navArgument("encodedTitleUrl") { type = NavType.StringType },
                            navArgument("encodedChapterUrl") { type = NavType.StringType }
                        )
                    ) { entry ->
                        val sourceId = entry.arguments?.getString("sourceId") ?: return@composable
                        val encodedTitleUrl = entry.arguments?.getString("encodedTitleUrl") ?: return@composable
                        val encodedChapterUrl = entry.arguments?.getString("encodedChapterUrl") ?: return@composable
                        val titleUrl = AppRoutes.decodeUrl(encodedTitleUrl)
                        val chapterUrl = AppRoutes.decodeUrl(encodedChapterUrl)
                        val vm: ReaderViewModel = viewModel(
                            key = "online_reader_${sourceId}_${encodedTitleUrl}_$encodedChapterUrl",
                            factory = ReaderViewModel.Factory(
                                target = ReaderTarget.Online(
                                    sourceId = sourceId,
                                    titleUrl = titleUrl,
                                    chapterUrl = chapterUrl
                                ),
                                repository = app.mangaRepository,
                                settingsRepository = app.settingsRepository,
                                sourceRegistry = app.sourceRegistry,
                                networkClient = app.networkClient,
                                downloadManager = app.downloadManager,
                                onlineReaderSessionCache = app.onlineReaderSessionCache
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
