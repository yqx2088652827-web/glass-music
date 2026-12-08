# 「音乐」项目架构

> 本文描述当前已实现工程的分层、数据流、关键实现约束与后续方向。
> 产品需求见 [PRD.md](PRD.md)。

## 1. 整体结构

```text
┌─────────────────────────────────────────────────────────────┐
│ Compose UI                                                  │
│ MusicApp / Screens / Dialogs / Components                    │
└───────────────┬───────────────────────────────┬─────────────┘
                │ MusicUiState                  │ Intent
                ▼                               ▼
┌─────────────────────────────────────────────────────────────┐
│ MusicViewModel                                               │
│  · combine(library flows + playback + settings + scan)       │
│  · 权限后的扫描触发、匹配流程、歌词、播放列表编排             │
└───────┬───────────────────┬──────────────────┬──────────────┘
        │                   │                  │
        ▼                   ▼                  ▼
┌───────────────┐  ┌─────────────────┐  ┌─────────────────────┐
│LibraryRepository│  │PlaybackConnection│  │Metadata / Lyrics    │
│ SQLite + SAF   │  │Media3 Controller │  │iTunes / MusicBrainz │
└───────┬───────┘  └────────┬────────┘  │LRCLIB / embedded     │
        │                   │           └─────────────────────┘
        ▼                   ▼
┌───────────────┐  ┌─────────────────────────┐   ┌──────────────────┐
│ MusicDatabase │  │PlaybackService           │   │MusicWidgetProvider│
│ ArtworkStore  │  │MediaLibrarySession/      │◄──│MediaController    │
└───────────────┘  │ExoPlayer + Auto browse   │   └──────────────────┘
                   └─────────────────────────┘
```

## 2. 分层职责

| 层 | 文件 | 职责 |
| --- | --- | --- |
| 入口 | `MainActivity`, `ui/MusicRoot.kt` | 单 Activity、主题决定、ViewModel 注入 |
| 导航/浮层 | `ui/MusicApp.kt` | 四个一级 Tab、详情浮层、播放器/歌词浮层、权限 launcher、全局 Snackbar |
| UI 状态 | `ui/MusicViewModel.kt` | 合并资料库/播放/设置/扫描状态；触发导入、匹配、歌词、播放列表操作 |
| 屏幕 | `ui/screens/*` | 首页、资料库、搜索、设置、播放器、歌词、专辑/艺人/播放列表详情 |
| 组件 | `ui/components/*` | 玻璃容器、Tab、迷你播放器、歌曲行、队列/匹配/编辑等 Sheet 与 Dialog |
| 数据仓库 | `data/LibraryRepository.kt` | 扫描、文件导入、SQLite CRUD、播放列表、元数据落库、标签写回、重复合并、状态 Flow |
| 持久化 | `data/db/MusicDatabase.kt` | 曲目、播放列表、播放列表曲目、扫描来源、匹配历史、标签写回历史 SQLite schema |
| 封面 | `data/artwork/ArtworkStore.kt` | MediaStore/内嵌封面提取、用户封面导入、云端封面下载与缓存 |
| 匹配 | `data/metadata/MetadataMatcher.kt` | iTunes 主检索 + MusicBrainz 降级、元数据归一化、相似度与置信度 |
| 歌词 | `data/lyrics/LyricsProvider.kt`, `LrcParser.kt`, `EmbeddedLyricsReader.kt`, `EmbeddedLyricsParser.kt` | LRCLIB 查询、LRC 解析与时间轴、内嵌歌词按需解析 |
| 重复整理 | `data/library/DuplicateDetector.kt` | 本机歌名/歌手/时长指纹与重复分组 |
| 设置 | `data/settings/SettingsRepository.kt` | SharedPreferences 持久化（含引导状态、无缝/淡入淡出） |
| 播放服务 | `playback/PlaybackService.kt` | ExoPlayer、MediaLibrarySession、前台媒体通知、最小 Auto 浏览树 |
| 播放桥接 | `playback/PlaybackConnection.kt` | MediaController 连接、播放控制、队列状态、进度 Flow、增益淡入淡出 |
| 小组件 | `widget/` | AppWidgetProvider、RemoteViews 状态与 MediaController 控制 |

### 视觉与交互约定（0.2.0）

- 所有圆角矩形统一使用 `ui/theme/Theme.kt` 中的 `MusicCornerRadius = 16.dp`；`MusicShapes` 同步映射到 Material3 组件，圆形按钮与胶囊形控件仍使用 `CircleShape`。
- 液态玻璃使用 Haze：全局 `hazeState` 负责悬浮 Tab 栏与迷你播放器；播放器、歌词页、资料库详情页各自维护局部 `HazeState`，以背景/滚动内容为 source，顶部与底部浮层为 effect，避免 effect 嵌套在 source 内。
- `ui/components/VerticalScrollBar.kt` 根据 `LazyListState.layoutInfo` 估算滑块位置与高度，只在 `isScrollInProgress` 时显示，停止滚动 750ms 后淡出。

## 3. 状态与数据流

### 资料库

`LibraryRepository` 持有两个 `StateFlow`：

- `tracks: StateFlow<List<Track>>`
- `savedPlaylists: StateFlow<List<SavedPlaylist>>`

数据库变化后统一 `reloadInternal()`，UI 状态自动刷新。`MusicViewModel` 在此之上派生：

- 专辑聚合：按 `(displayAlbum, albumArtist或artist)` 分组
- 艺人聚合：按 `displayArtist` 分组
- 系统播放列表：收藏、最近播放、最常播放
- 最近添加专辑、最近播放、常听歌曲

### 播放

- `PlaybackService` 创建 `ExoPlayer` 和 `MediaLibrarySession`。`MediaLibrarySession` 继承 MediaSession 能力，由 Media3 管理媒体通知、锁屏与系统媒体会话，并额外暴露本地 SQLite 资料库的浏览树供 Android Auto / Automotive 使用。
- 服务创建时读取 `gaplessPlayback`：开启时 `setPauseAtEndOfMediaItems(false)`，由 ExoPlayer 在支持的文件上执行无缝播放。
- `PlaybackConnection` 使用 `MediaController` 连接服务，将 `Player.Listener` 与 500ms 进度轮询转换成 `PlaybackSnapshot`。
- 交叉淡入淡出由 `PlaybackConnection` 在接近曲尾/曲首时对同一个 Player 做增益渐变；这是单播放器安全等价方案，不创建第二套播放器。
- `MusicViewModel` 将 `PlaybackSnapshot` 中的 `mediaId` 映射回 SQLite 曲目，形成 `MusicUiState.currentTrack` / `queue`。
- 播放队列 ID、当前位置和进度写入 `playback_state` SharedPreferences；应用重启后恢复为暂停状态。
- `MusicViewModel` 同时把当前曲目/播放状态写入小组件使用的键，并调用 `MusicWidgetUpdater` 刷新已放置的 RemoteViews。
- 每首歌曲的播放次数与最近播放时间在开始播放时写入 SQLite。
- 睡眠定时器由 ViewModel 持有协程计时，结束后调用 `MediaController.pause()` 并清理状态。

**事实来源**：真实播放状态以 Media3 `Player` 为准；`MusicViewModel` 不再维护模拟 ticker。

### 引导、权限与扫描

- 首次启动由 `OnboardingScreen` 展示三页引导，`onboardingCompleted` 持久化在设置中；引导页只提供“扫描设备音乐 / 选择文件夹导入 / 暂不导入”，不自行申请权限。
- `MusicApp` 使用 Activity Result API 请求音频权限、导入文件/文件夹、选择封面与 `.lrc`、通知权限、标签写入授权。
- 曲目携带 `folder_key` / `folder_name`。设置页的“选择音频文件夹”保存被忽略的文件夹 key；`MusicViewModel` 在派生 UI 状态时过滤这些文件夹，扫描仍会更新文件，重新勾选即可恢复显示。
- 设置页采用两级菜单：根页只展示六个分类入口，`SettingsScreen` 用 `rememberSaveable` 保存当前二级分类；系统返回、返回箭头和再次点按“设置”Tab 都会回到根页。
- `applicationId` 为 `com.Scorpio.music`，Kotlin/Manifest 组件命名空间仍为 `com.yinyue.music`；两者解耦，组件仍由相对类名正确解析。
- Android 13+ 使用 `READ_MEDIA_AUDIO`，之前版本使用 `READ_EXTERNAL_STORAGE`。
- 音频权限被永久拒绝时展示跳转系统设置的说明；应用回到前台时重新检查权限并触发首次扫描。
- 应用重新进入时只加载已持久化的资料库，不自动扫描；扫描只由用户明确操作（首次引导、扫描按钮、文件夹导入）触发。
- `MusicViewModel.isAppReady` 在资料库加载完成、并等待媒体会话就绪（最多 1.5 秒）后置为 true；`MusicApp` 在此之前显示纯色遮罩，避免首屏内容闪烁。
- 横屏播放器改用左右响应式布局：封面在左，标题、歌词、进度、控制和底部操作在右，全部保持正向显示；顶部返回栏保持正常方向。
- 扫描结束调用 `reconcileFileAvailability()`：MediaStore URI 与当前媒体库集合比对，SAF URI 用 DocumentFile 校验，失效歌曲标记为 `Missing`。
- 扫描在线程池执行；导入通过 SAF 持久化 URI 授权，不复制原始音频。

### 元数据匹配与撤销

1. 用户从歌曲操作或设置页发起单首/批量匹配。
2. `MetadataMatcher` 先调用 iTunes Search API；若没有置信度 ≥ 75 的结果，再调用 MusicBrainz 作为降级 Provider。候选带 `source` 字段，候选卡片与字段对比页会显示来源与置信度。
3. 单首匹配展示候选与新旧字段对比，用户确认后：
   - 下载封面到 `files/artwork`
   - 可选地从 LRCLIB 获取歌词
   - `LibraryRepository.applyCloudMetadata` 在一个事务里写入 `match_history` 快照并更新曲目
4. 用户手动编辑的字段通过 `locked_fields` 锁定，云端结果不会覆盖。
5. 批量匹配只自动应用置信度 ≥ 92%、领先第二名 ≥ 8 且时长差 ≤ 5 秒的结果，最多 100 首；每首歌都保留独立快照，并带有同一个 `batch_id`。
6. 撤销从 `match_history` 取最新一条并恢复字段快照；重复撤销会继续回退到更早记录。撤销后把下一条快照写回 `match_snapshot`，因此歌曲操作中的撤销入口会保留到历史耗尽。批量匹配可按 `batch_id` 一次恢复整批。
7. `restoreOriginal` 使用导入时的 `original_snapshot`，并清空该曲目的匹配历史。

### 标签写回

- 只对 `content://media/...` URI 且 Android 11+ 的文件提供入口；UI 会先展示将修改的字段并请求系统 `MediaStore.createWriteRequest` 授权。
- `LibraryRepository.writeMediaStoreTags` 先读取并保存 `tag_write_history.before_json`，再更新 MediaStore 文本列。
- 写入后立即重新查询并逐字段校验；不一致时用 `before_json` 回滚并把状态标记为 `rolled_back`。
- 支持歌名、歌手、专辑、流派、年份、音轨号；不修改音频数据、文件名或内嵌封面。
- 最近一次成功写入可恢复；SAF 文件夹文件、Android 8–10 与不支持写入的格式保留应用内信息并给出说明。
- 所有解析与写入均在本机完成，不上传音频或标签。

### 歌词

- 歌词内容存于 `tracks.lyrics`，来源优先级为：用户导入/指定 > 云端缓存 > 同目录同名 `.lrc` > 内嵌歌词。
- 通过文件夹导入/复查时，自动查找同目录同名 `.lrc`，在歌曲尚无歌词或当前仅为内嵌歌词时写入。
- 打开歌词页且本地无歌词时，按需读取内嵌歌词：MP3 ID3 USLT/ULT、FLAC Vorbis Comment、M4A `©lyr`，Ogg/Opus 使用尽力扫描。读取上限 16MB，源文件只读。
- 播放器标题下方显示当前同步歌词单行；没有可同步歌词时不渲染该区域，由 `SpaceEvenly` 自动重排。
- 播放器支持右滑进入全屏歌词；横向/纵向手势统一做轴向判定，避免和进度条、下拉关闭冲突。
- 播放器歌词页使用 `LrcParser` 解析时间轴，按当前进度高亮并自动滚动。
- 点击歌词行调用 MediaController seek；支持保存每首歌的显示偏移。
- 云端匹配时可自动获取歌词；用户也能在歌词页手动获取或从本地文件导入。

### 重复歌曲识别与合并

- `DuplicateDetector` 只用本机数据：歌名与歌手的 NFKC/去标点归一化键，加上 2 秒时长容差。
- 合并前在 `DuplicateMergeSheet` 展示每个分组与建议保留项；用户逐组确认。
- `LibraryRepository.mergeDuplicates` 在事务中合并缺失字段、锁定字段、收藏、播放次数、最近播放、时间、封面、歌词与匹配快照，并把播放列表关系迁移到保留项，最后只删除重复的数据库记录。
- 不读取音频内容、不计算云端指纹、不删除设备音频文件。

### 小组件与 Android Auto

- `MusicWidgetUpdater` 将当前曲目、歌手与播放状态写入 `playback_state` SharedPreferences，并刷新所有 `MusicWidgetProvider` 实例。
- 小组件的上一首/播放暂停/下一首通过一次性的 `MediaController` 连接现有 `PlaybackService`，不创建第二套播放器。
- `PlaybackService` 现为 `MediaLibraryService`。`onGetLibraryRoot`/`onGetChildren`/`onGetItem` 从 SQLite 构建只读浏览树（根 → 全部歌曲 → 可播放曲目）。
- Manifest 声明 `android.media.browse.MediaBrowserService`、`MEDIA_PLAY_FROM_SEARCH` 与 `com.google.android.gms.car.application` 元数据。语音搜索当前返回空结果，Auto 集成未做实机验证。

## 4. 数据库

SQLite 表（`DATABASE_VERSION = 3`）：

- `tracks`：音频 URI、文件夹归属、标签、封面路径、收藏、播放统计、歌词、锁定字段、匹配快照
- `playlists`：自建播放列表，含自定义封面路径
- `playlist_tracks`：播放列表与歌曲多对多关系及排序位置
- `scan_sources`：已授权的 SAF 文件夹来源
- 数据库版本 4 新增 `folder_key` / `folder_name`；旧曲库在启动时根据 MediaStore 路径或 SAF 文档父目录回填。
- `match_history`：每次云端应用的字段快照、来源、批次 ID、时间；支持多级撤销
- `tag_write_history`：标签写回前的原值、字段、时间与状态（pending/verified/rolled_back/failed/undone）

关键规则：

- `tracks.uri` 唯一，重复扫描通过 URI 去重。
- 手动编辑字段加入 `locked_fields`，云端匹配跳过锁定字段。
- `original_snapshot` 用于恢复导入时原始标签；`match_snapshot` 保存下一次可撤销快照，完整历史在 `match_history`。
- 曲目查询同时统计 `match_history` 与成功 `tag_write_history` 数量，供歌曲操作显示可撤销入口。
- 删除资料库歌曲只删除数据库记录与播放列表关系，不删除设备文件；重复合并同样只动数据库。

## 5. 本地文件与隐私边界

- 不提供任何音频上传路径。
- 网络层只访问 iTunes Search API、MusicBrainz、Cover Art Archive、LRCLIB 和封面 CDN。
- 云端匹配关闭时不会发起元数据请求。
- 歌词与封面结果缓存到应用私有目录；内嵌歌词从本地文件只读解析。
- 标签写回只写用户逐次授权的 MediaStore 文本列，并在本机保存原值快照。
- 无账号、无广告 SDK、无云端资料库。

## 6. 当前约束与后续方向

### 已知约束

- 标签写回仅支持 MediaStore + Android 11+ 的文本标签，不支持 SAF、Android 8–10、内嵌封面或音频数据。
- 内嵌歌词为按需尽力解析；WAV/WMA/APE 无解析器，异常标签结构可能失败。
- 重复识别是歌名/歌手/时长启发式，不做音频内容哈希。
- 交叉淡入淡出是单播放器增益过渡，不是重叠双播放器 crossfade；无缝播放取决于解码器与文件元数据。
- 小组件与 Android Auto 已完成代码、Manifest 与构建验证，但未在真实 Launcher/车机/Android Auto 模拟器中验证；Auto 语音搜索返回空结果。
- 缺少完整设备矩阵上的扫描/播放/通知/蓝牙/标签写入人工验证。

### 推荐下一步

1. 在真机上验证引导与权限、MediaStore 扫描、SAF 导入、真实音频播放与通知。
2. 在 Android 11+ 真机验证 MediaStore 写回授权、校验与回滚路径。
3. 在真实 Launcher 验证小组件的尺寸、点击和进程重启恢复。
4. 在 Android Auto 模拟器/车机验证浏览树、播放与媒体语音入口。
5. 在真实曲库上抽样验证重复识别、内嵌歌词与 Provider 降级质量。
6. 细化设备兼容性、编码格式和后台播放测试矩阵。
