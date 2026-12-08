package com.yinyue.music.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yinyue.music.BuildConfig
import com.yinyue.music.data.settings.AppSettings
import com.yinyue.music.data.settings.ThemeMode
import com.yinyue.music.ui.MusicUiState
import com.yinyue.music.ui.components.FolderSelectionSheet
import com.yinyue.music.ui.components.ScreenBottomInset
import com.yinyue.music.ui.theme.MusicCornerRadius

private enum class SettingsSection(
    val title: String,
    val icon: ImageVector,
    val tint: Color,
) {
    Library("资料库与扫描", Icons.Rounded.FolderOpen, Color(0xFF3A8F6A)),
    Playback("播放", Icons.Rounded.Headphones, Color(0xFF6D6DE8)),
    Matching("歌曲信息匹配", Icons.Rounded.Cloud, Color(0xFF2D77D0)),
    Appearance("外观与动效", Icons.Rounded.Palette, Color(0xFFB9548C)),
    Storage("存储", Icons.Rounded.Storage, Color(0xFF6D737B)),
    About("关于与隐私", Icons.Rounded.Info, Color(0xFF2D77D0)),
}

@Composable
fun SettingsScreen(
    uiState: MusicUiState,
    onScan: () -> Unit,
    onImportFiles: () -> Unit,
    onImportFolder: () -> Unit,
    onShortAudioChange: (Boolean) -> Unit,
    onMinDurationChange: (Int) -> Unit,
    onCloudMatchingChange: (Boolean) -> Unit,
    onWifiOnlyChange: (Boolean) -> Unit,
    onAutoLyricsChange: (Boolean) -> Unit,
    onBatchMatch: () -> Unit,
    onSleepTimerChange: (Int?) -> Unit,
    onGaplessChange: (Boolean) -> Unit,
    onCrossfadeChange: (Int) -> Unit,
    onOpenDuplicateFinder: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onClearArtworkCache: () -> Unit,
    onFolderVisibilityChange: (Set<String>) -> Unit,
    scrollToTopSignal: Int,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
) {
    val settings = uiState.settings
    val listState = rememberLazyListState()
    var sectionName by rememberSaveable { mutableStateOf<String?>(null) }
    val section = sectionName?.let { name ->
        SettingsSection.entries.firstOrNull { it.name == name }
    }
    LaunchedEffect(scrollToTopSignal) {
        // Re-entering or re-tapping the 设置 tab always returns to the category list.
        sectionName = null
        if (scrollToTopSignal > 0) listState.animateScrollToItem(0)
    }
    LaunchedEffect(sectionName) {
        listState.scrollToItem(0)
    }

    var showDurationDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var showFolderSelection by remember { mutableStateOf(false) }
    val ignoredFolderCount = uiState.scannedFolders.count {
        it.key in settings.ignoredFolderKeys
    }
    var showCrossfadeDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = section != null) {
        sectionName = null
    }
    BackHandler(enabled = onBack != null && section == null) {
        onBack?.invoke()
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 18.dp,
            bottom = ScreenBottomInset,
        ),
    ) {
        if (section == null) {
            item {
                Column(Modifier.padding(horizontal = 4.dp)) {
                    if (onBack != null) {
                        IconButton(
                            onClick = { onBack() },
                            modifier = Modifier.align(Alignment.Start),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "返回",
                            )
                        }
                    }
                    Text(
                        text = "设置",
                        style = MaterialTheme.typography.displayLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "音乐只属于你和这台设备",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                SettingsGroup(title = null) {
                    SettingsSection.entries.forEachIndexed { index, entry ->
                        if (index > 0) GroupDivider()
                        SettingRow(
                            icon = entry.icon,
                            title = entry.title,
                            subtitle = sectionSubtitle(entry, uiState, ignoredFolderCount),
                            iconTint = entry.tint,
                            onClick = { sectionName = entry.name },
                            trailing = { Chevron() },
                        )
                    }
                }
            }

            item {
                SettingsFootnote()
            }
        } else {
            item {
                SectionHeader(
                    title = section.title,
                    onBack = { sectionName = null },
                )
            }

            item {
                SettingsGroup(title = null) {
                    when (section) {
                        SettingsSection.Library -> LibrarySettingsContent(
                            uiState = uiState,
                            settings = settings,
                            ignoredFolderCount = ignoredFolderCount,
                            onScan = onScan,
                            onImportFiles = onImportFiles,
                            onImportFolder = onImportFolder,
                            onChooseFolders = { showFolderSelection = true },
                            onEditMinDuration = { showDurationDialog = true },
                            onShortAudioChange = onShortAudioChange,
                            onOpenDuplicateFinder = onOpenDuplicateFinder,
                        )

                        SettingsSection.Playback -> PlaybackSettingsContent(
                            settings = settings,
                            sleepTimerMinutes = uiState.sleepTimerMinutes,
                            onOpenSleepTimer = { showSleepTimerDialog = true },
                            onGaplessChange = onGaplessChange,
                            onOpenCrossfade = { showCrossfadeDialog = true },
                        )

                        SettingsSection.Matching -> MatchingSettingsContent(
                            settings = settings,
                            onCloudMatchingChange = onCloudMatchingChange,
                            onWifiOnlyChange = onWifiOnlyChange,
                            onAutoLyricsChange = onAutoLyricsChange,
                            onBatchMatch = onBatchMatch,
                        )

                        SettingsSection.Appearance -> AppearanceSettingsContent(
                            settings = settings,
                            onOpenTheme = { showThemeDialog = true },
                        )

                        SettingsSection.Storage -> StorageSettingsContent(
                            onClearArtworkCache = onClearArtworkCache,
                            onScan = onScan,
                        )

                        SettingsSection.About -> AboutSettingsContent(
                            onOpenPrivacy = { showPrivacyDialog = true },
                        )
                    }
                }
            }

            item {
                SettingsFootnote()
            }
        }
    }

    if (showFolderSelection) {
        FolderSelectionSheet(
            folders = uiState.scannedFolders,
            ignoredKeys = settings.ignoredFolderKeys,
            onDismiss = { showFolderSelection = false },
            onApply = onFolderVisibilityChange,
        )
    }

    if (showDurationDialog) {
        OptionDialog(
            title = "最短歌曲时长",
            options = listOf(0 to "不限", 15 to "15 秒", 30 to "30 秒", 60 to "60 秒"),
            selected = if (settings.includeShortAudio) 0 else settings.minDurationSeconds,
            onSelected = { value ->
                if (value == 0) {
                    onShortAudioChange(true)
                } else {
                    onShortAudioChange(false)
                    onMinDurationChange(value)
                }
                showDurationDialog = false
            },
            onDismiss = { showDurationDialog = false },
        )
    }

    if (showSleepTimerDialog) {
        OptionDialog(
            title = "睡眠定时器",
            options = listOf(0 to "关闭", 15 to "15 分钟", 30 to "30 分钟", 45 to "45 分钟", 60 to "60 分钟"),
            selected = uiState.sleepTimerMinutes ?: 0,
            onSelected = { value ->
                onSleepTimerChange(value.takeIf { it > 0 })
                showSleepTimerDialog = false
            },
            onDismiss = { showSleepTimerDialog = false },
        )
    }

    if (showCrossfadeDialog) {
        OptionDialog(
            title = "交叉淡入淡出",
            options = listOf(0 to "关闭", 3 to "3 秒", 6 to "6 秒", 12 to "12 秒"),
            selected = settings.crossfadeSeconds,
            onSelected = { value ->
                onCrossfadeChange(value)
                showCrossfadeDialog = false
            },
            onDismiss = { showCrossfadeDialog = false },
        )
    }

    if (showThemeDialog) {
        val options = listOf(
            ThemeMode.System to "跟随系统",
            ThemeMode.Light to "浅色",
            ThemeMode.Dark to "深色",
        )
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            title = { Text("外观") },
            text = {
                Column {
                    options.forEach { (mode, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onThemeModeChange(mode)
                                    showThemeDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = settings.themeMode == mode,
                                onClick = {
                                    onThemeModeChange(mode)
                                    showThemeDialog = false
                                },
                            )
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThemeDialog = false }) { Text("完成") }
            },
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("隐私与第三方服务") },
            text = {
                Text(
                    "「音乐」不会上传音频文件，也不要求账号。\n\n" +
                        "开启云端匹配后，应用会把歌名、歌手、专辑和时长发送到歌曲信息检索服务；" +
                        "封面和歌词会在取得后缓存到本机。当前元数据来自 iTunes Search API，" +
                        "无足够可信结果时降级到 MusicBrainz；封面可能来自 Cover Art Archive；" +
                        "歌词来自 LRCLIB。关闭云端匹配后不会发起这些请求。\n\n" +
                        "标签写回只在本机修改你逐次授权的文件标签，并保存原值快照；" +
                        "音频内容不会离开设备。你可以随时在设置中清除封面缓存或关闭网络匹配。",
                )
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) { Text("知道了") }
            },
        )
    }
}

private fun sectionSubtitle(
    section: SettingsSection,
    uiState: MusicUiState,
    ignoredFolderCount: Int,
): String = when (section) {
    SettingsSection.Library -> when {
        uiState.scanState.isScanning -> "正在扫描媒体库…"
        ignoredFolderCount > 0 -> "扫描、导入与文件夹，已隐藏 $ignoredFolderCount 个文件夹"
        else -> "扫描、导入、文件夹与重复歌曲"
    }

    SettingsSection.Playback -> uiState.sleepTimerMinutes?.let {
        "睡眠定时 $it 分钟后暂停"
    } ?: "后台播放、无缝播放与交叉淡入淡出"

    SettingsSection.Matching -> if (uiState.settings.cloudMatchingEnabled) {
        "云端匹配已开启，自动获取歌词"
    } else {
        "云端匹配已关闭，只使用本地信息"
    }

    SettingsSection.Appearance -> when (uiState.settings.themeMode) {
        ThemeMode.System -> "跟随系统外观，自动切换深浅色"
        ThemeMode.Light -> "浅色外观，液态玻璃效果"
        ThemeMode.Dark -> "深色外观，液态玻璃效果"
    }

    SettingsSection.Storage -> "封面缓存与资料库索引"
    SettingsSection.About -> "版本 ${BuildConfig.VERSION_NAME} 与数据用途"
}

@Composable
private fun SectionHeader(
    title: String,
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "返回设置",
                tint = MaterialTheme.colorScheme.onBackground,
            )
        }
        Spacer(Modifier.width(4.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.displayMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

@Composable
private fun LibrarySettingsContent(
    uiState: MusicUiState,
    settings: AppSettings,
    ignoredFolderCount: Int,
    onScan: () -> Unit,
    onImportFiles: () -> Unit,
    onImportFolder: () -> Unit,
    onChooseFolders: () -> Unit,
    onEditMinDuration: () -> Unit,
    onShortAudioChange: (Boolean) -> Unit,
    onOpenDuplicateFinder: () -> Unit,
) {
    SettingRow(
        icon = Icons.Rounded.Refresh,
        title = if (uiState.scanState.isScanning) "正在扫描…" else "扫描设备音乐",
        subtitle = if (uiState.scanState.isScanning) {
            uiState.scanState.progress?.let { "${it.current} / ${it.total}" } ?: "正在读取媒体库"
        } else {
            "读取媒体库中已授权的音频"
        },
        iconTint = Color(0xFF3A8F6A),
        onClick = if (uiState.scanState.isScanning) null else onScan,
        trailing = { ValueText(if (uiState.scanState.isScanning) "扫描中" else "立即扫描") },
    )
    GroupDivider()
    SettingRow(
        icon = Icons.Rounded.FolderOpen,
        title = "导入音频文件",
        subtitle = "从系统文件选择器选择歌曲",
        iconTint = Color(0xFFDB8B2A),
        onClick = onImportFiles,
        trailing = { Chevron() },
    )
    GroupDivider()
    SettingRow(
        icon = Icons.Rounded.FolderOpen,
        title = "添加音乐文件夹",
        subtitle = "保留原文件位置，后续可继续扫描",
        iconTint = Color(0xFFDB8B2A),
        onClick = onImportFolder,
        trailing = { Chevron() },
    )
    GroupDivider()
    SettingRow(
        icon = Icons.Rounded.FolderOpen,
        title = "选择音频文件夹",
        subtitle = if (uiState.scannedFolders.isEmpty()) {
            "扫描完成后可在这里选择要显示的文件夹"
        } else {
            "已扫描 ${uiState.scannedFolders.size} 个文件夹，隐藏 $ignoredFolderCount 个"
        },
        iconTint = Color(0xFF2C8FA8),
        onClick = onChooseFolders,
        trailing = { Chevron() },
    )
    GroupDivider()
    SettingRow(
        icon = Icons.Rounded.GraphicEq,
        title = "最短歌曲时长",
        subtitle = "过滤铃声与提示音",
        iconTint = Color(0xFF6D6DE8),
        onClick = onEditMinDuration,
        trailing = {
            ValueText(if (settings.includeShortAudio) "不限" else "${settings.minDurationSeconds} 秒")
        },
    )
    GroupDivider()
    SettingSwitchRow(
        icon = Icons.Rounded.Lyrics,
        title = "显示短音频",
        subtitle = "包含不足 30 秒的片段",
        iconTint = Color(0xFF2C8FA8),
        checked = settings.includeShortAudio,
        onCheckedChange = onShortAudioChange,
    )
    GroupDivider()
    SettingRow(
        icon = Icons.Rounded.Storage,
        title = "整理重复歌曲",
        subtitle = "按歌名、歌手和时长识别，只整理资料库记录",
        iconTint = Color(0xFFB9548C),
        onClick = onOpenDuplicateFinder,
        trailing = { Chevron() },
    )
}

@Composable
private fun PlaybackSettingsContent(
    settings: AppSettings,
    sleepTimerMinutes: Int?,
    onOpenSleepTimer: () -> Unit,
    onGaplessChange: (Boolean) -> Unit,
    onOpenCrossfade: () -> Unit,
) {
    SettingRow(
        icon = Icons.Rounded.Headphones,
        title = "后台播放与锁屏控制",
        subtitle = "通知栏、锁屏、有线和蓝牙耳机",
        iconTint = Color(0xFF3A8F6A),
        trailing = { ValueText("已开启") },
    )
    GroupDivider()
    SettingRow(
        icon = Icons.Rounded.GraphicEq,
        title = "音频焦点",
        subtitle = "来电或其他应用播放时自动处理",
        iconTint = Color(0xFF6D6DE8),
        trailing = { ValueText("系统托管") },
    )
    GroupDivider()
    SettingRow(
        icon = Icons.Rounded.Headphones,
        title = "耳机断开时暂停",
        subtitle = "避免从扬声器意外外放",
        iconTint = Color(0xFF3A8F6A),
        trailing = { ValueText("已开启") },
    )
    GroupDivider()
    SettingRow(
        icon = Icons.Rounded.GraphicEq,
        title = "睡眠定时器",
        subtitle = "时间到后自动暂停播放",
        iconTint = Color(0xFFB9548C),
        onClick = onOpenSleepTimer,
        trailing = {
            ValueText(sleepTimerMinutes?.let { "$it 分钟" } ?: "关闭")
        },
    )
    GroupDivider()
    SettingSwitchRow(
        icon = Icons.Rounded.GraphicEq,
        title = "无缝播放",
        subtitle = "解码器支持时相邻音轨无间隙；下次启动播放服务后生效",
        iconTint = Color(0xFF6D6DE8),
        checked = settings.gaplessPlayback,
        onCheckedChange = onGaplessChange,
    )
    GroupDivider()
    SettingRow(
        icon = Icons.Rounded.GraphicEq,
        title = "交叉淡入淡出",
        subtitle = "安全增益过渡，不重叠两套播放器",
        iconTint = Color(0xFFB9548C),
        onClick = onOpenCrossfade,
        trailing = {
            ValueText(
                if (settings.crossfadeSeconds <= 0) "关闭"
                else "${settings.crossfadeSeconds} 秒",
            )
        },
    )
}

@Composable
private fun MatchingSettingsContent(
    settings: AppSettings,
    onCloudMatchingChange: (Boolean) -> Unit,
    onWifiOnlyChange: (Boolean) -> Unit,
    onAutoLyricsChange: (Boolean) -> Unit,
    onBatchMatch: () -> Unit,
) {
    SettingSwitchRow(
        icon = Icons.Rounded.Cloud,
        title = "云端匹配",
        subtitle = "只发送歌曲信息，不上传音频",
        iconTint = Color(0xFF2D77D0),
        checked = settings.cloudMatchingEnabled,
        onCheckedChange = onCloudMatchingChange,
    )
    GroupDivider()
    SettingSwitchRow(
        icon = Icons.Rounded.Wifi,
        title = "仅在 Wi-Fi 下匹配",
        subtitle = "批量匹配和歌词获取时节省流量",
        iconTint = Color(0xFF2D77D0),
        checked = settings.wifiOnly,
        onCheckedChange = onWifiOnlyChange,
        enabled = settings.cloudMatchingEnabled,
    )
    GroupDivider()
    SettingSwitchRow(
        icon = Icons.Rounded.Lyrics,
        title = "自动获取歌词",
        subtitle = "匹配歌曲时同时补全同步歌词",
        iconTint = Color(0xFF2C8FA8),
        checked = settings.autoFetchLyrics,
        onCheckedChange = onAutoLyricsChange,
        enabled = settings.cloudMatchingEnabled,
    )
    GroupDivider()
    SettingRow(
        icon = Icons.Rounded.CloudQueue,
        title = "批量完善歌曲信息",
        subtitle = "自动应用高置信结果，最多 100 首",
        iconTint = Color(0xFF2D77D0),
        onClick = onBatchMatch,
        trailing = { ValueText("开始") },
    )
}

@Composable
private fun AppearanceSettingsContent(
    settings: AppSettings,
    onOpenTheme: () -> Unit,
) {
    SettingRow(
        icon = Icons.Rounded.Palette,
        title = "外观",
        subtitle = "跟随系统、浅色或深色",
        iconTint = Color(0xFFB9548C),
        onClick = onOpenTheme,
        trailing = {
            ValueText(
                when (settings.themeMode) {
                    ThemeMode.System -> "跟随系统"
                    ThemeMode.Light -> "浅色"
                    ThemeMode.Dark -> "深色"
                },
            )
        },
    )
    GroupDivider()
    SettingRow(
        icon = Icons.Rounded.Animation,
        title = "液态玻璃",
        subtitle = "根据设备能力自动选择模糊等级",
        iconTint = Color(0xFF6D6DE8),
        trailing = { ValueText("自动") },
    )
}

@Composable
private fun StorageSettingsContent(
    onClearArtworkCache: () -> Unit,
    onScan: () -> Unit,
) {
    SettingRow(
        icon = Icons.Rounded.Storage,
        title = "封面缓存",
        subtitle = "清除后云端封面会在下次显示时重新获取",
        iconTint = Color(0xFF6D737B),
        onClick = onClearArtworkCache,
        trailing = { ValueText("清除") },
    )
    GroupDivider()
    SettingRow(
        icon = Icons.Rounded.Refresh,
        title = "重建资料库索引",
        subtitle = "重新扫描已授权的本地音频，不会删除文件",
        iconTint = Color(0xFFDB8B2A),
        onClick = onScan,
        trailing = { Chevron() },
    )
}

@Composable
private fun AboutSettingsContent(
    onOpenPrivacy: () -> Unit,
) {
    SettingRow(
        icon = Icons.Rounded.Info,
        title = "版本",
        iconTint = Color(0xFF2D77D0),
        trailing = { ValueText(BuildConfig.VERSION_NAME) },
    )
    GroupDivider()
    SettingRow(
        icon = Icons.Rounded.Cloud,
        title = "隐私与第三方服务",
        subtitle = "查看数据用途与许可",
        iconTint = Color(0xFF2D77D0),
        onClick = onOpenPrivacy,
        trailing = { Chevron() },
    )
}

@Composable
private fun SettingsFootnote() {
    Text(
        text = "音频始终留在本机。云匹配关闭时，应用不会发起元数据请求。",
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 22.dp),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun OptionDialog(
    title: String,
    options: List<Pair<Int, String>>,
    selected: Int,
    onSelected: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { (value, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelected(value) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = selected == value,
                            onClick = { onSelected(value) },
                        )
                        Text(label)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun SettingsGroup(
    title: String?,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.padding(top = 26.dp)) {
        if (title != null) {
            Text(
                text = title,
                modifier = Modifier.padding(start = 8.dp, bottom = 8.dp),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(MusicCornerRadius))
                .background(MaterialTheme.colorScheme.surface),
            content = content,
        )
    }
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    iconTint: Color,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier.clickable(onClick = onClick)
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingIcon(icon = icon, tint = iconTint)
        Spacer(Modifier.width(12.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        trailing()
    }
}

@Composable
private fun SettingSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    iconTint: Color,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    SettingRow(
        icon = icon,
        title = title,
        subtitle = subtitle,
        iconTint = iconTint,
        trailing = {
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                ),
            )
        },
    )
}

@Composable
private fun SettingIcon(icon: ImageVector, tint: Color) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(MusicCornerRadius))
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = tint,
        )
    }
}

@Composable
private fun ValueText(value: String) {
    Text(
        text = value,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Chevron() {
    Icon(
        imageVector = Icons.Rounded.ChevronRight,
        contentDescription = null,
        modifier = Modifier.size(20.dp),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun GroupDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 58.dp, end = 14.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
    )
}
