<p align="center"><img src="docs/icon.svg" width="112" alt="Swan 图标"></p>

<h1 align="center">Swan</h1>

<p align="center"><a href="README.md">English</a> | <b>简体中文</b></p>

<p align="center">一款好看、注重隐私的 <b>Android 本地音乐播放器</b>，使用 Kotlin、Jetpack Compose 与 Media3 开发。<br>
无广告、无追踪、不联网、不依赖 Google Play 服务。</p>

![Swan 截图](docs/screenshots/banner-zh.jpg)

## 特色

**曲库**
- **一流的中文体验**：拼音排序且与英文统一按字母混排（「阿杜」紧挨着「Adele」）；快速滚动条拖动时显示拼音首字母气泡，右侧常驻 A–Z 索引；
  支持拼音全拼 / 首字母搜索（`zjl` → 周杰伦）。排序策略可插拔，方便扩展更多语言。
- **多歌手**：多值标签、可配置分隔符和例外（如 `AC/DC`）、从标题识别 `feat.`。
- 歌曲、专辑、歌手 / 专辑艺术家 / 作曲、流派、文件夹、年份；多碟专辑；增量扫描。
  文件移动或改名后，下次扫描会自动找回，收藏、播放次数和歌单都不丢。
- **CUE 整轨分割**：整轨专辑（FLAC / APE / WAV … + `.cue`，或内嵌的 `CUESHEET` 标签）拆成无缝衔接的单曲；
  支持 GBK / Big5 编码和 `FILE` 名不一致（`.wav` 对应 `.flac`）。外部 `.cue` 需要「所有文件访问」权限。
- 歌单（拖动排序、自定义封面：某首歌的封面或任意图片）、**智能歌单**（15 种条件）、自动歌单、
  **M3U 导入导出**（能识别 Windows 路径和 GBK 编码）；可把播放队列存为歌单。
- **多选**：歌曲列表、专辑和歌单里一次性播放、下一首播放、加入队列、加到歌单或从歌单移除；长按专辑 / 歌手 / 歌单有各自的菜单。
- **歌词搜索**：记得一句歌词就能找到歌（离线，基于你自己的歌词文件）。
- **标签编辑器**（FLAC / MP3）：保留不认识的标签，音频数据逐字节不变；保存中途被打断（存储满、拔卡）时保留完整副本，下次启动自动完成。
  歌曲菜单里可以直接删除文件。

**播放**
- 无缝播放、可选**交叉淡化**（等功率曲线，同一专辑保持无缝）、暂停 / 继续淡入淡出、跳过静音。
- 自研 DSP：**10 段均衡器按输出设备分别记忆**、ReplayGain（单曲 / 专辑 / 智能）与防削波、声道平衡、单声道、软限幅。
  所有手机效果一致，系统均衡器依然可以挂载。
- 倍速与变调、A-B 循环、睡眠定时（可淡出、可播完当前歌曲再停）、长音频记忆播放位置。
- Android Auto、蓝牙、通知栏与锁屏控制；可选**车机歌词**（通过蓝牙把当前歌词作为标题发送，车机屏幕上就能看到）；
  桌面小部件（2×1 到 4×4 大封面）和快速设置磁贴。

**歌词**
- 支持 LRC、增强 LRC（逐字）、TTML、双语歌词；来源包括 `.lrc` 文件、内嵌标签和自定义歌词文件夹。
- 滚动卡拉 OK 歌词、偏移调整、**逐句打点的歌词编辑器**。
- **桌面歌词**（悬浮、可锁定、逐字高亮、翻译）与**状态栏歌词**（Android 16 实时活动胶囊、魅族 Flyme、歌词模块广播）。

**外观**
- 三种风格（Expressive / Minimal / Vivid）、浅色 / 深色 / 纯黑，主题色可取自封面、壁纸或自选，可导入自己的字体，圆角可调。
- **皮肤**：六款内置外观，以及可分享的 `.swanskin` 文件（[格式说明](docs/skins.md)）；五款桌面图标。
- 五种播放页（长按按钮可选择显示哪些控件）、封面色流光背景、**真实波形进度条**以及另外五种进度条样式。
- **音频可视化**直接基于解码后的 PCM（无需麦克风权限）：环形频谱、倒影频谱、示波器、粒子、AGSL 星云着色器（Android 13+）、封面随节拍律动。
- 平板 / 横屏 / 折叠屏布局：侧边导航栏、左右两栏播放页。

**统计**
- 听歌时长、播放次数、连续天数、最常听的歌曲 / 歌手 / 专辑、热力图和听歌习惯洞察（「72% 的音乐是在深夜播放的」）。
- **年度 / 月度回顾**故事卡片，可分享总结图片；15 个成就。

**分享与数据**
- 分享封面 / 歌词 / 拍立得卡片（1080 px）或音频文件本身。
- 收藏、歌单、听歌记录、统计和设置一键备份为 zip 并可恢复；可清除听歌记录；崩溃日志只保存在本机。
- **扫描不会弄丢你的数据**：权限被收回、存储卡没插、文件夹改名都不会删掉收藏、歌单和统计；大量歌曲找不到时会先问你。

![统计](docs/screenshots/stats.jpg)

## 解码扩展包（APE、WMA、DSD …）

Android 系统本身不能解码 APE、WMA、WavPack、DSD（DSF / DFF）、TAK、TTA、Musepack、AIFF。可选的 **Swan 解码扩展包**
（`extension/decoder`，内含 LGPL 许可的 FFmpeg）补上了这些格式：和 Swan 一起安装后这些歌就能直接播放，拖动进度、波形、均衡器和可视化都正常。
不需要这些格式的人不用安装，Swan 本体保持小巧。详见 [extension/decoder/README.md](extension/decoder/README.md)。

## 权限

| 权限 | 用途 |
| --- | --- |
| 音乐和音频（`READ_MEDIA_AUDIO`） | 读取曲库 |
| 所有文件访问（可选） | 读取 MediaStore 不收录的 `.lrc` 文件和文件夹，编辑标签时无需逐个授权 |
| 通知 | 播放控制与状态栏歌词 |
| 悬浮窗（可选） | 桌面歌词 |

Swan 没有 `INTERNET` 权限。

## 构建

需要 JDK 17+ 与 Android SDK（compileSdk 37），最低支持 Android 10（minSdk 29）。

```bash
./gradlew :app:assembleDebug     # 调试版（包名 com.luchangcs.swan.debug，可与正式版共存）
./gradlew test                   # 单元测试
./gradlew :app:assembleRelease   # 发布版
```

未找到 `keystore.properties` 时发布版不签名（该文件从不放在仓库里）。查找顺序：`-Pswan.signing=<路径>`、
环境变量 `SWAN_SIGNING`、`~/.swan-keys/keystore.properties`。

```properties
storeFile=swan-release.jks   # 相对于该 properties 文件
storePassword=…
keyAlias=swan
keyPassword=…
```

App 图标由代码生成：`python tools/make_icon.py`（需要 Pillow）会重新生成矢量图标和 `docs/icon.svg`。

## 模块

| 模块 | 用途 |
| --- | --- |
| `app` | 入口、导航、首次引导 |
| `core:model` | 领域模型 |
| `core:i18n` | 多语言排序键、拼音、索引分组、搜索匹配（纯 Kotlin） |
| `core:metadata` | 标签读取（FLAC / MP3 / MP4 / Ogg / Opus / WAV / AIFF / APE）与写入（FLAC / MP3）、歌词与 M3U（纯 Kotlin） |
| `core:database` | Room 数据库 |
| `core:data` | 仓库、曲库扫描、设置、备份、波形 |
| `core:playback` | Media3 播放服务、DSP、ReplayGain、交叉淡化、频谱分析 |
| `core:designsystem` | 主题、通用 Compose 组件、可视化、分享卡片 |
| `feature:*` | 首页、曲库、播放页、歌词（桌面 / 状态栏）、统计、设置、小部件 |
| `extension:api` / `extension:decoder` | AIDL 接口与可选的解码扩展包 App（FFmpeg） |
| `build-logic` | Gradle 约定插件 |

## 许可证

[MIT](LICENSE) © 2026 Chang Lu
