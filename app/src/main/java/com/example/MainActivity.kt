package com.example

import android.os.Bundle
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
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
import com.example.ui.theme.isDarkThemeActive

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

private data class TopTabItem(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as KomaLibApp

        setContent {
            val settings by app.settingsRepository.settingsFlow.collectAsStateWithLifecycle(
                initialValue = UserSettings()
            )
            val isDark = isDarkThemeActive(settings.themeMode)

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

    val topTabs = listOf(
        TopTabItem(
            route = AppRoutes.LIBRARY,
            labelRes = R.string.nav_library,
            selectedIcon = Icons.Filled.CollectionsBookmark,
            unselectedIcon = Icons.Outlined.CollectionsBookmark,
            testTag = "nav_library"
        ),
        TopTabItem(
            route = AppRoutes.SOURCES,
            labelRes = R.string.nav_sources,
            selectedIcon = Icons.Filled.Public,
            unselectedIcon = Icons.Outlined.Public,
            testTag = "nav_sources"
        ),
        TopTabItem(
            route = AppRoutes.SETTINGS,
            labelRes = R.string.nav_settings,
            selectedIcon = Icons.Filled.Settings,
            unselectedIcon = Icons.Outlined.Settings,
            testTag = "nav_settings"
        )
    )

    val showTopLevelNav = currentRoute in listOf(AppRoutes.LIBRARY, AppRoutes.SOURCES, AppRoutes.SETTINGS)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (showTopLevelNav && !useNavRail) {
                    NavigationBar {
                        topTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTopTab(navController, tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showTopLevelNav && useNavRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        topTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTopTab(navController, tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    NavHost(
                        navController = navController,
                        startDestination = AppRoutes.LIBRARY,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        composable(AppRoutes.LIBRARY) {
                            val vm: LibraryViewModel = viewModel(
                                factory = LibraryViewModel.Factory(
                                    repository = app.mangaRepository,
                                    settingsRepository = app.settingsRepository,
                                    coverPaletteManager = app.coverPaletteManager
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
                                    onlineReaderSessionCache = app.onlineReaderSessionCache,
                                    settingsRepository = app.settingsRepository,
                                    coverPaletteManager = app.coverPaletteManager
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
                                    settingsRepository = app.settingsRepository,
                                    coverPaletteManager = app.coverPaletteManager,
                                    sourceRegistry = app.sourceRegistry,
                                    downloadManager = app.downloadManager
                                )
                            )
                            TitleDetailScreen(
                                viewModel = vm,
                                onBack = { navController.popBackStack() },
                                onOpenChapter = { chapterId ->
                                    navController.navigate(AppRoutes.reader(chapterId))
                                },
                                onOpenOnlineChapter = { sourceId, titleUrl, chapterUrl ->
                                    navController.navigate(AppRoutes.onlineReader(sourceId, titleUrl, chapterUrl))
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
                                    settingsRepository = app.settingsRepository,
                                    coverPaletteManager = app.coverPaletteManager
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
                                    onlineReaderSessionCache = app.onlineReaderSessionCache,
                                    coverPaletteManager = app.coverPaletteManager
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
}

private fun navigateToTopTab(navController: NavHostController, route: String) {
    navController.navigate(route) {
        popUpTo(navController.graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}
