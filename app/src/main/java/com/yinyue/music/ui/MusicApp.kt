package com.yinyue.music.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yinyue.music.data.metadata.MetadataCandidate
import com.yinyue.music.domain.model.PlaylistSummary
import com.yinyue.music.domain.model.Track
import com.yinyue.music.ui.components.BatchMatchSheet
import com.yinyue.music.ui.components.CollapsedDock
import com.yinyue.music.ui.components.CreatePlaylistDialog
import com.yinyue.music.ui.components.DuplicateMergeSheet
import com.yinyue.music.ui.components.FloatingTabBar
import com.yinyue.music.ui.components.LocalAppHazeState
import com.yinyue.music.ui.components.MatchConfirmDialog
import com.yinyue.music.ui.components.MetadataMatchSheet
import com.yinyue.music.ui.components.MiniPlayer
import com.yinyue.music.ui.components.OutputSheet
import com.yinyue.music.ui.components.PlaylistManageSheet
import com.yinyue.music.ui.components.PlaylistPickSheet
import com.yinyue.music.ui.components.QueueSheet
import com.yinyue.music.ui.components.SongActionsSheet
import com.yinyue.music.ui.components.TrackEditDialog
import com.yinyue.music.ui.components.WriteTagsDialog
import com.yinyue.music.ui.navigation.LibraryDetail
import com.yinyue.music.ui.navigation.LibrarySection
import com.yinyue.music.ui.navigation.RootTab
import com.yinyue.music.ui.screens.AlbumDetailScreen
import com.yinyue.music.ui.screens.ArtistDetailScreen
import com.yinyue.music.ui.screens.HomeScreen
import com.yinyue.music.ui.screens.LibraryScreen
import com.yinyue.music.ui.screens.LyricsScreen
import com.yinyue.music.ui.screens.NowPlayingScreen
import com.yinyue.music.ui.screens.OnboardingScreen
import com.yinyue.music.ui.screens.PersonalCenterScreen
import com.yinyue.music.ui.screens.PlaylistDetailScreen
import com.yinyue.music.ui.screens.SearchScreen
import com.yinyue.music.ui.screens.SettingsScreen
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MusicApp(
    viewModel: MusicViewModel,
    uiState: MusicUiState,
    darkTheme: Boolean,
    isAppReady: Boolean,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val hazeState = rememberHazeState()
    val saveableStateHolder = rememberSaveableStateHolder()

    val matchState by viewModel.matchUiState.collectAsStateWithLifecycle()
    val lyricsState by viewModel.lyricsUiState.collectAsStateWithLifecycle()
    val undoTrackId by viewModel.undoMatchTrackId.collectAsStateWithLifecycle()
    val batchState by viewModel.batchMatchState.collectAsStateWithLifecycle()
    val duplicateState by viewModel.duplicateUiState.collectAsStateWithLifecycle()

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    var librarySectionIndex by rememberSaveable { mutableIntStateOf(0) }
    var tabReselectSignal by remember { mutableIntStateOf(0) }
    val pagerState = rememberPagerState(
        initialPage = selectedTabIndex,
        pageCount = { RootTab.entries.size },
    )
    var isPlayerOpen by rememberSaveable { mutableStateOf(false) }
    var notificationsRequested by rememberSaveable { mutableStateOf(false) }

    var actionTrack by remember { mutableStateOf<Track?>(null) }
    var addToPlaylistTracks by remember { mutableStateOf<List<Track>?>(null) }
    var pendingPlaylistTracks by remember { mutableStateOf<List<Track>?>(null) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var managePlaylist by remember { mutableStateOf<PlaylistSummary?>(null) }
    var renamePlaylist by remember { mutableStateOf<PlaylistSummary?>(null) }
    var deletePlaylist by remember { mutableStateOf<PlaylistSummary?>(null) }
    var editTrack by remember { mutableStateOf<Track?>(null) }
    var artworkPickTrackId by remember { mutableStateOf<String?>(null) }
    var pendingMatchCandidate by remember { mutableStateOf<MetadataCandidate?>(null) }
    var removeTracksTarget by remember { mutableStateOf<List<Track>?>(null) }
    var showQueue by remember { mutableStateOf(false) }
    var showOutput by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<LibraryDetail?>(null) }
    var lyricsImportTrackId by remember { mutableStateOf<String?>(null) }
    var playlistCoverTargetId by remember { mutableStateOf<Long?>(null) }
    var exportPlaylistTarget by remember { mutableStateOf<PlaylistSummary?>(null) }
    var tagWriteTrack by remember { mutableStateOf<Track?>(null) }
    var pendingTagTrackId by remember { mutableStateOf<String?>(null) }
    var pendingTagFields by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showAudioSettingsDialog by remember { mutableStateOf(false) }
    var isPersonalCenterOpen by rememberSaveable { mutableStateOf(false) }
    var isSettingsOpen by rememberSaveable { mutableStateOf(false) }

    // Per-tab collapsed flag: true when the page is scrolled away from both top and bottom.
    val scrollExtents = remember { mutableStateMapOf<Int, Boolean>() }

    val selectedTab = RootTab.entries[selectedTabIndex]
    val dockCollapsed = (scrollExtents[selectedTabIndex] ?: false) && uiState.currentTrack != null
    val isImeVisible = WindowInsets.isImeVisible

    LaunchedEffect(selectedTabIndex) {
        if (pagerState.currentPage != selectedTabIndex) {
            pagerState.animateScrollToPage(selectedTabIndex)
        }
    }
    LaunchedEffect(pagerState.settledPage) {
        if (selectedTabIndex != pagerState.settledPage) {
            selectedTabIndex = pagerState.settledPage
        }
    }
    val isLyricsOpen = lyricsState.isOpen
    val editingTrack = editTrack?.let { current ->
        uiState.tracks.firstOrNull { it.id == current.id } ?: current
    }

    LaunchedEffect(detail, uiState.albums, uiState.artists, uiState.playlists) {
        val route = detail ?: return@LaunchedEffect
        val exists = when (route) {
            is LibraryDetail.Album -> uiState.albums.any { it.id == route.id }
            is LibraryDetail.Artist -> uiState.artists.any { it.name == route.name }
            is LibraryDetail.Playlist -> uiState.playlists.any { it.id == route.id }
        }
        if (!exists) detail = null
    }

    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, audioPermission) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = ContextCompat.checkSelfPermission(context, audioPermission) ==
                    PackageManager.PERMISSION_GRANTED
                if (granted && !hasAudioPermission) {
                    hasAudioPermission = true
                } else if (!granted) {
                    hasAudioPermission = false
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasAudioPermission = granted
        if (granted) {
            viewModel.scanDevice()
        } else {
            val permanentlyDenied = (context as? Activity)?.let { activity ->
                !ActivityCompat.shouldShowRequestPermissionRationale(activity, audioPermission)
            } ?: false
            if (permanentlyDenied) {
                showAudioSettingsDialog = true
            } else {
                scope.launch {
                    snackbarHostState.showSnackbar("需要音频读取权限才能扫描设备音乐")
                }
            }
        }
    }

    val tagWritePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        val trackId = pendingTagTrackId
        val fields = pendingTagFields
        pendingTagTrackId = null
        pendingTagFields = emptySet()
        if (result.resultCode == Activity.RESULT_OK && trackId != null && fields.isNotEmpty()) {
            viewModel.writeTrackTags(trackId, fields)
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("未获得文件写入授权，文件标签没有改变")
            }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (!granted) {
            scope.launch {
                snackbarHostState.showSnackbar(
                    "通知权限被拒绝，后台播放仍可继续；可在系统设置中开启媒体通知",
                )
            }
        }
    }

    val importFilesLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importFiles(uris)
    }

    val importFolderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        uri?.let(viewModel::importFolder)
    }

    val artworkPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        val trackId = artworkPickTrackId
        artworkPickTrackId = null
        if (uri != null && trackId != null) {
            viewModel.importUserArtwork(trackId, uri)
        }
    }

    val lyricsPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        val trackId = lyricsImportTrackId
        lyricsImportTrackId = null
        val track = trackId?.let { id -> uiState.tracks.firstOrNull { it.id == id } }
        if (uri != null && track != null) {
            viewModel.importLyricsFile(track, uri)
        }
    }

    val playlistCoverPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        val playlistId = playlistCoverTargetId
        playlistCoverTargetId = null
        if (uri != null && playlistId != null) {
            viewModel.setPlaylistCoverFromUri(playlistId, uri)
        }
    }

    val createM3uLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("audio/x-mpegurl"),
    ) { uri ->
        val playlist = exportPlaylistTarget
        exportPlaylistTarget = null
        if (uri != null && playlist != null) {
            viewModel.exportPlaylist(uri, playlist)
        }
    }

    val avatarPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) viewModel.setAvatarFromUri(uri)
    }

    val requestScan: () -> Unit = {
        if (hasAudioPermission) {
            viewModel.scanDevice()
        } else {
            audioPermissionLauncher.launch(audioPermission)
        }
    }

    val requestTagWrite: (Track, Set<String>) -> Unit = { track, fields ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                MediaStore.createWriteRequest(
                    context.contentResolver,
                    listOf(Uri.parse(track.uri)),
                )
            }.onSuccess { request ->
                pendingTagTrackId = track.id
                pendingTagFields = fields
                tagWritePermissionLauncher.launch(
                    IntentSenderRequest.Builder(request.intentSender).build(),
                )
            }.onFailure {
                scope.launch {
                    snackbarHostState.showSnackbar("系统无法发起标签写入授权")
                }
            }
        } else {
            viewModel.writeTrackTags(track.id, fields)
        }
    }

    LaunchedEffect(uiState.isPlaying) {
        if (
            uiState.isPlaying &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !notificationsRequested &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationsRequested = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(uiState.currentTrack?.id) {
        if (isPlayerOpen && uiState.currentTrack == null) {
            isPlayerOpen = false
        }
        if (
            lyricsState.isOpen &&
            lyricsState.trackId != null &&
            lyricsState.trackId != uiState.currentTrack?.id
        ) {
            viewModel.closeLyrics()
        }
    }

    LaunchedEffect(undoTrackId) {
        if (undoTrackId != null) {
            val result = snackbarHostState.showSnackbar(
                message = "歌曲信息已更新",
                actionLabel = "撤销",
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.undoLastMatch()
            } else {
                viewModel.clearUndoOffer()
            }
        }
    }

    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            val darkBars = isPlayerOpen || isLyricsOpen || darkTheme
            isAppearanceLightStatusBars = !darkBars
            isAppearanceLightNavigationBars = !darkBars
        }
    }

    BackHandler(enabled = isLyricsOpen || isPlayerOpen || detail != null || isSettingsOpen || isPersonalCenterOpen) {
        when {
            isLyricsOpen -> viewModel.closeLyrics()
            isPlayerOpen -> isPlayerOpen = false
            isSettingsOpen -> isSettingsOpen = false
            isPersonalCenterOpen -> isPersonalCenterOpen = false
            else -> detail = null
        }
    }

    CompositionLocalProvider(LocalAppHazeState provides hazeState) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(hazeState),
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                beyondViewportPageCount = 1,
                userScrollEnabled = !isImeVisible,
            ) { page ->
                val tab = RootTab.entries[page]
                saveableStateHolder.SaveableStateProvider(tab.name) {
                    when (tab) {
                        RootTab.Home -> HomeScreen(
                            uiState = uiState,
                            onPlay = viewModel::play,
                            onShowActions = { actionTrack = it },
                            onOpenAlbum = { detail = LibraryDetail.Album(it.id) },
                            onScan = requestScan,
                            onImportFiles = { importFilesLauncher.launch(arrayOf("audio/*")) },
                            onImportFolder = { importFolderLauncher.launch(null) },
                            onOpenPersonalCenter = { isPersonalCenterOpen = true },
                            onScrollExtentChanged = { atTop, atBottom ->
                                scrollExtents[RootTab.Home.ordinal] = !atTop && !atBottom
                            },
                            scrollToTopSignal = tabReselectSignal,
                        )

                        RootTab.Library -> LibraryScreen(
                            uiState = uiState,
                            selectedSection = LibrarySection.entries[librarySectionIndex],
                            onSectionSelected = { librarySectionIndex = it.ordinal },
                            onPlay = viewModel::play,
                            onShowActions = { actionTrack = it },
                            onScan = requestScan,
                            onCreatePlaylist = {
                                pendingPlaylistTracks = emptyList()
                                showCreatePlaylist = true
                            },
                            onManagePlaylist = { managePlaylist = it },
                            onOpenAlbum = { detail = LibraryDetail.Album(it.id) },
                            onOpenArtist = { detail = LibraryDetail.Artist(it.name) },
                            onOpenPlaylist = { detail = LibraryDetail.Playlist(it.id) },
                            onBulkFavorite = viewModel::setFavorites,
                            onBulkAddToQueue = viewModel::addTracksToQueue,
                            onBulkAddToPlaylist = { addToPlaylistTracks = it },
                            onRequestRemoveTracks = { removeTracksTarget = it },
                            onScrollExtentChanged = { atTop, atBottom ->
                                scrollExtents[RootTab.Library.ordinal] = !atTop && !atBottom
                            },
                            scrollToTopSignal = tabReselectSignal,
                        )

                        RootTab.Search -> SearchScreen(
                            uiState = uiState,
                            onPlay = viewModel::play,
                            onShowActions = { actionTrack = it },
                            onOpenLibrarySection = { section ->
                                detail = null
                                librarySectionIndex = section.ordinal
                                selectedTabIndex = RootTab.Library.ordinal
                            },
                            onOpenHome = { selectedTabIndex = RootTab.Home.ordinal },
                            onScrollExtentChanged = { atTop, atBottom ->
                                scrollExtents[RootTab.Search.ordinal] = !atTop && !atBottom
                            },
                            scrollToTopSignal = tabReselectSignal,
                        )
                    }
                }
            }

        AnimatedVisibility(
            visible = detail != null,
            modifier = Modifier.fillMaxSize(),
            enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
        ) {
            when (val route = detail) {
                is LibraryDetail.Album -> {
                    val album = uiState.albums.firstOrNull { it.id == route.id }
                    if (album != null) {
                        val tracks = uiState.tracksFor(album.trackIds)
                        AlbumDetailScreen(
                            album = album,
                            tracks = tracks,
                            currentTrackId = uiState.currentTrack?.id,
                            isPlaying = uiState.isPlaying,
                            onBack = { detail = null },
                            onPlayAll = { tracks.firstOrNull()?.let { viewModel.play(it, tracks) } },
                            onPlayTrack = { track -> viewModel.play(track, tracks) },
                            onShowActions = { actionTrack = it },
                        )
                    }
                }

                is LibraryDetail.Artist -> {
                    val artist = uiState.artists.firstOrNull { it.name == route.name }
                    if (artist != null) {
                        val albums = uiState.albumsFor(artist)
                        val tracks = albums.flatMap { uiState.tracksFor(it.trackIds) }
                            .distinctBy(Track::id)
                        ArtistDetailScreen(
                            artist = artist,
                            albums = albums,
                            tracks = tracks,
                            currentTrackId = uiState.currentTrack?.id,
                            isPlaying = uiState.isPlaying,
                            onBack = { detail = null },
                            onPlayAll = { tracks.firstOrNull()?.let { viewModel.play(it, tracks) } },
                            onPlayTrack = { track -> viewModel.play(track, tracks) },
                            onOpenAlbum = { detail = LibraryDetail.Album(it.id) },
                            onShowActions = { actionTrack = it },
                        )
                    }
                }

                is LibraryDetail.Playlist -> {
                    val playlist = uiState.playlists.firstOrNull { it.id == route.id }
                    if (playlist != null) {
                        val tracks = uiState.tracksFor(playlist.trackIds)
                        val savedPlaylistId = viewModel.playlistIdOf(playlist)
                        PlaylistDetailScreen(
                            playlist = playlist,
                            tracks = tracks,
                            currentTrackId = uiState.currentTrack?.id,
                            isPlaying = uiState.isPlaying,
                            onBack = { detail = null },
                            onPlayAll = { tracks.firstOrNull()?.let { viewModel.play(it, tracks) } },
                            onPlayTrack = { track -> viewModel.play(track, tracks) },
                            onShowActions = { actionTrack = it },
                            onRemoveTrack = savedPlaylistId?.let { id ->
                                { track -> viewModel.removeTrackFromPlaylist(id, track) }
                            },
                            onMoveTrack = savedPlaylistId?.let { id ->
                                { track, direction -> viewModel.movePlaylistTrack(id, track, direction) }
                            },
                        )
                    }
                }

                null -> Unit
            }
        }
        }

        AnimatedVisibility(
            visible = !isPlayerOpen && !isLyricsOpen && !isImeVisible,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            enter = fadeIn() + slideInVertically(initialOffsetY = { it / 3 }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 3 }),
        ) {
            val currentTrack = uiState.currentTrack
            val selectTab: (RootTab) -> Unit = { tab ->
                detail = null
                if (tab == selectedTab) {
                    tabReselectSignal++
                } else {
                    selectedTabIndex = tab.ordinal
                    tabReselectSignal = 0
                }
            }
            AnimatedContent(
                targetState = dockCollapsed,
                transitionSpec = {
                    (fadeIn(tween(260)) + scaleIn(initialScale = 0.92f, animationSpec = tween(260)))
                        .togetherWith(fadeOut(tween(200)) + scaleOut(targetScale = 0.96f, animationSpec = tween(200)))
                },
                label = "dock-morph",
            ) { collapsed ->
                if (collapsed && currentTrack != null) {
                    CollapsedDock(
                        selectedTab = selectedTab,
                        track = currentTrack,
                        isPlaying = uiState.isPlaying,
                        hazeState = hazeState,
                        onTabSelected = selectTab,
                        onOpenPlayer = { isPlayerOpen = true },
                        onTogglePlayPause = viewModel::togglePlayPause,
                    )
                } else {
                    Column {
                        if (currentTrack != null) {
                            MiniPlayer(
                                track = currentTrack,
                                isPlaying = uiState.isPlaying,
                                progress = if (uiState.durationMs > 0) {
                                    uiState.positionMs.toFloat() / uiState.durationMs
                                } else {
                                    0f
                                },
                                hazeState = hazeState,
                                onOpen = { isPlayerOpen = true },
                                onTogglePlayPause = viewModel::togglePlayPause,
                                onNext = viewModel::next,
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                        FloatingTabBar(
                            selectedTab = selectedTab,
                            onTabSelected = selectTab,
                            hazeState = hazeState,
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = isPlayerOpen,
            modifier = Modifier.fillMaxSize(),
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
        ) {
            val currentTrack = uiState.currentTrack
            if (currentTrack != null) {
                NowPlayingScreen(
                    uiState = uiState,
                    onClose = { isPlayerOpen = false },
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onNext = viewModel::next,
                    onPrevious = viewModel::previous,
                    onSeek = viewModel::seekTo,
                    onToggleFavorite = viewModel::toggleCurrentFavorite,
                    onToggleShuffle = viewModel::toggleShuffle,
                    onCycleRepeat = viewModel::cycleRepeatMode,
                    onMore = { actionTrack = currentTrack },
                    onLyrics = viewModel::openLyrics,
                    onQueue = { showQueue = true },
                    onOutput = { showOutput = true },
                )
            }
        }

        AnimatedVisibility(
            visible = isPersonalCenterOpen,
            modifier = Modifier.fillMaxSize(),
            enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
        ) {
            PersonalCenterScreen(
                nickname = uiState.settings.nickname,
                avatarPath = uiState.settings.avatarPath,
                onBack = { isPersonalCenterOpen = false },
                onPickAvatar = { avatarPicker.launch("image/*") },
                onNicknameChange = viewModel::setNickname,
                onOpenSettings = { isSettingsOpen = true },
            )
        }

        AnimatedVisibility(
            visible = isSettingsOpen,
            modifier = Modifier.fillMaxSize(),
            enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
        ) {
            SettingsScreen(
                uiState = uiState,
                onScan = requestScan,
                onImportFiles = { importFilesLauncher.launch(arrayOf("audio/*")) },
                onImportFolder = { importFolderLauncher.launch(null) },
                onShortAudioChange = viewModel::setIncludeShortAudio,
                onMinDurationChange = viewModel::setMinDurationSeconds,
                onCloudMatchingChange = viewModel::setCloudMatchingEnabled,
                onWifiOnlyChange = viewModel::setWifiOnly,
                onAutoLyricsChange = viewModel::setAutoFetchLyrics,
                onBatchMatch = viewModel::startBatchMatching,
                onSleepTimerChange = viewModel::setSleepTimer,
                onGaplessChange = viewModel::setGaplessPlayback,
                onCrossfadeChange = viewModel::setCrossfadeSeconds,
                onOpenDuplicateFinder = viewModel::openDuplicateFinder,
                onThemeModeChange = viewModel::setThemeMode,
                onClearArtworkCache = viewModel::clearArtworkCache,
                onFolderVisibilityChange = viewModel::setIgnoredFolders,
                scrollToTopSignal = 0,
                onBack = { isSettingsOpen = false },
            )
        }

        if (isLyricsOpen) {
            val currentTrack = uiState.currentTrack
            if (currentTrack != null) {
                LyricsScreen(
                    track = currentTrack,
                    positionMs = uiState.positionMs,
                    state = lyricsState,
                    onClose = viewModel::closeLyrics,
                    onFetchLyrics = { viewModel.fetchLyrics(currentTrack) },
                    onSeekMs = viewModel::seekToMs,
                    onOffsetChange = { viewModel.setLyricsOffset(currentTrack, it) },
                    onImportLrc = {
                        lyricsImportTrackId = currentTrack.id
                        lyricsPicker.launch("*/*")
                    },
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    bottom = if (isPlayerOpen || isLyricsOpen) 24.dp else 156.dp,
                ),
        )

        if (actionTrack != null) {
            val track = actionTrack!!
            SongActionsSheet(
                track = track,
                onDismiss = { actionTrack = null },
                onPlay = { viewModel.play(track, uiState.tracks) },
                onPlayNext = { viewModel.playNext(track) },
                onAddToQueue = { viewModel.addToQueue(track) },
                onToggleFavorite = { viewModel.toggleFavorite(track) },
                onAddToPlaylist = { addToPlaylistTracks = listOf(track) },
                onMatch = { viewModel.startMatch(track) },
                onEdit = { editTrack = track },
                onUndoMatch = if (track.matchSnapshot != null || track.matchHistoryCount > 0) {
                    { viewModel.undoMatchFor(track) }
                } else {
                    null
                },
                onRestoreOriginal = if (track.originalSnapshot != null) {
                    { viewModel.restoreOriginalMetadata(track.id) }
                } else {
                    null
                },
                onWriteTags = if (viewModel.canWriteTags(track) && track.isAvailable) {
                    { tagWriteTrack = track }
                } else {
                    null
                },
                onUndoTags = if (track.tagWriteHistoryCount > 0) {
                    { viewModel.undoTagWrite(track.id) }
                } else {
                    null
                },
                onRemoveFromLibrary = { removeTracksTarget = listOf(track) },
            )
        }

        if (addToPlaylistTracks != null) {
            val tracksToAdd = addToPlaylistTracks!!
            PlaylistPickSheet(
                playlists = uiState.playlists,
                tracks = tracksToAdd,
                onDismiss = { addToPlaylistTracks = null },
                onSelect = { playlist ->
                    viewModel.playlistIdOf(playlist)?.let { id ->
                        viewModel.addTracksToPlaylist(id, tracksToAdd)
                    }
                    addToPlaylistTracks = null
                },
                onCreateNew = {
                    pendingPlaylistTracks = tracksToAdd
                    addToPlaylistTracks = null
                    showCreatePlaylist = true
                },
            )
        }

        if (showCreatePlaylist) {
            CreatePlaylistDialog(
                onDismiss = {
                    showCreatePlaylist = false
                    pendingPlaylistTracks = null
                },
                onConfirm = { name ->
                    val tracksToAdd = pendingPlaylistTracks.orEmpty()
                    viewModel.createPlaylist(name, tracksToAdd)
                    showCreatePlaylist = false
                    pendingPlaylistTracks = null
                },
            )
        }

        if (managePlaylist != null) {
            val playlist = managePlaylist!!
            PlaylistManageSheet(
                playlist = playlist,
                onDismiss = { managePlaylist = null },
                onChangeCover = {
                    val id = viewModel.playlistIdOf(playlist)
                    if (id != null) {
                        playlistCoverTargetId = id
                        playlistCoverPicker.launch("image/*")
                    }
                },
                onRename = { renamePlaylist = playlist },
                onExportM3u = {
                    val name = playlist.title
                        .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                        .ifBlank { "playlist" }
                    exportPlaylistTarget = playlist
                    createM3uLauncher.launch("$name.m3u")
                },
                onDelete = { deletePlaylist = playlist },
            )
        }

        if (renamePlaylist != null) {
            val playlist = renamePlaylist!!
            CreatePlaylistDialog(
                title = "重命名播放列表",
                initialName = playlist.title,
                confirmLabel = "保存",
                onDismiss = { renamePlaylist = null },
                onConfirm = { name ->
                    viewModel.playlistIdOf(playlist)?.let { viewModel.renamePlaylist(it, name) }
                    renamePlaylist = null
                },
            )
        }

        if (deletePlaylist != null) {
            val playlist = deletePlaylist!!
            AlertDialog(
                onDismissRequest = { deletePlaylist = null },
                title = { Text("删除播放列表？") },
                text = { Text("“${playlist.title}”会被删除，里面的歌曲仍保留在资料库中。") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            viewModel.playlistIdOf(playlist)?.let(viewModel::deletePlaylist)
                            deletePlaylist = null
                        },
                    ) { Text("删除") }
                },
                dismissButton = {
                    TextButton(onClick = { deletePlaylist = null }) { Text("取消") }
                },
            )
        }

        if (editingTrack != null) {
            TrackEditDialog(
                track = editingTrack,
                tagWritable = viewModel.canWriteTags(editingTrack),
                onDismiss = { editTrack = null },
                onSave = { payload ->
                    viewModel.saveUserMetadata(
                        trackId = editingTrack.id,
                        payload = payload,
                        artworkPath = null,
                    ) { success ->
                        if (success) editTrack = null
                    }
                },
                onRestoreOriginal = if (editingTrack.originalSnapshot != null) {
                    {
                        viewModel.restoreOriginalMetadata(editingTrack.id)
                        editTrack = null
                    }
                } else {
                    null
                },
                onPickArtwork = {
                    artworkPickTrackId = editingTrack.id
                    artworkPicker.launch("image/*")
                },
            )
        }

        if (removeTracksTarget != null) {
            val tracks = removeTracksTarget!!
            AlertDialog(
                onDismissRequest = { removeTracksTarget = null },
                title = {
                    Text(if (tracks.size == 1) "从资料库移除？" else "移除 ${tracks.size} 首歌曲？")
                },
                text = {
                    Text(
                        if (tracks.size == 1) {
                            "只会移除“${tracks.first().title}”的资料库记录，不会删除设备上的音频文件。"
                        } else {
                            "只会移除这些歌曲的资料库记录，不会删除设备上的音频文件。"
                        },
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            viewModel.removeTracks(tracks)
                            removeTracksTarget = null
                        },
                    ) { Text("移除") }
                },
                dismissButton = {
                    TextButton(onClick = { removeTracksTarget = null }) { Text("取消") }
                },
            )
        }

        if (matchState.isOpen) {
            MetadataMatchSheet(
                state = matchState,
                onDismiss = viewModel::dismissMatch,
                onSearch = viewModel::searchMatch,
                onApply = { pendingMatchCandidate = it },
            )
        }

        val matchTrack = matchState.track
        val candidate = pendingMatchCandidate
        if (matchTrack != null && candidate != null) {
            MatchConfirmDialog(
                track = matchTrack,
                candidate = candidate,
                isApplying = matchState.isApplying,
                onDismiss = { pendingMatchCandidate = null },
                onConfirm = { fields ->
                    viewModel.applyMatch(candidate, fields)
                    pendingMatchCandidate = null
                },
            )
        }

        if (showQueue) {
            QueueSheet(
                queue = uiState.queue,
                currentTrackId = uiState.currentTrack?.id,
                onDismiss = { showQueue = false },
                onSelect = { index ->
                    viewModel.playQueueItem(index)
                    showQueue = false
                },
                onRemove = viewModel::removeQueueItem,
            )
        }

        if (batchState.isOpen) {
            BatchMatchSheet(
                state = batchState,
                onDismiss = viewModel::dismissBatchMatching,
                onUndoBatch = { viewModel.undoLastBatch() },
            )
        }

        if (showOutput) {
            OutputSheet(
                onDismiss = { showOutput = false },
                onOpenBluetoothSettings = {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                    showOutput = false
                },
            )
        }

        if (tagWriteTrack != null) {
            val track = tagWriteTrack!!
            WriteTagsDialog(
                track = track,
                onDismiss = { tagWriteTrack = null },
                onConfirm = { fields ->
                    tagWriteTrack = null
                    requestTagWrite(track, fields)
                },
            )
        }

        if (duplicateState.isOpen) {
            DuplicateMergeSheet(
                state = duplicateState,
                onDismiss = viewModel::dismissDuplicateFinder,
                onMerge = viewModel::mergeDuplicateGroup,
            )
        }

        if (showAudioSettingsDialog) {
            AlertDialog(
                onDismissRequest = { showAudioSettingsDialog = false },
                title = { Text("需要音频读取权限") },
                text = {
                    Text(
                        "音频权限已被拒绝。你可以前往系统设置，为「音乐」开启“音乐和音频”权限，" +
                            "然后返回应用扫描本地音乐。应用不会上传音频文件。",
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showAudioSettingsDialog = false
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.parse("package:${context.packageName}"),
                                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }
                        },
                    ) { Text("打开系统设置") }
                },
                dismissButton = {
                    TextButton(onClick = { showAudioSettingsDialog = false }) {
                        Text("稍后")
                    }
                },
            )
        }

        if (!uiState.settings.onboardingCompleted) {
            BackHandler { }
            OnboardingScreen(
                settings = uiState.settings,
                onCloudMatchingChange = viewModel::setCloudMatchingEnabled,
                onScan = {
                    viewModel.completeOnboarding()
                    requestScan()
                },
                onImportFolder = {
                    viewModel.completeOnboarding()
                    importFolderLauncher.launch(null)
                },
                onSkip = viewModel::completeOnboarding,
                modifier = Modifier.fillMaxSize(),
            )
        }

        AnimatedVisibility(
            visible = !isAppReady,
            modifier = Modifier
                .fillMaxSize()
                .zIndex(100f),
            enter = EnterTransition.None,
            exit = fadeOut(animationSpec = tween(260)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .clickable(onClick = {}),
            )
        }
    }
    }
}
