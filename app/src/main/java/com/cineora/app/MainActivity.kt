package com.cineora.app

import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.rounded.LiveTv
import dev.chrisbanes.haze.hazeSource
import com.cineora.app.ui.components.glassBackground
import android.graphics.Color
import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Close
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.cineora.app.data.local.CinePulseDatabase
import com.cineora.app.data.local.LocalLibraryRepository
import com.cineora.app.data.local.UserPreferencesRepository
import com.cineora.app.data.local.sanitizeLocalDocId
import com.cineora.app.data.model.MediaItem
import com.cineora.app.data.remote.CinePulseApiClient
import com.cineora.app.ui.components.CineoraNavDestination
import com.cineora.app.ui.components.CineoraPremium3DNavBar
import com.cineora.app.ui.screens.DetailPlayerScreen
import com.cineora.app.ui.screens.ExploreScreen
import com.cineora.app.ui.screens.HomeScreen
import com.cineora.app.ui.screens.LibraryMode
import com.cineora.app.ui.screens.LibraryProfileScreen
import com.cineora.app.ui.screens.ReelsScreen
import com.cineora.app.ui.theme.CineoraRedSoft
import com.cineora.app.ui.theme.CinePulseTheme
import com.cineora.app.ui.theme.CrimsonPrimary
import com.cineora.app.ui.theme.ObsidianBackground
import com.cineora.app.ui.theme.ObsidianCard
import com.cineora.app.ui.theme.ObsidianSurface
import com.cineora.app.ui.theme.TextMuted
import com.cineora.app.ui.theme.TextPrimary
import com.cineora.app.ui.viewmodel.CinePulseViewModel
import com.cineora.app.ui.viewmodel.UiState

class MainActivity : ComponentActivity() {
    /** Notification taps: our own notifications send "cineora_link"; FCM tray notifications send the data keys. */
    private fun handlePushIntent(i: android.content.Intent?) {
        if (i == null) return
        val link = i.getStringExtra("cineora_link")?.ifBlank { null } ?: i.getStringExtra("link")?.ifBlank { null }
        val title = i.getStringExtra("title")
        if (title != null && i.getStringExtra("google.message_id") != null) {
            com.cineora.app.ui.components.NotificationInbox.add(
                applicationContext, title, i.getStringExtra("body").orEmpty(), i.getStringExtra("image"), link
            )
        }
        if (link != null) com.cineora.app.ui.components.PushLink.pending = link
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        handlePushIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        handlePushIntent(intent)
        super.onCreate(savedInstanceState)
        com.cineora.app.ui.components.AppSettings.load(applicationContext)
        com.cineora.app.ui.components.AdultLock.load(applicationContext)
        com.cineora.app.ui.components.AdminLock.load(applicationContext)
        // Ask once for notification permission (Android 13+) so admin-panel pushes can be shown.
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            runCatching { requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 7001) }
        }
        // Continue downloads that were running when the app was closed.
        com.cineora.app.ui.components.CineoraDownloader.resumeInterrupted(applicationContext)
        // PiP button: shrink the player to a floating window inside the app (keep browsing).
        // Leaving the app with Home still uses Android's system picture-in-picture.
        com.cineora.app.ui.components.PipState.requestPip = { com.cineora.app.ui.components.PipState.inAppMini = true }

        // Lazy Coil ImageLoaderFactory: avoids synchronous DiskCache I/O on Main Thread during onCreate
        // Fast poster loading: many parallel image requests, large memory + disk cache,
        // RGB565 bitmaps (half the memory) and a very short fade-in.
        Coil.setImageLoader {
            val imageClient = okhttp3.OkHttpClient.Builder()
                .dispatcher(okhttp3.Dispatcher().apply {
                    maxRequests = 64
                    maxRequestsPerHost = 24
                })
                .connectionPool(okhttp3.ConnectionPool(24, 5, java.util.concurrent.TimeUnit.MINUTES))
                .connectTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
                // Some image hosts (e.g. Wikipedia, where many TV logos live) refuse requests
                // without a normal browser name.
                .addInterceptor { chain ->
                    val req = chain.request()
                    chain.proceed(
                        if (req.header("User-Agent") != null) req
                        else req.newBuilder().header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36").build()
                    )
                }
                .build()
            ImageLoader.Builder(applicationContext)
                .okHttpClient(imageClient)
                .components { add(coil.decode.SvgDecoder.Factory()) }
                .memoryCache {
                    MemoryCache.Builder(applicationContext)
                        .maxSizePercent(0.30)
                        .build()
                }
                .diskCache {
                    DiskCache.Builder()
                        .directory(cacheDir.resolve("cineora_image_cache"))
                        .maxSizeBytes(300L * 1024L * 1024L)
                        .build()
                }
                .respectCacheHeaders(false)
                .allowRgb565(true)
                .crossfade(90)
                .build()
        }

        // The app shows a black screen in the recent-apps list (nothing on screen can be seen there).
        if (android.os.Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        // Block modified copies of the app (re-signed APKs) and attached debuggers.
        val securityProblem = com.cineora.app.ui.components.AppSecurity.blockingProblem(applicationContext)
        setContent {
            CinePulseTheme {
                if (securityProblem != null) {
                    com.cineora.app.ui.components.SecurityBlockScreen(securityProblem)
                    return@CinePulseTheme
                }
                var showSplash by rememberSaveable { mutableStateOf(true) }
                LaunchedEffect(showSplash) { if (!showSplash) com.cineora.app.ui.components.AppGate.ready = true }
                Box(modifier = Modifier.fillMaxSize()) {
                    CineoraMainShell()
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showSplash,
                        enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(1)),
                        exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(450))
                    ) {
                        com.cineora.app.ui.components.CineoraSplash(onFinished = { showSplash = false; com.cineora.app.ui.components.AppGate.ready = true })
                    }
                }
            }
        }
    }

    private fun enterPipIfAllowed() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (!com.cineora.app.ui.components.AppSettings.pipEnabled) return
        runCatching {
            enterPictureInPictureMode(
                PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
            )
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (com.cineora.app.ui.components.PipState.videoPlaying) enterPipIfAllowed()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        com.cineora.app.ui.components.PipState.inPip = isInPictureInPictureMode
    }
}

private enum class CineoraTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    HOME("Home", Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
    EXPLORE("Explore", Icons.Rounded.Explore, Icons.Outlined.Explore, "nav_explore"),
    TV("TV", Icons.Rounded.LiveTv, Icons.Outlined.LiveTv, "nav_tv"),
    REELS("Shorts", Icons.Rounded.PlayCircle, Icons.Outlined.PlayCircle, "nav_reels"),
    MY_LIST("My List", Icons.Rounded.Bookmarks, Icons.Outlined.Bookmarks, "nav_library"),
    ME("Me", Icons.Rounded.Person, Icons.Outlined.Person, "nav_me")
}

@Composable
fun CineoraMainShell() {
    val viewModel: CinePulseViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val db = CinePulseDatabase.getInstance(app)
                CinePulseViewModel(
                    apiClient = CinePulseApiClient(),
                    libraryRepository = LocalLibraryRepository(db.libraryDao()),
                    preferencesRepository = UserPreferencesRepository(app),
                    feedCache = com.cineora.app.data.local.HomeFeedDiskCache(app.filesDir)
                )
            }
        }
    )

    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val homeState by viewModel.homeState.collectAsStateWithLifecycle()
    val exploreState by viewModel.exploreState.collectAsStateWithLifecycle()
    val reelsState by viewModel.reelsState.collectAsStateWithLifecycle()
    val detailState by viewModel.detailState.collectAsStateWithLifecycle()
    val watchlistState by viewModel.watchlistState.collectAsStateWithLifecycle()
    val historyState by viewModel.historyState.collectAsStateWithLifecycle()
    val remindersState by viewModel.remindersState.collectAsStateWithLifecycle()
    val apiStatus by viewModel.apiStatus.collectAsStateWithLifecycle()
    val isDualSiteActive by viewModel.isDualSiteActive.collectAsStateWithLifecycle()
    val staffState by viewModel.staffState.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()

    val watchlist = (watchlistState as? UiState.Success)?.data.orEmpty()
    val history = (historyState as? UiState.Success)?.data.orEmpty()
    val reminders = (remindersState as? UiState.Success)?.data.orEmpty()

    // Live poster preview for the raised circular "Shorts" center button (exact MovieBox look!)
    val shortsThumbUrl = remember(reelsState.reelsState, homeState.feedState) {
        val reelThumb = (reelsState.reelsState as? UiState.Success)?.data?.firstOrNull()?.posterUrl
        val homeThumb = (homeState.feedState as? UiState.Success)?.data?.banners?.firstOrNull()?.posterUrl
            ?: (homeState.feedState as? UiState.Success)?.data?.trendingItems?.firstOrNull()?.posterUrl
        reelThumb?.ifBlank { null } ?: homeThumb
    }

    var currentTab by rememberSaveable { mutableStateOf(CineoraTab.HOME) }
    // Tapping a notification opens the movie/series it is about (falls back to search).
    val pushLink = com.cineora.app.ui.components.PushLink.pending
    val linkContext = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(pushLink) {
        if (!pushLink.isNullOrBlank()) {
            com.cineora.app.ui.components.PushLink.pending = null
            val uri = runCatching { android.net.Uri.parse(pushLink) }.getOrNull()
            fun param(k: String) = runCatching { uri?.getQueryParameter(k) }.getOrNull().orEmpty()
            // App pages: cineora://open?page=tv
            if (pushLink.startsWith("cineora://open")) {
                when (val page = param("page").lowercase()) {
                    "home" -> currentTab = CineoraTab.HOME
                    "explore" -> currentTab = CineoraTab.EXPLORE
                    "tv", "live", "livetv" -> currentTab = CineoraTab.TV
                    "shorts", "reels" -> currentTab = CineoraTab.REELS
                    "mylist", "library", "list" -> currentTab = CineoraTab.MY_LIST
                    "me", "profile" -> currentTab = CineoraTab.ME
                    else -> { currentTab = CineoraTab.ME; com.cineora.app.ui.components.PushLink.mePage = page }
                }
                return@LaunchedEffect
            }
            // A live TV channel: cineora://tv?id=tv_atnbangla_bd&t=ATN Bangla
            if (pushLink.startsWith("cineora://tv")) {
                currentTab = CineoraTab.TV
                val id = param("id")
                val name = param("t").trim().lowercase()
                val list = com.cineora.app.data.remote.TvChannels.load(linkContext)
                val ch = list.firstOrNull { id.isNotBlank() && it.id == id }
                    ?: list.firstOrNull { name.isNotBlank() && it.name.lowercase() == name }
                    ?: list.firstOrNull { name.isNotBlank() && it.name.lowercase().contains(name) }
                if (ch != null) viewModel.openTvChannel(ch)
                return@LaunchedEffect
            }
            // Search results: cineora://search?q=gopal bhar
            if (pushLink.startsWith("cineora://search")) {
                val q = param("q")
                currentTab = CineoraTab.EXPLORE
                viewModel.onSearchQueryChanged(q)
                viewModel.executeSearch(q)
                return@LaunchedEffect
            }
            // Web links open in the browser.
            if (pushLink.startsWith("http://") || pushLink.startsWith("https://")) {
                runCatching {
                    linkContext.startActivity(
                        android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(pushLink))
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
                return@LaunchedEffect
            }
            val item = viewModel.findForPush(pushLink)
            if (item != null) {
                viewModel.openMediaDetail(item)
            } else {
                val q = if (pushLink.startsWith("cineora://"))
                    runCatching { android.net.Uri.parse(pushLink).getQueryParameter("t") }.getOrNull().orEmpty()
                else pushLink
                currentTab = CineoraTab.EXPLORE
                viewModel.onSearchQueryChanged(q)
                viewModel.executeSearch(q)
            }
        }
    }

    // Ask to update when a newer build is published on GitHub Releases.
    com.cineora.app.ui.components.AppUpdatePrompt()
    // Premium popup, announcements and maintenance controlled from the Cineora Console file.
    com.cineora.app.ui.components.ConsolePrompts()
    // "Enjoying the movie?" share popup after the watch time set in the Console.
    com.cineora.app.ui.components.SharePromptHost()
    // Language / country category page
    com.cineora.app.ui.components.BrowseCatalog.open?.let { target ->
        com.cineora.app.ui.components.BrowsePage(
            target = target,
            load = { type, page -> viewModel.browse(target.kind, target.value, type, page) },
            onOpen = { item ->
                com.cineora.app.ui.components.BrowseCatalog.open = null
                viewModel.openMediaDetail(item)
            },
            onClose = { com.cineora.app.ui.components.BrowseCatalog.open = null }
        )
    }
    // Full-screen ads before videos and the Premium page (no ads for Premium users).
    com.cineora.app.ui.components.FullscreenAdHost()
    if (com.cineora.app.ui.components.PremiumCta.open) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { com.cineora.app.ui.components.PremiumCta.open = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .glassBackground()
                    .statusBarsPadding()
            ) {
                Column(Modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(8.dp)) {
                        androidx.compose.material3.IconButton(onClick = { com.cineora.app.ui.components.PremiumCta.open = false }) {
                            androidx.compose.material3.Icon(
                                androidx.compose.material.icons.Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = com.cineora.app.ui.theme.TextPrimary
                            )
                        }
                        androidx.compose.material3.Text(
                            "Premium",
                            color = com.cineora.app.ui.theme.TextPrimary,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Black,
                            fontSize = androidx.compose.ui.unit.TextUnit(20f, androidx.compose.ui.unit.TextUnitType.Sp)
                        )
                    }
                    com.cineora.app.ui.components.PremiumPage()
                }
            }
        }
    }
    // Download notifications (progress, speed, complete) while the app is open.
    val notifierContext = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) { com.cineora.app.ui.components.DownloadNotifier.run(notifierContext) }

    // 18+ titles are always hidden in the normal app; they only appear in the PIN-locked 18+ Zone.
    LaunchedEffect(preferences.safeMode) {
        if (!preferences.safeMode) viewModel.updateSafeMode(true)
    }
    androidx.compose.runtime.SideEffect {
        com.cineora.app.ui.screens.AdultSection.loader = { page -> viewModel.loadAdult(page) }
        com.cineora.app.ui.screens.AdultSection.searcher = { q -> viewModel.searchAdult(q) }
    }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(toastMessage) {
        val msg = toastMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeToast()
        }
    }

    // Full-screen offline player for downloaded videos
    val offlineRecord = com.cineora.app.ui.components.OfflinePlayback.record
    if (offlineRecord != null) {
        com.cineora.app.ui.components.OfflinePlayerScreen(
            record = offlineRecord,
            onClose = { com.cineora.app.ui.components.OfflinePlayback.record = null }
        )
        return
    }

    // Online-only app: without internet only the downloaded videos are available.
    val isOnline = com.cineora.app.ui.components.rememberIsOnline()
    var wasOffline by remember { mutableStateOf(false) }
    LaunchedEffect(isOnline) {
        if (!isOnline) wasOffline = true
        else if (wasOffline) { wasOffline = false; viewModel.loadHome(forceRefresh = true) }
    }
    // Coming back to the app: if Home failed while the phone had cut the app's network, load again.
    val shellLifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    androidx.compose.runtime.DisposableEffect(shellLifecycle) {
        var lastHomeRefresh = System.currentTimeMillis()
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                val stale = System.currentTimeMillis() - lastHomeRefresh > 90_000
                if (stale || viewModel.homeState.value.feedState is com.cineora.app.ui.viewmodel.UiState.Error) {
                    lastHomeRefresh = System.currentTimeMillis()
                    viewModel.loadHome(forceRefresh = true)
                }
            }
        }
        shellLifecycle.addObserver(obs)
        onDispose { shellLifecycle.removeObserver(obs) }
    }
    // New uploads (Server 1 + Server 2) appear on their own: Home quietly refreshes every 3 minutes
    // while the app is open, and when coming back to the app after a while.
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(180_000)
            if (shellLifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) viewModel.loadHome(forceRefresh = true)
        }
    }
    if (!isOnline) {
        com.cineora.app.ui.components.OfflineOnlyScreen()
        return
    }

    // Full-screen overlay when a media detail/player is active
    Box(modifier = Modifier.fillMaxSize()) {
    // Cineora Ai looks its suggestions up in the same catalog search as the app.
    androidx.compose.runtime.SideEffect { com.cineora.app.ui.components.CineoraAi.searcher = { q -> viewModel.searchTitles(q) } }
    // Liquid Glass: the floating nav bar blurs the screen content scrolling under it.
    val glassState = remember { dev.chrisbanes.haze.HazeState() }
    androidx.compose.runtime.CompositionLocalProvider(com.cineora.app.ui.components.LiquidGlass.LocalState provides glassState) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .glassBackground()
    ) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(bottom = if (useNavRail) 12.dp else 80.dp)
                )
            },
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                Row(modifier = Modifier.fillMaxSize().hazeSource(glassState)) {
                    if (useNavRail) {
                        NavigationRail(
                            containerColor = ObsidianSurface,
                            contentColor = TextPrimary
                        ) {
                            CineoraTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = CrimsonPrimary,
                                        selectedTextColor = TextPrimary,
                                        indicatorColor = CineoraRedSoft,
                                        unselectedIconColor = TextMuted,
                                        unselectedTextColor = TextMuted
                                    ),
                                    modifier = Modifier.testTag(tab.tag)
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        when (currentTab) {
                            CineoraTab.HOME -> HomeScreen(
                                homeState = homeState,
                                preferences = preferences,
                                watchlist = watchlist,
                                history = history,
                                reminders = reminders,
                                onSelectTab = { viewModel.selectHomeTab(it) },
                                onCycleSource = { viewModel.updateSource(it) },
                                onOpenSearch = { currentTab = CineoraTab.EXPLORE },
                                onOpenMedia = { viewModel.openMediaDetail(it) },
                                onResumeHistory = { entry ->
                                    viewModel.openMediaDetail(
                                        item = entry.toMediaItem(),
                                        initialSeason = entry.season.coerceAtLeast(1),
                                        initialEpisode = entry.episode.coerceAtLeast(1),
                                        resumeMs = entry.positionMs
                                    )
                                },
                                onToggleWatchlist = { viewModel.toggleWatchlist(it) },
                                onRemoveHistory = { viewModel.removeHistoryItem(it) },
                                onToggleReminder = { viewModel.toggleReminder(it) },
                                onSportsClick = { match -> viewModel.openSportsMatch(match) },
                                onRetry = { viewModel.loadHome(forceRefresh = true) },
                                onLoadMoreCategory = { viewModel.loadMoreCategory() }
                            )

                            CineoraTab.EXPLORE -> ExploreScreen(
                                state = exploreState,
                                onQueryChanged = { viewModel.onSearchQueryChanged(it) },
                                onExecuteSearch = { viewModel.executeSearch(it) },
                                onSelectPlatform = { key, label -> viewModel.selectPlatform(key, label) },
                                onSelectCategoryChip = { viewModel.selectExploreCategoryChip(it) },
                                onUpdateFilter = { cat, genre, yr -> viewModel.updateFilter(cat, genre, yr) },
                                onLoadMore = { viewModel.loadFilteredCatalog(reset = false) },
                                onOpenMedia = { viewModel.openMediaDetail(it) },
                                onRetry = { viewModel.loadFilteredCatalog(reset = true) }
                            )

                            CineoraTab.TV -> com.cineora.app.ui.screens.TvScreen(
                                onPlay = { viewModel.openTvChannel(it) }
                            )

                            CineoraTab.REELS -> ReelsScreen(
                                state = reelsState,
                                onEnsureLoaded = { viewModel.ensureReelsLoaded() },
                                onLoadMore = { viewModel.loadReels(reset = false) },
                                onOpenFullMedia = { viewModel.openMediaDetail(it) },
                                onToggleWatchlist = { viewModel.toggleWatchlist(it) },
                                onRetry = { viewModel.loadReels(reset = true) }
                            )

                            CineoraTab.MY_LIST, CineoraTab.ME -> LibraryProfileScreen(
                                mode = if (currentTab == CineoraTab.MY_LIST) LibraryMode.MY_LIST else LibraryMode.ME,
                                preferences = preferences,
                                watchlist = watchlist,
                                history = history,
                                reminders = reminders,
                                apiStatus = apiStatus,
                                isDualSiteActive = isDualSiteActive,
                                onOpenMedia = { viewModel.openMediaDetail(it) },
                                onResumeHistory = { entry ->
                                    viewModel.openMediaDetail(
                                        item = entry.toMediaItem(),
                                        initialSeason = entry.season.coerceAtLeast(1),
                                        initialEpisode = entry.episode.coerceAtLeast(1),
                                        resumeMs = entry.positionMs
                                    )
                                },
                                onRemoveHistory = { viewModel.removeHistoryItem(it) },
                                onClearHistory = { viewModel.clearAllHistory() },
                                onRemoveReminder = { rem ->
                                    viewModel.toggleReminder(
                                        MediaItem(
                                            id = rem.contentId,
                                            title = rem.title,
                                            posterUrl = rem.posterUrl,
                                            releaseDate = rem.releaseDate
                                        )
                                    )
                                },
                                onUpdateSource = { viewModel.updateSource(it) },
                                onUpdateLanguage = { viewModel.updateLanguage(it) },
                                onUpdateSafeMode = { viewModel.updateSafeMode(it) },
                                onSaveApiKey = { viewModel.updateCustomApiKey(it) },
                                onCheckApiStatus = { viewModel.checkApiStatus() },
                                onOpenCollection = { kind ->
                                    val chips = exploreState.categories
                                    fun findChip(vararg keys: String) = chips.firstOrNull { c ->
                                        keys.any { k -> c.name.contains(k, ignoreCase = true) || c.path.contains(k, ignoreCase = true) }
                                    }
                                    when (kind) {
                                        "kdrama" -> {
                                            val chip = findChip("k-drama", "kdrama", "korean drama", "korean")
                                            if (chip != null) viewModel.selectExploreCategoryChip(chip)
                                            else {
                                                viewModel.onSearchQueryChanged("Korean drama")
                                                viewModel.executeSearch("Korean drama")
                                            }
                                        }
                                        "cdrama" -> {
                                            val chip = findChip("c-drama", "cdrama", "chinese drama", "chinese")
                                            if (chip != null) viewModel.selectExploreCategoryChip(chip)
                                            else {
                                                viewModel.onSearchQueryChanged("Chinese drama")
                                                viewModel.executeSearch("Chinese drama")
                                            }
                                        }
                                        else -> viewModel.updateFilter("anime", null, null)
                                    }
                                    currentTab = CineoraTab.EXPLORE
                                }
                            )
                        }
                    }
                }

                // Premium 3D Sculpted 5-Tab Bottom Bar with Raised Domed-Glass Center "Shorts" Orb
                if (!useNavRail && !com.cineora.app.ui.components.CineoraAi.isOpen) {
                    val activeDestination = when (currentTab) {
                        CineoraTab.HOME -> CineoraNavDestination.HOME
                        CineoraTab.EXPLORE -> CineoraNavDestination.EXPLORE
                        CineoraTab.TV -> CineoraNavDestination.TV
                        CineoraTab.REELS -> CineoraNavDestination.REELS
                        CineoraTab.MY_LIST -> CineoraNavDestination.MY_LIST
                        CineoraTab.ME -> CineoraNavDestination.ME
                    }
                    CineoraPremium3DNavBar(
                        currentDestination = activeDestination,
                        shortsThumbUrl = shortsThumbUrl,
                        onSelectDestination = { dest ->
                            currentTab = when (dest) {
                                CineoraNavDestination.HOME -> CineoraTab.HOME
                                CineoraNavDestination.EXPLORE -> CineoraTab.EXPLORE
                                CineoraNavDestination.TV -> CineoraTab.TV
                                CineoraNavDestination.REELS -> CineoraTab.REELS
                                CineoraNavDestination.MY_LIST -> CineoraTab.MY_LIST
                                CineoraNavDestination.ME -> CineoraTab.ME
                            }
                        },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }
    }
    }

    // Detail / player on top (full screen, or an in-app floating mini player)
    val selectedDetail = detailState.selectedItem
    LaunchedEffect(selectedDetail?.id) {
        if (selectedDetail != null) com.cineora.app.ui.components.FullscreenAds.maybeShow()
    }
    if (selectedDetail != null) {
        val detailDocId = sanitizeLocalDocId(selectedDetail.id, selectedDetail.title)
        val inWatchlist = watchlist.any { it.id == detailDocId || it.contentId == selectedDetail.id }

        val mini = com.cineora.app.ui.components.PipState.inAppMini && !com.cineora.app.ui.components.PipState.inPip
        var miniOffset by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
        Box(
            modifier = if (mini) {
                Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .padding(end = 12.dp, bottom = 92.dp)
            } else {
                Modifier.fillMaxSize()
            },
            contentAlignment = Alignment.BottomEnd
        ) {
            Box(
                modifier = if (mini) {
                    Modifier
                        .offset { androidx.compose.ui.unit.IntOffset(miniOffset.x.toInt(), miniOffset.y.toInt()) }
                        .size(width = 230.dp, height = 130.dp)
                        .shadow(16.dp, androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                        .pointerInput(Unit) {
                            detectDragGestures { change, drag ->
                                change.consume()
                                miniOffset += drag
                            }
                        }
                } else {
                    Modifier
                        .fillMaxSize()
                        .glassBackground()
                }
            ) {
                DetailPlayerScreen(
                    miniMode = mini,
                    onExpandMini = {
                        com.cineora.app.ui.components.PipState.inAppMini = false
                        miniOffset = androidx.compose.ui.geometry.Offset.Zero
                    },
                    onCloseMini = {
                        com.cineora.app.ui.components.PipState.inAppMini = false
                        miniOffset = androidx.compose.ui.geometry.Offset.Zero
                        viewModel.closeDetail()
                    },
                    state = detailState,
                    isInWatchlist = inWatchlist,
                    staffState = staffState,
                    onBack = { viewModel.closeDetail() },
                    onToggleWatchlist = { viewModel.toggleWatchlist(it) },
                    onSelectEpisode = { se, ep -> viewModel.selectEpisode(se, ep) },
                    onSelectStream = { viewModel.selectStreamOption(it) },
                    onSelectCaption = { viewModel.selectCaptionTrack(it) },
                    onRetryStream = { viewModel.refreshCurrentStream() },
                    onRetryDetail = { viewModel.openMediaDetail(selectedDetail) },
                    onOpenRelated = { viewModel.openMediaDetail(it) },
                    onOpenStaff = { viewModel.openStaff(it) },
                    onCloseStaff = { viewModel.closeStaff() },
                    onProgressUpdate = { pos, dur -> viewModel.onPlaybackProgress(pos, dur) },
                    onStreamExhausted = { failed, httpCode -> viewModel.fallbackToNextStream(failed, httpCode) }
                )
                if (mini) {
                    // Floating mini player: tap to open full screen, X to close.
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clickable {
                                com.cineora.app.ui.components.PipState.inAppMini = false
                                miniOffset = androidx.compose.ui.geometry.Offset.Zero
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .size(28.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.6f))
                                .clickable {
                                    com.cineora.app.ui.components.PipState.inAppMini = false
                                    miniOffset = androidx.compose.ui.geometry.Offset.Zero
                                    viewModel.closeDetail()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = androidx.compose.material.icons.Icons.Rounded.Close,
                                contentDescription = "Close player",
                                tint = androidx.compose.ui.graphics.Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(6.dp)
                                .size(28.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.6f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = androidx.compose.material.icons.Icons.Rounded.OpenInFull,
                                contentDescription = "Open full screen",
                                tint = androidx.compose.ui.graphics.Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
            if (!mini) {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }
    }
}
