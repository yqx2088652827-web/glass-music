package com.yinyue.music.ui

import android.app.Application
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yinyue.music.data.LibraryRepository
import com.yinyue.music.data.MetadataPayload
import com.yinyue.music.data.ScanProgress
import com.yinyue.music.data.ScanResult
import com.yinyue.music.data.SavedPlaylist
import com.yinyue.music.data.library.DuplicateGroup
import com.yinyue.music.data.lyrics.LyricsProvider
import com.yinyue.music.data.metadata.MetadataCandidate
import com.yinyue.music.data.metadata.MetadataMatcher
import com.yinyue.music.data.settings.AppSettings
import com.yinyue.music.data.settings.SettingsRepository
import com.yinyue.music.data.settings.ThemeMode
import com.yinyue.music.domain.model.AlbumSummary
import com.yinyue.music.domain.model.ArtistSummary
import com.yinyue.music.domain.model.MetadataFields
import com.yinyue.music.domain.model.PlaylistSummary
import com.yinyue.music.domain.model.RepeatMode
import com.yinyue.music.domain.model.ScannedFolder
import com.yinyue.music.domain.model.Track
import com.yinyue.music.playback.PlaybackConnection
import com.yinyue.music.playback.PlaybackSnapshot
import com.yinyue.music.widget.MusicWidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

data class ScanUiState(
    val isScanning: Boolean = false,
    val progress: ScanProgress? = null,
    val lastResult: ScanResult? = null,
)

data class MatchUiState(
    val isOpen: Boolean = false,
    val track: Track? = null,
    val query: String = "",
    val isLoading: Boolean = false,
    val isApplying: Boolean = false,
    val candidates: List<MetadataCandidate> = emptyList(),
    val errorMessage: String? = null,
)

data class BatchMatchUiState(
    val isOpen: Boolean = false,
    val isRunning: Boolean = false,
    val total: Int = 0,
    val current: Int = 0,
    val applied: Int = 0,
    val skipped: Int = 0,
    val failed: Int = 0,
    val batchId: String? = null,
)

data class DuplicateUiState(
    val isOpen: Boolean = false,
    val isLoading: Boolean = false,
    val isMerging: Boolean = false,
    val groups: List<DuplicateGroup> = emptyList(),
)

data class LyricsUiState(
    val isOpen: Boolean = false,
    val trackId: String? = null,
    val isLoading: Boolean = false,
    val content: String? = null,
    val errorMessage: String? = null,
)

data class MusicUiState(
    val tracks: List<Track> = emptyList(),
    val albums: List<AlbumSummary> = emptyList(),
    val artists: List<ArtistSummary> = emptyList(),
    val playlists: List<PlaylistSummary> = emptyList(),
    val recentlyPlayed: List<Track> = emptyList(),
    val recentlyAdded: List<AlbumSummary> = emptyList(),
    val mostPlayed: List<Track> = emptyList(),
    val queue: List<Track> = emptyList(),
    val currentTrack: Track? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isShuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.Off,
    val settings: AppSettings = AppSettings(),
    val scanState: ScanUiState = ScanUiState(),
    val scannedFolders: List<ScannedFolder> = emptyList(),
    val isConnected: Boolean = false,
    val sleepTimerMinutes: Int? = null,
) {
    val favorites: List<Track>
        get() = tracks.filter(Track::favorite)

    fun tracksFor(ids: List<String>): List<Track> {
        if (ids.isEmpty()) return emptyList()
        val byId = tracks.associateBy(Track::id)
        return ids.mapNotNull(byId::get)
    }

    fun albumsFor(artist: ArtistSummary): List<AlbumSummary> =
        albums.filter { it.artist == artist.name && it.title in artist.albumTitles }
}

class MusicViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = LibraryRepository(application)
    private val settingsRepository = SettingsRepository(application)
    private val playback = PlaybackConnection(application)
    private val metadataMatcher = MetadataMatcher()
    private val lyricsProvider = LyricsProvider()
    private val preferences = application.getSharedPreferences("playback_state", 0)

    private val settings = MutableStateFlow(settingsRepository.load())
    private val scanState = MutableStateFlow(ScanUiState())
    private val matchState = MutableStateFlow(MatchUiState())
    private val lyricsState = MutableStateFlow(LyricsUiState())
    private val undoTrackId = MutableStateFlow<String?>(null)
    private val batchState = MutableStateFlow(BatchMatchUiState())
    private val duplicateState = MutableStateFlow(DuplicateUiState())
    private val sleepTimer = MutableStateFlow<Int?>(null)
    private var sleepJob: Job? = null
    private val _isAppReady = MutableStateFlow(false)

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    private var lastRecordedId: String? = null
    private var lastPersistAt = 0L
    private var lastSavedQueueKey = ""
    private var lastWidgetKey = ""
    private var didRestore = false

    private val baseUiState: StateFlow<MusicUiState> = combine(
        repository.tracks,
        repository.savedPlaylists,
        playback.state,
        settings,
        scanState,
    ) { tracks, savedPlaylists, playbackState, appSettings, scan ->
        buildUiState(tracks, savedPlaylists, playbackState, appSettings, scan)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = MusicUiState(settings = settings.value),
    )

    val uiState: StateFlow<MusicUiState> = combine(baseUiState, sleepTimer) { state, timer ->
        state.copy(sleepTimerMinutes = timer)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = MusicUiState(settings = settings.value),
    )

    val matchUiState: StateFlow<MatchUiState> = matchState.asStateFlow()
    val lyricsUiState: StateFlow<LyricsUiState> = lyricsState.asStateFlow()
    val undoMatchTrackId: StateFlow<String?> = undoTrackId.asStateFlow()
    val batchMatchState: StateFlow<BatchMatchUiState> = batchState.asStateFlow()
    val duplicateUiState: StateFlow<DuplicateUiState> = duplicateState.asStateFlow()
    val isAppReady: StateFlow<Boolean> = _isAppReady.asStateFlow()

    init {
        playback.configureCrossfade(settings.value.crossfadeSeconds)
        playback.connect()
        viewModelScope.launch {
            runCatching { repository.load() }
            runCatching { repository.backfillFolderMetadataIfNeeded() }
            restorePlaybackStateIfNeeded()
            refreshWidget(playback.state.value)
            // Keep the solid-color gate up until the local library and, where available,
            // the restored media session are ready. A failed/slow service must not block entry.
            withTimeoutOrNull(1_500L) {
                playback.state.first { it.connected }
            }
            delay(120L)
            _isAppReady.value = true
        }
        viewModelScope.launch {
            playback.state.collect { snapshot ->
                maybeRecordPlay(snapshot)
                persistPlayback(snapshot)
            }
        }
    }

    fun scanDevice() {
        if (scanState.value.isScanning) return
        viewModelScope.launch {
            scanState.value = ScanUiState(isScanning = true)
            runCatching {
                val mediaResult = repository.scanMediaStore(
                    minDurationSeconds = settings.value.minDurationSeconds,
                    includeShortAudio = settings.value.includeShortAudio,
                    onProgress = { progress ->
                        scanState.update { it.copy(progress = progress) }
                    },
                )
                val folderResult = repository.rescanSavedFolders(
                    minDurationSeconds = settings.value.minDurationSeconds,
                    includeShortAudio = settings.value.includeShortAudio,
                    onProgress = { progress ->
                        scanState.update { it.copy(progress = progress) }
                    },
                )
                ScanResult(
                    imported = mediaResult.imported + folderResult.imported,
                    skipped = mediaResult.skipped + folderResult.skipped,
                    failed = mediaResult.failed + folderResult.failed,
                )
            }.onSuccess { result ->
                val unavailable = runCatching { repository.reconcileFileAvailability() }.getOrDefault(0)
                scanState.value = ScanUiState(isScanning = false, lastResult = result)
                postMessage(
                    when {
                        result.imported > 0 -> "扫描完成，新增 ${result.imported} 首歌曲"
                        unavailable > 0 -> "扫描完成，$unavailable 个文件当前不可用"
                        else -> "扫描完成，没有发现新歌曲"
                    },
                )
                restorePlaybackStateIfNeeded()
            }.onFailure { error ->
                scanState.value = ScanUiState(isScanning = false)
                postMessage(error.userMessage("扫描失败"))
            }
        }
    }

    fun importFiles(uris: List<Uri>) {
        if (uris.isEmpty() || scanState.value.isScanning) return
        viewModelScope.launch {
            scanState.value = ScanUiState(isScanning = true)
            runCatching {
                repository.importUris(
                    uris = uris,
                    minDurationSeconds = settings.value.minDurationSeconds,
                    includeShortAudio = settings.value.includeShortAudio,
                    onProgress = { progress ->
                        scanState.update { it.copy(progress = progress) }
                    },
                )
            }.onSuccess { result ->
                scanState.value = ScanUiState(isScanning = false, lastResult = result)
                postMessage("已导入 ${result.imported} 首歌曲")
                restorePlaybackStateIfNeeded()
            }.onFailure { error ->
                scanState.value = ScanUiState(isScanning = false)
                postMessage(error.userMessage("导入失败"))
            }
        }
    }

    fun importFolder(treeUri: Uri) {
        if (scanState.value.isScanning) return
        viewModelScope.launch {
            scanState.value = ScanUiState(isScanning = true)
            runCatching {
                repository.importFolder(
                    treeUri = treeUri,
                    minDurationSeconds = settings.value.minDurationSeconds,
                    includeShortAudio = settings.value.includeShortAudio,
                    onProgress = { progress ->
                        scanState.update { it.copy(progress = progress) }
                    },
                )
            }.onSuccess { result ->
                scanState.value = ScanUiState(isScanning = false, lastResult = result)
                postMessage("已导入 ${result.imported} 首歌曲")
                restorePlaybackStateIfNeeded()
            }.onFailure { error ->
                scanState.value = ScanUiState(isScanning = false)
                postMessage(error.userMessage("导入文件夹失败"))
            }
        }
    }

    fun play(track: Track, queue: List<Track> = uiState.value.tracks) {
        val usable = queue.filter(Track::isAvailable)
            .ifEmpty { listOf(track) }
        val index = usable.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        playback.playQueue(usable, index)
    }

    fun playPlaylist(playlist: PlaylistSummary) {
        val queue = uiState.value.tracksFor(playlist.trackIds)
        queue.firstOrNull()?.let { play(it, queue) }
    }

    fun togglePlayPause() = playback.togglePlayPause()
    fun next() = playback.next()
    fun previous() = playback.previous()
    fun seekTo(fraction: Float) = playback.seekToFraction(fraction)
    fun seekToMs(positionMs: Long) = playback.seekTo(positionMs)
    fun toggleShuffle() = playback.toggleShuffle()
    fun cycleRepeatMode() = playback.cycleRepeatMode()

    fun toggleFavorite(track: Track) {
        viewModelScope.launch {
            repository.setFavorite(track.id, !track.favorite)
            if (uiState.value.currentTrack?.id == track.id) {
                postMessage(if (track.favorite) "已取消收藏" else "已收藏")
            }
        }
    }

    fun toggleCurrentFavorite() {
        uiState.value.currentTrack?.let(::toggleFavorite)
    }

    fun playNext(track: Track) {
        playback.playNext(track)
        postMessage("已加入下一首播放")
    }

    fun addToQueue(track: Track) {
        playback.addToQueue(track)
        postMessage("已加入播放队列")
    }

    fun addTracksToQueue(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        tracks.forEach(playback::addToQueue)
        postMessage("已加入 ${tracks.size} 首歌曲到播放队列")
    }

    fun setFavorites(tracks: List<Track>, favorite: Boolean) {
        if (tracks.isEmpty()) return
        viewModelScope.launch {
            repository.setFavorites(tracks.map(Track::id), favorite)
            postMessage(if (favorite) "已收藏 ${tracks.size} 首歌曲" else "已取消收藏")
        }
    }

    fun removeTracks(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        viewModelScope.launch {
            repository.removeTracks(tracks.map(Track::id))
            postMessage("已从资料库移除 ${tracks.size} 首歌曲")
        }
    }

    fun removeQueueItem(index: Int) = playback.removeQueueItem(index)

    fun playQueueItem(index: Int) = playback.playQueueItem(index)

    fun removeFromLibrary(track: Track) {
        viewModelScope.launch {
            repository.removeTrack(track.id)
            postMessage("已从资料库移除")
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val updated = transform(settings.value)
        settings.value = updated
        settingsRepository.save(updated)
    }

    fun setThemeMode(mode: ThemeMode) = updateSettings { it.copy(themeMode = mode) }
    fun setCloudMatchingEnabled(enabled: Boolean) = updateSettings { it.copy(cloudMatchingEnabled = enabled) }
    fun setWifiOnly(enabled: Boolean) = updateSettings { it.copy(wifiOnly = enabled) }
    fun setAutoFetchLyrics(enabled: Boolean) = updateSettings { it.copy(autoFetchLyrics = enabled) }
    fun setIncludeShortAudio(enabled: Boolean) = updateSettings { it.copy(includeShortAudio = enabled) }
    fun setMinDurationSeconds(seconds: Int) = updateSettings { it.copy(minDurationSeconds = seconds) }
    fun setGaplessPlayback(enabled: Boolean) = updateSettings { it.copy(gaplessPlayback = enabled) }

    fun setNickname(nickname: String) = updateSettings { it.copy(nickname = nickname.trim().take(24)) }

    fun setAvatarPath(path: String?) = updateSettings { it.copy(avatarPath = path) }

    fun setAvatarFromUri(uri: Uri) {
        viewModelScope.launch {
            val path = withContext(Dispatchers.IO) {
                runCatching {
                    val app = getApplication<Application>()
                    val file = java.io.File(app.filesDir, "avatar_image")
                    app.contentResolver.openInputStream(uri)?.use { input ->
                        file.outputStream().use { output -> input.copyTo(output) }
                    }
                    file.absolutePath
                }.getOrNull()
            }
            if (path != null) setAvatarPath(path)
        }
    }

    fun setCrossfadeSeconds(seconds: Int) {
        val safe = seconds.coerceIn(0, 12)
        updateSettings { it.copy(crossfadeSeconds = safe) }
        playback.configureCrossfade(safe)
    }

    fun setIgnoredFolders(keys: Set<String>) {
        val current = uiState.value.currentTrack
        if (current != null && current.effectiveFolderKey in keys) {
            playback.pause()
        }
        updateSettings { it.copy(ignoredFolderKeys = keys) }
    }

    fun completeOnboarding() = updateSettings { it.copy(onboardingCompleted = true) }

    fun setSleepTimer(minutes: Int?) {
        sleepJob?.cancel()
        sleepJob = null
        if (minutes == null || minutes <= 0) {
            sleepTimer.value = null
            postMessage("睡眠定时器已关闭")
            return
        }
        sleepTimer.value = minutes
        sleepJob = viewModelScope.launch {
            delay(minutes * 60_000L)
            playback.pause()
            sleepTimer.value = null
            postMessage("睡眠定时器结束，已暂停播放")
        }
        postMessage("将在 $minutes 分钟后暂停播放")
    }

    fun clearArtworkCache() {
        viewModelScope.launch {
            repository.clearArtworkCache()
            postMessage("封面缓存已清除")
        }
    }

    fun startMatch(track: Track, query: String? = null) {
        if (!settings.value.cloudMatchingEnabled) {
            postMessage("请先在设置中开启云端歌曲信息匹配")
            return
        }
        if (!canUseNetwork()) {
            postMessage(if (settings.value.wifiOnly) "当前仅允许在 Wi-Fi 下匹配" else "当前没有可用网络")
            return
        }
        val searchQuery = query.orEmpty().trim()
        matchState.value = MatchUiState(
            isOpen = true,
            track = track,
            query = searchQuery,
            isLoading = true,
        )
        viewModelScope.launch {
            runCatching { metadataMatcher.search(track, searchQuery.ifBlank { null }) }
                .onSuccess { candidates ->
                    matchState.update {
                        it.copy(
                            isLoading = false,
                            candidates = candidates,
                            errorMessage = if (candidates.isEmpty()) "没有找到足够可信的结果" else null,
                        )
                    }
                }
                .onFailure { error ->
                    matchState.update {
                        it.copy(isLoading = false, errorMessage = error.userMessage("匹配失败"))
                    }
                }
        }
    }

    fun searchMatch(query: String) {
        val track = matchState.value.track ?: return
        startMatch(track, query)
    }

    fun dismissMatch() {
        matchState.value = MatchUiState()
    }

    fun applyMatch(
        candidate: MetadataCandidate,
        fields: Set<String> = MetadataFields.All,
    ) {
        val track = matchState.value.track ?: return
        if (matchState.value.isApplying || fields.isEmpty()) return
        if (!canUseNetwork()) {
            postMessage(if (settings.value.wifiOnly) "当前仅允许在 Wi-Fi 下匹配" else "当前没有可用网络")
            return
        }
        matchState.update { it.copy(isApplying = true) }
        viewModelScope.launch {
            runCatching {
                val artworkPath = if (MetadataFields.Artwork in fields) {
                    candidate.artworkUrl?.let { url ->
                        repository.downloadArtwork(url, "cloud-${track.id}")
                    }
                } else {
                    null
                }
                var lyrics: String? = null
                var lyricsSource: String? = null
                if (MetadataFields.Lyrics in fields) {
                    val matchedTrack = track.copy(
                        title = candidate.title,
                        artist = candidate.artist,
                        album = candidate.album,
                        durationMs = candidate.durationMs.takeIf { it > 0 } ?: track.durationMs,
                    )
                    lyricsProvider.fetch(matchedTrack)?.let {
                        lyrics = it.content
                        lyricsSource = it.source
                    }
                }
                repository.applyCloudMetadata(
                    trackId = track.id,
                    payload = MetadataPayload(
                        title = candidate.title,
                        artist = candidate.artist,
                        album = candidate.album,
                        albumArtist = candidate.albumArtist,
                        trackNumber = candidate.trackNumber,
                        discNumber = candidate.discNumber,
                        year = candidate.year,
                        genre = candidate.genre,
                    ),
                    artworkPath = artworkPath,
                    lyrics = lyrics,
                    lyricsSource = lyricsSource,
                    fields = fields,
                    source = candidate.source,
                )
            }.onSuccess {
                undoTrackId.value = track.id
                matchState.value = MatchUiState()
            }.onFailure { error ->
                matchState.update {
                    it.copy(isApplying = false, errorMessage = error.userMessage("匹配应用失败"))
                }
            }
        }
    }

    fun undoLastMatch() {
        val trackId = undoTrackId.value ?: return
        viewModelScope.launch {
            runCatching { repository.undoLastMatch(trackId) }
                .onSuccess { restored ->
                    if (restored) {
                        undoTrackId.value = null
                        postMessage("已撤销歌曲信息更新")
                    } else {
                        undoTrackId.value = null
                        postMessage("没有可撤销的匹配记录")
                    }
                }
                .onFailure {
                    undoTrackId.value = null
                    postMessage(it.userMessage("撤销失败"))
                }
        }
    }

    fun clearUndoOffer() {
        undoTrackId.value = null
    }

    fun undoMatchFor(track: Track) {
        viewModelScope.launch {
            val restored = runCatching { repository.undoLastMatch(track.id) }.getOrDefault(false)
            postMessage(if (restored) "已撤销这首歌的匹配" else "没有可撤销的匹配记录")
        }
    }

    fun startBatchMatching() {
        if (batchState.value.isRunning) return
        if (!settings.value.cloudMatchingEnabled) {
            postMessage("请先在设置中开启云端歌曲信息匹配")
            return
        }
        if (!canUseNetwork()) {
            postMessage(if (settings.value.wifiOnly) "当前仅允许在 Wi-Fi 下匹配" else "当前没有可用网络")
            return
        }
        val targets = uiState.value.tracks
            .filter { it.artist.isBlank() || it.album.isBlank() || it.artworkPath == null }
            .take(100)
        if (targets.isEmpty()) {
            postMessage("没有需要完善的歌曲")
            return
        }
        val batchId = java.util.UUID.randomUUID().toString()
        batchState.value = BatchMatchUiState(
            isOpen = true,
            isRunning = true,
            total = targets.size,
            batchId = batchId,
        )
        viewModelScope.launch {
            var applied = 0
            var skipped = 0
            var failed = 0
            targets.forEachIndexed { index, track ->
                val candidates = runCatching { metadataMatcher.search(track) }.getOrNull()
                val best = candidates?.firstOrNull()
                val durationCloseEnough = best != null &&
                    (track.durationMs <= 0L || best.durationMs <= 0L ||
                        abs(track.durationMs - best.durationMs) <= 5_000L)
                val runnerUp = candidates?.getOrNull(1)
                val uniquelyLeading = best != null &&
                    (runnerUp == null || best.confidence - runnerUp.confidence >= 8)
                if (best != null && best.confidence >= 92 && durationCloseEnough && uniquelyLeading) {
                    runCatching {
                        val artworkPath = best.artworkUrl?.let { url ->
                            repository.downloadArtwork(url, "cloud-${track.id}")
                        }
                        var lyrics: String? = null
                        var lyricsSource: String? = null
                        if (settings.value.autoFetchLyrics) {
                            val matchedTrack = track.copy(
                                title = best.title,
                                artist = best.artist,
                                album = best.album,
                                durationMs = best.durationMs.takeIf { it > 0 } ?: track.durationMs,
                            )
                            lyricsProvider.fetch(matchedTrack)?.let {
                                lyrics = it.content
                                lyricsSource = it.source
                            }
                        }
                        repository.applyCloudMetadata(
                            trackId = track.id,
                            payload = MetadataPayload(
                                title = best.title,
                                artist = best.artist,
                                album = best.album,
                                albumArtist = best.albumArtist,
                                trackNumber = best.trackNumber,
                                discNumber = best.discNumber,
                                year = best.year,
                                genre = best.genre,
                            ),
                            artworkPath = artworkPath,
                            lyrics = lyrics,
                            lyricsSource = lyricsSource,
                            source = best.source,
                            batchId = batchId,
                        )
                    }.onSuccess { applied++ }.onFailure { failed++ }
                } else {
                    skipped++
                }
                batchState.update {
                    it.copy(
                        isRunning = index < targets.lastIndex,
                        current = index + 1,
                        applied = applied,
                        skipped = skipped,
                        failed = failed,
                    )
                }
            }
            postMessage("批量匹配完成：更新 $applied 首，跳过 $skipped 首")
        }
    }

    fun undoLastBatch(batchId: String? = batchState.value.batchId) {
        viewModelScope.launch {
            val restored = runCatching { repository.undoLastBatch(batchId) }.getOrDefault(0)
            if (restored > 0) {
                batchState.update {
                    it.copy(applied = 0, isRunning = false, batchId = null)
                }
                postMessage("已撤销本批 $restored 首歌曲的更新")
            } else {
                postMessage("没有可撤销的批量更新")
            }
        }
    }

    fun dismissBatchMatching() {
        batchState.value = BatchMatchUiState()
    }

    fun saveUserMetadata(
        trackId: String,
        payload: MetadataPayload,
        artworkPath: String?,
        onDone: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            val success = runCatching {
                repository.saveUserMetadata(trackId, payload, artworkPath)
            }.isSuccess
            onDone(success)
            postMessage(if (success) "歌曲信息已保存" else "保存失败")
        }
    }

    fun restoreOriginalMetadata(trackId: String) {
        viewModelScope.launch {
            val restored = runCatching { repository.restoreOriginal(trackId) }.getOrDefault(false)
            postMessage(if (restored) "已恢复原始标签信息" else "没有可恢复的原始信息")
        }
    }

    fun openLyrics() {
        val track = uiState.value.currentTrack ?: return
        lyricsState.value = LyricsUiState(
            isOpen = true,
            trackId = track.id,
            content = track.lyrics,
        )
        if (track.lyrics.isNullOrBlank()) {
            viewModelScope.launch {
                val embedded = runCatching { repository.readEmbeddedLyrics(track) }.getOrNull()
                if (!embedded.isNullOrBlank()) {
                    repository.saveLyrics(track.id, embedded, "内嵌歌词")
                    if (lyricsState.value.trackId == track.id) {
                        lyricsState.update {
                            it.copy(content = embedded, isLoading = false, errorMessage = null)
                        }
                    }
                    return@launch
                }
                if (
                    lyricsState.value.trackId == track.id &&
                    settings.value.cloudMatchingEnabled &&
                    settings.value.autoFetchLyrics
                ) {
                    fetchLyrics(track)
                }
            }
        }
    }

    fun closeLyrics() {
        lyricsState.value = LyricsUiState()
    }

    fun fetchLyrics(track: Track? = uiState.value.currentTrack) {
        val current = track ?: return
        if (lyricsState.value.isLoading) return
        if (!canUseNetwork()) {
            lyricsState.value = LyricsUiState(
                isOpen = true,
                trackId = current.id,
                errorMessage = if (settings.value.wifiOnly) "当前仅允许在 Wi-Fi 下获取歌词" else "当前没有可用网络",
            )
            return
        }
        lyricsState.update {
            LyricsUiState(isOpen = true, trackId = current.id, isLoading = true)
        }
        viewModelScope.launch {
            runCatching { lyricsProvider.fetch(current) }
                .onSuccess { result ->
                    if (result == null) {
                        lyricsState.value = LyricsUiState(
                            isOpen = true,
                            trackId = current.id,
                            errorMessage = "暂时没有找到这首歌的歌词",
                        )
                    } else {
                        repository.saveLyrics(current.id, result.content, result.source)
                        lyricsState.value = LyricsUiState(
                            isOpen = true,
                            trackId = current.id,
                            content = result.content,
                        )
                        postMessage("歌词已更新")
                    }
                }
                .onFailure { error ->
                    lyricsState.value = LyricsUiState(
                        isOpen = true,
                        trackId = current.id,
                        errorMessage = error.userMessage("歌词获取失败"),
                    )
                }
        }
    }

    fun setLyricsOffset(track: Track, offsetMs: Long) {
        viewModelScope.launch {
            repository.saveLyricsOffset(track.id, offsetMs)
        }
    }

    fun canWriteTags(track: Track): Boolean = repository.canWriteTags(track)

    fun writeTrackTags(trackId: String, fields: Set<String>) {
        viewModelScope.launch {
            val result = runCatching { repository.writeMediaStoreTags(trackId, fields) }
                .getOrElse {
                    com.yinyue.music.data.TagWriteResult(
                        false,
                        it.userMessage("写入文件标签失败"),
                    )
                }
            postMessage(result.message)
        }
    }

    fun undoTagWrite(trackId: String) {
        viewModelScope.launch {
            val restored = runCatching { repository.undoLastTagWrite(trackId) }.getOrDefault(false)
            postMessage(
                if (restored) "已恢复写入前的文件标签" else "没有可恢复的文件标签快照",
            )
        }
    }

    fun openDuplicateFinder() {
        duplicateState.value = DuplicateUiState(isOpen = true, isLoading = true)
        viewModelScope.launch {
            val groups = runCatching { repository.findDuplicateGroups() }.getOrDefault(emptyList())
            duplicateState.update { it.copy(isLoading = false, groups = groups) }
        }
    }

    fun dismissDuplicateFinder() {
        duplicateState.value = DuplicateUiState()
    }

    fun mergeDuplicateGroup(group: DuplicateGroup) {
        if (duplicateState.value.isMerging) return
        val primary = group.primaryCandidate
        val duplicates = group.tracks.filter { it.id != primary.id }.map(Track::id)
        if (duplicates.isEmpty()) return
        val currentId = uiState.value.currentTrack?.id
        val queueIds = uiState.value.queue.map(Track::id).toSet()
        if (duplicates.any { it == currentId || it in queueIds }) {
            postMessage("请先切换正在播放的重复歌曲或从队列移除后再合并")
            return
        }
        duplicateState.update { it.copy(isMerging = true) }
        viewModelScope.launch {
            val result = runCatching {
                repository.mergeDuplicates(primary.id, duplicates)
            }.getOrNull()
            val groups = runCatching { repository.findDuplicateGroups() }.getOrDefault(emptyList())
            duplicateState.update { it.copy(isMerging = false, groups = groups) }
            postMessage(
                when {
                    result == null -> "合并失败，未修改任何音频文件"
                    result.failed > 0 -> "已合并 ${result.removed} 首，${result.failed} 首失败"
                    else -> "已合并 ${result.removed} 首重复记录，未删除任何音频文件"
                },
            )
        }
    }

    fun importLyricsFile(track: Track, uri: Uri) {
        viewModelScope.launch {
            val content = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver
                        .openInputStream(uri)
                        ?.bufferedReader()
                        ?.use { it.readText() }
                }.getOrNull()
            }
            if (content.isNullOrBlank()) {
                postMessage("无法读取歌词文件")
                return@launch
            }
            repository.saveLyrics(track.id, content, "本地 LRC")
            lyricsState.value = LyricsUiState(
                isOpen = true,
                trackId = track.id,
                content = content,
            )
            postMessage("歌词已导入")
        }
    }

    fun createPlaylist(
        name: String,
        tracksToAdd: List<Track> = emptyList(),
        onDone: (Long?) -> Unit = {},
    ) {
        viewModelScope.launch {
            val id = runCatching { repository.createPlaylist(name) }.getOrNull()
            if (id != null && tracksToAdd.isNotEmpty()) {
                repository.addTracksToPlaylist(id, tracksToAdd.map(Track::id))
            }
            onDone(id)
            postMessage(if (id != null) "播放列表已创建" else "无法创建播放列表")
        }
    }

    fun setPlaylistCoverFromUri(playlistId: Long, uri: Uri) {
        viewModelScope.launch {
            val success = runCatching { repository.setPlaylistCoverFromUri(playlistId, uri) }
                .getOrDefault(false)
            postMessage(if (success) "播放列表封面已更新" else "封面更新失败")
        }
    }

    fun importUserArtwork(trackId: String, uri: Uri, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val success = runCatching { repository.importUserArtwork(trackId, uri) }
                .getOrDefault(false)
            onDone(success)
            postMessage(if (success) "封面已更新" else "封面更新失败")
        }
    }

    fun renamePlaylist(playlistId: Long, name: String) {
        viewModelScope.launch {
            repository.renamePlaylist(playlistId, name)
            postMessage("播放列表已重命名")
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
            postMessage("播放列表已删除")
        }
    }

    fun addTrackToPlaylist(playlistId: Long, track: Track) {
        addTracksToPlaylist(playlistId, listOf(track))
    }

    fun addTracksToPlaylist(playlistId: Long, tracks: List<Track>) {
        if (tracks.isEmpty()) return
        viewModelScope.launch {
            repository.addTracksToPlaylist(playlistId, tracks.map(Track::id))
            postMessage("已添加 ${tracks.size} 首歌曲到播放列表")
        }
    }

    fun removeTrackFromPlaylist(playlistId: Long, track: Track) {
        viewModelScope.launch {
            repository.removeFromPlaylist(playlistId, track.id)
            postMessage("已从播放列表移除")
        }
    }

    fun movePlaylistTrack(playlistId: Long, track: Track, direction: Int) {
        viewModelScope.launch {
            repository.movePlaylistTrack(playlistId, track.id, direction)
        }
    }

    fun exportPlaylist(uri: Uri, playlist: PlaylistSummary) {
        val tracks = uiState.value.tracksFor(playlist.trackIds)
        viewModelScope.launch(Dispatchers.IO) {
            val success = runCatching {
                val content = buildString {
                    appendLine("#EXTM3U")
                    tracks.forEach { track ->
                        appendLine(
                            "#EXTINF:${track.durationMs / 1_000L},${track.displayArtist} - ${track.title}",
                        )
                        appendLine(track.uri)
                    }
                }
                getApplication<Application>().contentResolver.openOutputStream(uri)?.use {
                    it.write(content.toByteArray(Charsets.UTF_8))
                } ?: error("无法创建导出文件")
            }.isSuccess
            postMessage(if (success) "已导出 ${tracks.size} 首歌曲" else "M3U 导出失败")
        }
    }

    fun playlistIdOf(playlist: PlaylistSummary): Long? =
        playlist.id.removePrefix("saved:").toLongOrNull()

    override fun onCleared() {
        sleepJob?.cancel()
        playback.release()
    }

    private fun restorePlaybackStateIfNeeded() {
        if (didRestore) return
        val tracks = repository.tracks.value
        if (tracks.isEmpty()) return
        didRestore = true

        val ids = preferences.getString(KEY_QUEUE_IDS, "").orEmpty()
            .split(',')
            .filter(String::isNotBlank)
        if (ids.isEmpty()) return
        val byId = tracks.associateBy(Track::id)
        val queue = ids.mapNotNull(byId::get)
        if (queue.isEmpty()) return
        val index = preferences.getInt(KEY_QUEUE_INDEX, 0).coerceIn(queue.indices)
        val position = preferences.getLong(KEY_POSITION, 0L)
        playback.restoreQueue(queue, index, position)
    }

    private fun maybeRecordPlay(snapshot: PlaybackSnapshot) {
        val trackId = snapshot.currentTrackId ?: return
        if (!snapshot.isPlaying) return
        if (trackId == lastRecordedId) return
        lastRecordedId = trackId
        viewModelScope.launch(Dispatchers.IO) {
            repository.recordPlayed(trackId)
        }
    }

    private fun persistPlayback(snapshot: PlaybackSnapshot) {
        refreshWidget(snapshot)
        if (!snapshot.connected || snapshot.queueTrackIds.isEmpty()) return
        val queueKey = snapshot.queueTrackIds.joinToString(",")
        val now = System.currentTimeMillis()
        if (queueKey == lastSavedQueueKey && now - lastPersistAt < 4_000L) return
        lastSavedQueueKey = queueKey
        lastPersistAt = now
        preferences.edit()
            .putString(KEY_QUEUE_IDS, queueKey)
            .putInt(KEY_QUEUE_INDEX, snapshot.currentIndex)
            .putLong(KEY_POSITION, snapshot.positionMs)
            .apply()
    }

    private fun refreshWidget(snapshot: PlaybackSnapshot) {
        val track = snapshot.currentTrackId?.let { id ->
            repository.tracks.value.firstOrNull { it.id == id }
        }
        if (track == null && snapshot.currentTrackId != null) return
        val key = "${snapshot.currentTrackId}|${snapshot.isPlaying}"
        if (key == lastWidgetKey) return
        lastWidgetKey = key
        MusicWidgetUpdater.update(getApplication(), track, snapshot.isPlaying)
    }

    private fun canUseNetwork(): Boolean {
        val manager = getApplication<Application>()
            .getSystemService(ConnectivityManager::class.java)
        val capabilities = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
        val online = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        if (!settings.value.wifiOnly) return online
        return online && (
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            )
    }

    private fun buildUiState(
        tracks: List<Track>,
        savedPlaylists: List<SavedPlaylist>,
        playbackSnapshot: PlaybackSnapshot,
        appSettings: AppSettings,
        scan: ScanUiState,
    ): MusicUiState {
        val visibleTracks = tracks.filter {
            it.effectiveFolderKey !in appSettings.ignoredFolderKeys
        }
        val scannedFolders = tracks
            .groupBy(Track::effectiveFolderKey)
            .map { (key, folderTracks) ->
                ScannedFolder(
                    key = key,
                    displayName = folderTracks.firstNotNullOfOrNull {
                        it.folderName.takeIf(String::isNotBlank)
                    } ?: "其他音频",
                    trackCount = folderTracks.size,
                )
            }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.displayName })

        val byId = visibleTracks.associateBy(Track::id)
        val albums = buildAlbums(visibleTracks)
        val artists = buildArtists(visibleTracks)
        val playlists = buildPlaylists(visibleTracks, savedPlaylists, byId)
        val current = playbackSnapshot.currentTrackId?.let(byId::get)
        val queue = playbackSnapshot.queueTrackIds.mapNotNull(byId::get)
        val recent = visibleTracks.filter { it.lastPlayedAt > 0L }
            .sortedByDescending(Track::lastPlayedAt)
            .take(12)
        val mostPlayed = visibleTracks.filter { it.playCount > 0 }
            .sortedWith(compareByDescending<Track> { it.playCount }.thenByDescending { it.lastPlayedAt })
            .take(10)
        val recentAlbumIds = visibleTracks.sortedByDescending(Track::dateAdded)
            .mapNotNull { track -> albums.firstOrNull { track.id in it.trackIds }?.id }
            .distinct()
            .take(6)
        val albumsById = albums.associateBy(AlbumSummary::id)

        return MusicUiState(
            tracks = visibleTracks,
            albums = albums,
            artists = artists,
            playlists = playlists,
            recentlyPlayed = recent,
            recentlyAdded = recentAlbumIds.mapNotNull(albumsById::get),
            mostPlayed = mostPlayed,
            queue = queue,
            currentTrack = current,
            isPlaying = playbackSnapshot.isPlaying,
            isBuffering = playbackSnapshot.isBuffering,
            positionMs = playbackSnapshot.positionMs,
            durationMs = playbackSnapshot.durationMs.takeIf { it > 0L }
                ?: current?.durationMs ?: 0L,
            isShuffleEnabled = playbackSnapshot.isShuffleEnabled,
            repeatMode = playbackSnapshot.repeatMode,
            settings = appSettings,
            scanState = scan,
            scannedFolders = scannedFolders,
            isConnected = playbackSnapshot.connected,
        )
    }

    private fun buildAlbums(tracks: List<Track>): List<AlbumSummary> {
        return tracks.groupBy { track ->
            track.displayAlbum to track.albumArtist.ifBlank { track.displayArtist }
        }.map { (key, albumTracks) ->
            val ordered = albumTracks.sortedWith(
                compareBy<Track>({ it.discNumber }, { it.trackNumber }, { it.title }),
            )
            AlbumSummary(
                id = "album:${key.first}|${key.second}",
                title = key.first,
                artist = key.second,
                artworkPath = ordered.firstNotNullOfOrNull(Track::artworkPath),
                trackIds = ordered.map(Track::id),
            )
        }.sortedBy { it.title.lowercase() }
    }

    private fun buildArtists(tracks: List<Track>): List<ArtistSummary> {
        return tracks.groupBy(Track::displayArtist).map { (name, artistTracks) ->
            ArtistSummary(
                name = name,
                artworkPath = artistTracks.firstNotNullOfOrNull(Track::artworkPath),
                albumTitles = artistTracks.map(Track::displayAlbum).distinct(),
                trackCount = artistTracks.size,
            )
        }.sortedBy { it.name.lowercase() }
    }

    private fun buildPlaylists(
        tracks: List<Track>,
        saved: List<SavedPlaylist>,
        byId: Map<String, Track>,
    ): List<PlaylistSummary> {
        val result = mutableListOf<PlaylistSummary>()
        val favorites = tracks.filter(Track::favorite)
        if (favorites.isNotEmpty()) {
            result += PlaylistSummary(
                id = "system:favorites",
                title = "我喜欢的音乐",
                subtitle = "${favorites.size} 首歌曲",
                trackIds = favorites.map(Track::id),
                artworkPath = favorites.firstNotNullOfOrNull(Track::artworkPath),
                isSystem = true,
            )
        }
        val recent = tracks.filter { it.lastPlayedAt > 0L }
            .sortedByDescending(Track::lastPlayedAt)
            .take(50)
        if (recent.isNotEmpty()) {
            result += PlaylistSummary(
                id = "system:recent",
                title = "最近播放",
                subtitle = "${recent.size} 首歌曲",
                trackIds = recent.map(Track::id),
                artworkPath = recent.firstNotNullOfOrNull(Track::artworkPath),
                isSystem = true,
            )
        }
        val mostPlayed = tracks.filter { it.playCount > 0 }
            .sortedByDescending(Track::playCount)
            .take(50)
        if (mostPlayed.isNotEmpty()) {
            result += PlaylistSummary(
                id = "system:most-played",
                title = "最常播放",
                subtitle = "${mostPlayed.size} 首歌曲",
                trackIds = mostPlayed.map(Track::id),
                artworkPath = mostPlayed.firstNotNullOfOrNull(Track::artworkPath),
                isSystem = true,
            )
        }
        saved.forEach { playlist ->
            val visibleIds = playlist.trackIds.filter(byId::containsKey)
            result += PlaylistSummary(
                id = "saved:${playlist.id}",
                title = playlist.name,
                subtitle = "${visibleIds.size} 首歌曲",
                trackIds = visibleIds,
                artworkPath = playlist.coverPath
                    ?: visibleIds.firstNotNullOfOrNull { byId[it]?.artworkPath },
            )
        }
        return result
    }

    private fun postMessage(message: String) {
        _messages.tryEmit(message)
    }

    private fun Throwable.userMessage(fallback: String): String =
        localizedMessage?.takeIf(String::isNotBlank)?.let { "$fallback：$it" } ?: fallback

    private companion object {
        const val KEY_QUEUE_IDS = "queue_ids"
        const val KEY_QUEUE_INDEX = "queue_index"
        const val KEY_POSITION = "queue_position"
    }
}
