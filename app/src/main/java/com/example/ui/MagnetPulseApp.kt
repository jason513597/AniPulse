package com.example.ui

import android.net.Uri
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.RssFeed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.local.UserPreferencesRepository
import com.example.data.remote.AnimeAiAssistantRepository
import com.example.data.remote.ArchiveApiService
import com.example.data.remote.BangumiApiService
import com.example.data.remote.CloudSyncRepository
import com.example.data.remote.FeedFetcherService
import com.example.data.remote.RemoteDownloaderService
import com.example.data.repository.DiscoveryRepository
import com.example.domain.model.ThemeMode
import com.example.ui.auth.GoogleAuthHelper
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.FeedsScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.ParserScreen
import com.example.ui.theme.MagnetPulseTheme
import com.example.ui.viewmodel.ExploreViewModel
import com.example.ui.viewmodel.FeedsViewModel
import com.example.ui.viewmodel.LibraryViewModel
import com.example.ui.viewmodel.ParserViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

object MagnetRoutes {
    const val EXPLORE = "explore"
    const val FEEDS = "feeds"
    const val PARSER = "parser"
    const val LIBRARY = "library"
}

private data class NavTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val NAV_TABS = listOf(
    NavTab(MagnetRoutes.EXPLORE, R.string.nav_explore, Icons.Filled.Explore, Icons.Outlined.Explore),
    NavTab(MagnetRoutes.FEEDS, R.string.nav_feeds, Icons.Filled.RssFeed, Icons.Outlined.RssFeed),
    NavTab(MagnetRoutes.PARSER, R.string.nav_parser, Icons.Filled.Memory, Icons.Outlined.Memory),
    NavTab(MagnetRoutes.LIBRARY, R.string.nav_library, Icons.Filled.Bookmarks, Icons.Outlined.Bookmarks)
)

@Composable
fun MagnetPulseApp(
    incomingUri: Uri? = null,
    onConsumeIncomingUri: () -> Unit = {}
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()

    val prefsRepo = remember(appContext) { UserPreferencesRepository(appContext) }
    val themeMode by prefsRepo.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.DARK_TECH)

    val currentUser by GoogleAuthHelper.authStateFlow(Firebase.auth)
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    LaunchedEffect(Unit) {
        val credentialManager = CredentialManager.create(context)
        GoogleAuthHelper.attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            scope = scope,
            onAuthSuccess = {},
            onUnauthenticated = {}
        )
    }

    val container = remember(appContext) {
        val db = AppDatabase.getInstance(appContext)
        val firestoreId = appContext.getString(R.string.firestore_database_id)
        val firestore = FirebaseFirestore.getInstance(firestoreId)
        val cloudSync = CloudSyncRepository(firestore, Firebase.auth)
        val discoveryRepo = DiscoveryRepository(
            archiveApi = ArchiveApiService(),
            bangumiApi = BangumiApiService(),
            feedFetcher = FeedFetcherService(),
            remoteDownloader = RemoteDownloaderService(),
            bookmarkDao = db.bookmarkDao(),
            feedDao = db.feedDao(),
            parseHistoryDao = db.parseHistoryDao(),
            watchRuleDao = db.watchRuleDao(),
            cloudSync = cloudSync
        )
        val aiRepo = AnimeAiAssistantRepository()
        Triple(discoveryRepo, aiRepo, prefsRepo)
    }

    val (discoveryRepo, aiRepo, preferencesRepo) = container

    MagnetPulseTheme(themeMode = themeMode) {
        val uidKey = currentUser?.uid ?: "local_guest"
        key(uidKey) {
            val exploreVm: ExploreViewModel = viewModel(
                factory = viewModelFactory {
                    initializer { ExploreViewModel(discoveryRepo, aiRepo, preferencesRepo) }
                }
            )
            val feedsVm: FeedsViewModel = viewModel(
                factory = viewModelFactory {
                    initializer { FeedsViewModel(discoveryRepo, preferencesRepo) }
                }
            )
            val parserVm: ParserViewModel = viewModel(
                factory = viewModelFactory {
                    initializer { ParserViewModel(discoveryRepo, preferencesRepo) }
                }
            )
            val libraryVm: LibraryViewModel = viewModel(
                key = uidKey,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY])
                        val firestore = FirebaseFirestore.getInstance(
                            app.getString(R.string.firestore_database_id)
                        )
                        LibraryViewModel(
                            repository = discoveryRepo,
                            cloudSync = CloudSyncRepository(firestore, Firebase.auth),
                            prefsRepo = preferencesRepo,
                            currentUserId = currentUser?.uid
                        )
                    }
                }
            )

            val navController = rememberNavController()
            val navBackStackEntry by navController.currentBackStackEntryAsState()
            val currentDestination = navBackStackEntry?.destination
            val snackbarHostState = remember { SnackbarHostState() }

            val showSnackbar: (String) -> Unit = remember(scope, snackbarHostState) {
                { message ->
                    scope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(message)
                    }
                }
            }

            LaunchedEffect(incomingUri) {
                if (incomingUri != null) {
                    parserVm.handleIncomingUri(appContext, incomingUri, showSnackbar)
                    navController.navigate(MagnetRoutes.PARSER) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                    onConsumeIncomingUri()
                }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavigationRail = maxWidth >= 660.dp

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    bottomBar = {
                        if (!useNavigationRail) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer
                            ) {
                                NAV_TABS.forEach { tab ->
                                    val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = {
                                            navController.navigate(tab.route) {
                                                popUpTo(navController.graph.findStartDestination().id) {
                                                    saveState = true
                                                }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = stringResource(tab.labelRes)
                                            )
                                        },
                                        label = { Text(stringResource(tab.labelRes)) },
                                        modifier = Modifier.testTag("nav_${tab.route}")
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
                        if (useNavigationRail) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxHeight()
                            ) {
                                NAV_TABS.forEach { tab ->
                                    val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = {
                                            navController.navigate(tab.route) {
                                                popUpTo(navController.graph.findStartDestination().id) {
                                                    saveState = true
                                                }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = stringResource(tab.labelRes)
                                            )
                                        },
                                        label = { Text(stringResource(tab.labelRes)) },
                                        modifier = Modifier.testTag("rail_${tab.route}")
                                    )
                                }
                            }
                        }

                        NavHost(
                            navController = navController,
                            startDestination = MagnetRoutes.EXPLORE,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        ) {
                            composable(MagnetRoutes.EXPLORE) {
                                ExploreScreen(
                                    viewModel = exploreVm,
                                    onSearchInFeeds = { keyword ->
                                        feedsVm.searchAcrossFeeds(keyword)
                                        navController.navigate(MagnetRoutes.FEEDS) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    onShowSnackbar = showSnackbar
                                )
                            }
                            composable(MagnetRoutes.FEEDS) {
                                FeedsScreen(viewModel = feedsVm, onShowSnackbar = showSnackbar)
                            }
                            composable(MagnetRoutes.PARSER) {
                                ParserScreen(viewModel = parserVm, onShowSnackbar = showSnackbar)
                            }
                            composable(MagnetRoutes.LIBRARY) {
                                LibraryScreen(
                                    viewModel = libraryVm,
                                    currentUser = currentUser,
                                    onShowSnackbar = showSnackbar
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
