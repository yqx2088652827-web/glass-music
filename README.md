# 音乐 · Android

> 参照 Apple Music 聆听体验的 Android 纯本地音乐播放器。音频始终留在设备上，云端只用于补全歌曲信息。
> 当前版本：**0.3.0（versionCode 9）**。本版完成悬浮底栏重构（3 Tab、纯玻璃配色、滚动收缩态、个人中心入口）、弹窗/按钮液态玻璃化、图标重绘，以及歌词与匹配元数据的繁→简转换。

## 下载

在 [Releases](https://github.com/yqx2088652827-web/glass-music/releases) 页面下载最新安装包：

- **`music-0.3.0-release.apk`**：正式签名包（包名 `com.Scorpio.music`，APK v2 签名，非 debuggable，推荐安装）。
- `music-0.3.0-debug.apk`：调试签名包，仅用于测试。

> 安装前需在系统设置中允许「安装未知来源应用」。应用无账号体系，音频完全留在本机。

产品需求见 [docs/PRD.md](docs/PRD.md)，架构说明见 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)。

## 已实现功能

### 本地资料库

- MediaStore 扫描设备音频，支持 Android 13+ `READ_MEDIA_AUDIO` 与旧版本存储权限；重新进入应用不会自动扫描
- 文件选择器多选导入音频
- SAF 文件夹导入与持久化授权，后续扫描会继续检查已保存文件夹
- 支持 MP3、M4A/AAC、FLAC、WAV、OGG/Opus 等系统可解码格式
- 提取歌曲标签、时长、专辑与内嵌封面
- SQLite 本地持久化，重启后保留资料库、收藏、播放列表与匹配信息
- 按歌曲、专辑、艺人、播放列表、流派浏览
- 专辑 / 艺人 / 播放列表详情页
- 歌曲按标题、歌手、专辑、添加时间、时长、播放次数排序
- 本地搜索：歌名、歌手、专辑、流派、文件名，支持中文拼音全拼与首字母
- 收藏、播放次数、最近播放、最近添加
- 扫描后核对文件可用性；不可用歌曲会标记并阻止误触播放
- 新建、重命名、删除播放列表；添加 / 移出歌曲；上移 / 下移排序
- 自定义播放列表封面、导出 M3U
- 歌曲多选：批量收藏、加入队列、加入播放列表、从资料库移除
- 系统智能列表：我喜欢的音乐、最近播放、最常播放
- 重复歌曲整理：按歌名、歌手和时长在本机识别；逐组复核后合并资料库记录
  - 合并会保留收藏、播放次数、最近播放、封面、歌词与播放列表归属
  - 只删除重复的数据库记录，绝不删除设备上的音频文件

### 播放

- Media3 ExoPlayer + MediaSessionService / MediaLibraryService，真实本地音频播放
- 后台播放、系统媒体通知、锁屏控制
- 通知中心展开控制包含随机、上一首、播放/暂停、下一首、循环五个按键
- 蓝牙 / 有线耳机媒体键、音频焦点与耳机拔出暂停
- 播放 / 暂停、上一首、下一首、进度拖动、随机、列表循环、单曲循环
- 左右滑动页面切换三个主 Tab（主页/资料库/搜索），Tab 栏选中状态同步；滚动时底栏在常态/收缩态之间切换
- 重新点击当前 Tab 回到该页顶部
- 播放队列查看、切换、移除；“下一首播放”和“加入队列”
- 播放队列、当前曲目和进度本机保存，重启后恢复为暂停状态
- 睡眠定时器（15/30/45/60 分钟）
- 无缝播放偏好（ExoPlayer 支持时相邻音轨无间隙；修改后在下次启动播放服务时生效）
- 交叉淡入淡出（0/3/6/12 秒，默认关闭）：使用单播放器安全增益淡出/淡入，不重叠双播放器
- 首次播放时请求通知权限

### 播放器界面

- Apple Music 风格全屏播放器、动态封面配色、下滑关闭
- 横屏播放器自适应为左右布局：封面在左，标题、歌词、进度、播放控制与底部操作在右，文字始终保持正向可读
- 液态玻璃悬浮 Tab 栏、迷你播放器、播放器顶部/底部浮层、歌词页与资料库详情页返回栏
- 全应用统一 16dp 圆角；悬浮 Tab 栏保持原有 32dp 胶囊圆角，圆形按钮与胶囊形控件保持圆形
- 资料库列表右侧隐藏式滚动条：仅在上下滑动时淡入，停止滚动后自动淡出
- 播放器标题下方显示当前同步歌词单行，无同步歌词时自动移除该区域
- 播放器右滑直接进入全屏歌词
- 沉浸歌词页：LRC 解析、逐行高亮、点击行跳转、偏移调整
- 歌词自动回退：无歌词时按需读取音频内嵌歌词（MP3 USLT、FLAC/Vorbis、M4A `©lyr`，Ogg/Opus 尽力扫描）
- 播放队列 Sheet 与系统音频输出说明
- 深色 / 浅色 / 跟随系统主题
- 播放器打开时状态栏图标自动反色

### 云端信息匹配

- 手动匹配歌曲信息，候选按置信度排序
- 匹配输入只包含歌名、歌手、专辑、时长，不上传音频
- 应用前显示旧值 → 新值确认，可逐字段勾选要写入的内容；候选与对比页显示来源与置信度
- Provider 降级：iTunes 无足够可信结果时回退到 MusicBrainz；封面由对应 Provider 提供
- 自动下载封面并缓存到本机
- 自动获取同步歌词（LRCLIB）
- 用户编辑字段会被锁定，云端匹配不会覆盖
- 多级撤销：每次应用都会保存快照，可连续回退多次；支持按批次撤销最近一次批量匹配
- 支持恢复音频标签原始快照
- 批量完善歌曲信息：只对缺失字段的歌曲检索，自动应用置信度 ≥ 92%、领先第二名 ≥ 8 且时长接近的结果，最多 100 首
- 手动导入本地 `.lrc` 歌词
- 通过文件夹导入时自动匹配同目录同名 `.lrc`
- 标签写回：对系统媒体库管理且用户逐次授权的文件，可写回歌名、歌手、专辑、流派、年份、音轨号
  - 写入前保存原标签快照，写入后校验，失败自动回滚；可恢复最近一次写回前的标签
  - 不支持 SAF 文件夹文件、Android 8–10、内嵌封面与音频数据修改
- 匹配服务：iTunes Search API（主）、MusicBrainz（降级）；歌词服务：LRCLIB

### 系统集成与引导

- 主屏幕小组件：显示当前歌曲/歌手、上一首、播放/暂停、下一首；控制复用同一个 Media3 会话
- Android Auto / Automotive 最小媒体集成：`MediaLibraryService` 提供本地资料库浏览树，已通过构建与 lint；未在车机或 Android Auto 模拟器中实机验证
- 首次启动三页引导：本地优先、云端只补信息、扫描/文件夹导入/暂不导入
- 音频与通知权限渐进请求；永久拒绝音频权限时提供跳转系统设置的入口；从系统设置返回后自动重新检查权限
- 云端匹配默认关闭，引导页可单独开启

### 设置与隐私

- 设置页采用两级菜单：首页仅列出「资料库与扫描 / 播放 / 歌曲信息匹配 / 外观与动效 / 存储 / 关于与隐私」，全部设置项进入对应二级页面
- 云端匹配总开关、仅 Wi-Fi、自动获取歌词
- 手动扫描、最短歌曲时长、是否包含短音频
- 扫描、文件导入、文件夹导入、整理重复歌曲
- “选择音频文件夹”：勾选部分或全部已扫描文件夹；未勾选的文件夹内所有音频从资料库、搜索、首页和队列中隐藏
- 启动时为旧曲库回填来源文件夹信息，不需要重新扫描
- 选择显示哪些已扫描文件夹；被隐藏文件夹内的音频不会出现在资料库、搜索、首页或播放队列中
- 已扫描歌曲会按来源文件夹归类，历史曲库启动时自动补全文件夹信息
- 无缝播放、交叉淡入淡出、睡眠定时器
- 主题模式、清除封面缓存、重建资料库索引
- 隐私与第三方服务说明

## 已知限制 / 后续迭代

以下限制是刻意保留的，或需要真实设备/服务授权才能继续验证：

- 标签写回仅覆盖系统媒体库（MediaStore）中、API 30+ 且用户逐次授权的文本标签；不支持 SAF 文件夹文件、Android 8–10、内嵌封面或音频数据。
- 内嵌歌词为按需、尽力读取；WAV/WMA/APE 未实现内嵌歌词解析，复杂或损坏的标签结构可能读取失败。
- 重复识别使用本机歌名/歌手/时长启发式，不计算音频内容哈希；极端情况下仍需用户人工复核。
- 交叉淡入淡出是单播放器的安全增益过渡，不是两首歌重叠播放的真正双播放器 crossfade。
- 无缝播放取决于解码器与文件是否带有 gapless 元数据。
- 桌面小组件已在代码与构建中接通，但尚未在真实 Launcher 上验证尺寸、点击与进程重启表现。
- Android Auto 仅实现最小浏览与播放集成，未在车机/Android Auto 模拟器中实机验证；语音搜索返回空结果。
- 未生成生产 keystore；交付物为 debug 签名测试包，不能用于发布。
- 完整的设备兼容性、音频格式、后台播放、蓝牙/耳机与实际扫描性能测试仍待执行。

## 快速开始

### 环境

- Android Studio（含 JBR 25）或 JDK 21+
- Android SDK Platform 37、Build Tools 37
- Gradle 9.6（仓库包含 Wrapper）

### 配置 SDK

项目根目录的 `local.properties` 需要指向本机 Android SDK（该文件已被 gitignore）：

```properties
sdk.dir=C\:/Users/<you>/AppData/Local/Android/Sdk
```

### 构建与安装

```bash
./gradlew :app:assembleDebug
./gradlew :app:installDebug
```

Debug / Release APK：

```text
app/build/outputs/apk/debug/app-debug.apk
app/build/outputs/apk/release/app-release.apk
dist/music-0.3.0-debug.apk
dist/music-0.3.0-release.apk
```

- Debug：`versionCode 9` / `versionName 0.3.0-debug`，包名 `com.Scorpio.music`，使用本机 debug 签名。
- Release：`versionCode 9` / `versionName 0.3.0`，包名 `com.Scorpio.music`，使用 `keystore/music-release.jks` 签名（v2 签名，非 debuggable）。

Release 签名配置从根目录 `keystore.properties` 读取，密钥文件与密码文件均已加入 `.gitignore`。**请务必备份 `keystore/music-release.jks` 与 `keystore.properties`**：丢失后将无法再用同一签名发布更新；不要公开分享这两个文件。

启动：

```bash
adb shell am start -n com.Scorpio.music/com.yinyue.music.MainActivity
```

## 技术栈

| 类别 | 选型 |
| --- | --- |
| 语言 / UI | Kotlin、Jetpack Compose、Material 3 |
| 构建 | Gradle 9.6、AGP 9.4、Compose Compiler 2.4.20 |
| 播放 | Media3 ExoPlayer / MediaSessionService / MediaController |
| 持久化 | SQLiteOpenHelper、SharedPreferences、文件缓存 |
| 图片 | Coil 3 |
| 玻璃效果 | Haze 1.7.3 |
| 网络 | `HttpURLConnection` + `org.json`（无额外网络框架） |
| 拼音 | TinyPinyin 2.0.3 |
| 最低 / 目标版本 | minSdk 26 / targetSdk 37 |

## 目录结构

```text
app/src/main/java/com/yinyue/music/
├── MainActivity.kt
├── MusicApplication.kt
├── core/util/                     # 时间格式化
├── data/
│   ├── LibraryRepository.kt       # 资料库、扫描、导入、播放列表、匹配、标签写回、合并
│   ├── artwork/ArtworkStore.kt    # 内嵌封面提取与云端封面缓存
│   ├── db/MusicDatabase.kt        # SQLite schema（含匹配历史、标签写回历史）
│   ├── library/DuplicateDetector.kt# 本机重复歌曲识别
│   ├── lyrics/                    # LRC 解析、LRCLIB、内嵌歌词读取
│   ├── metadata/MetadataMatcher.kt# iTunes + MusicBrainz 候选与置信度
│   └── settings/                  # 设置持久化
├── domain/model/                  # Track / Album / Artist / Playlist / RepeatMode
├── playback/
│   ├── PlaybackService.kt         # 前台媒体服务 / MediaLibrarySession（含 Auto 浏览树）
│   └── PlaybackConnection.kt      # MediaController、UI 播放状态、安全淡入淡出
├── widget/
│   ├── MusicWidgetProvider.kt     # 主屏幕小组件与媒体控制
│   └── MusicWidgetUpdater.kt      # 小组件状态刷新
└── ui/
    ├── MusicRoot.kt               # ViewModel、主题、入口
    ├── MusicApp.kt                # 导航、权限、浮层与全局交互
    ├── MusicViewModel.kt          # 业务状态编排
    ├── components/                # 玻璃、Tab、迷你播放器、歌曲行、Sheet、Dialog
    ├── navigation/                # 根 Tab、资料库分区、详情路由
    ├── screens/                   # 首页、资料库、搜索、设置、播放器、详情、歌词
    └── theme/
```

## 数据与隐私说明

- 不提供账号、云同步、社交、播客或在线流媒体。
- 音频文件和音频内容不会离开设备。
- 开启云端匹配后，仅发送歌名、歌手、专辑和时长；封面与歌词下载后缓存在本机。
- 第三方服务：iTunes Search API、MusicBrainz（降级）、Cover Art Archive（封面）、LRCLIB（歌词）。关闭云端匹配后不会发起元数据请求。
- 标签写回与内嵌歌词读取均在本机完成；写入前保存原标签快照，不修改音频数据。
- 启动图标由仓库根目录的 `图标.png` 重新生成：白色背景、黑色 ♫ 图形居中并缩放为 108dp 图层的 50%。

## 验证状态

在 `JAVA_HOME="$LOCALAPPDATA/Programs/Android Studio/jbr"` 下使用仓库 Gradle Wrapper 执行：

- `./gradlew :app:assembleDebug`：通过
- `./gradlew :app:assembleRelease`：通过
- `./gradlew :app:testDebugUnitTest`：通过（4 个测试类，12 个测试，0 失败）
- `./gradlew :app:lintDebug`：通过（0 error；仍有版本更新、硬编码文案等 warning）
- Debug APK：`dist/music-0.3.0-debug.apk`，`versionCode=9`，`versionName=0.3.0-debug`，包名 `com.Scorpio.music`，APK Signature Scheme v2 验证通过（Android Debug 证书）
- Release APK：`dist/music-0.3.0-release.apk`，`versionCode=9`，`versionName=0.3.0`，包名 `com.Scorpio.music`，APK Signature Scheme v2 验证通过（发布证书），非 debuggable
- 设备端扫描、实际音频播放、通知栏、网络匹配、歌词、小组件与 Android Auto 尚未在本轮进行人工功能测试。
