package com.example

import android.os.Bundle
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.preferences.UserSettings
import com.example.ui.achievements.AchievementsScreen
import com.example.ui.achievements.AchievementsViewModel
import com.example.ui.components.CrtOverlay
import com.example.ui.detail.TitleDetailScreen
import com.example.ui.detail.TitleDetailViewModel
import com.example.ui.library.LibraryScreen
import com.example.ui.library.LibraryViewModel
import com.example.ui.menu.MainMenuScreen
import com.example.ui.menu.MainMenuViewModel
import com.example.ui.reader.ReaderScreen
import com.example.ui.reader.ReaderTarget
import com.example.ui.reader.ReaderViewModel
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.SettingsViewModel
import com.example.ui.sources.CaptchaWebViewDialog
import com.example.ui.sources.DownloadsScreen
import com.example.ui.sources.OnlineTitleScreen
import com.example.ui.sources.OnlineTitleViewModel
import com.example.ui.sources.SourceSearchScreen
import com.example.ui.sources.SourceSearchViewModel
import com.example.ui.sources.SourcesScreen
import com.example.ui.theme.KomaLibTheme
import com.example.ui.theme.LocalRetroPalette

object AppRoutes {
    const val MAIN_MENU = "main_menu"
    const val LIBRARY = "library"
    const val SOURCES = "sources"
    const val DOWNLOADS = "downloads"
    const val ACHIEVEMENTS = "achievements"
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

            LaunchedEffect(Unit) {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = false
                }
            }

            KomaLibTheme(retroPalette = settings.retroPalette) {
                KomaLibAppContent(app = app, settings = settings)
            }
        }
    }
}

@Composable
private fun KomaLibAppContent(
    app: KomaLibApp,
    settings: UserSettings
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val palette = LocalRetroPalette.current

    val isReaderRoute = currentRoute == AppRoutes.READER || currentRoute == AppRoutes.ONLINE_READER
    val applyScanlines = settings.crtScanlinesEnabled && (!isReaderRoute || settings.crtInReaderEnabled)
    val applyVignette = settings.crtVignetteEnabled && (!isReaderRoute || settings.crtInReaderEnabled)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
    ) {
        NavHost(
            navController = navController,
            startDestination = AppRoutes.MAIN_MENU,
            modifier = Modifier.fillMaxSize()
        ) {
            composable(AppRoutes.MAIN_MENU) {
                val vm: MainMenuViewModel = viewModel(
                    factory = MainMenuViewModel.Factory(
                        repository = app.mangaRepository,
                        settingsRepository = app.settingsRepository,
                        downloadManager = app.downloadManager
                    )
                )
                MainMenuScreen(
                    viewModel = vm,
                    onContinueLocal = { chapterId ->
                        navController.navigate(AppRoutes.reader(chapterId))
                    },
                    onContinueOnline = { sourceId, titleUrl, chapterUrl ->
                        navController.navigate(AppRoutes.onlineReader(sourceId, titleUrl, chapterUrl))
                    },
                    onNavigateLibrary = { navController.navigate(AppRoutes.LIBRARY) },
                    onNavigateSources = { navController.navigate(AppRoutes.SOURCES) },
                    onNavigateDownloads = { navController.navigate(AppRoutes.DOWNLOADS) },
                    onNavigateAchievements = { navController.navigate(AppRoutes.ACHIEVEMENTS) },
                    onNavigateSettings = { navController.navigate(AppRoutes.SETTINGS) }
                )
            }

            composable(AppRoutes.LIBRARY) {
                val vm: LibraryViewModel = viewModel(
                    factory = LibraryViewModel.Factory(
                        repository = app.mangaRepository,
                        settingsRepository = app.settingsRepository
                    )
                )
                LibraryScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() },
                    onTitleClick = { titleId ->
                        navController.navigate(AppRoutes.titleDetail(titleId))
                    }
                )
            }

            composable(AppRoutes.SOURCES) {
                SourcesScreen(
                    sourceRegistry = app.sourceRegistry,
                    downloadManager = app.downloadManager,
                    onBack = { navController.popBackStack() },
                    onSourceClick = { sourceId ->
                        navController.navigate(AppRoutes.sourceSearch(sourceId))
                    }
                )
            }

            composable(AppRoutes.DOWNLOADS) {
                DownloadsScreen(
                    downloadManager = app.downloadManager,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(AppRoutes.ACHIEVEMENTS) {
                val vm: AchievementsViewModel = viewModel(
                    factory = AchievementsViewModel.Factory(repository = app.mangaRepository)
                )
                AchievementsScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() }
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
                SettingsScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() }
                )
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

        CrtOverlay(
            scanlinesEnabled = applyScanlines,
            vignetteEnabled = applyVignette,
            modifier = Modifier.fillMaxSize()
        )
    }
}
