<p align="center"><img src="docs/icon.svg" width="112" alt="天歌图标"></p>

<h1 align="center">天歌音乐播放器</h1>

<p align="center"><a href="README.md">English</a> | <b>简体中文</b></p>

<p align="center">一款 Android 本地音乐播放器：卡拉 OK 歌词、按设备记忆的均衡器、听歌统计，以及一流的中文体验。<br>
英文名 Swan。使用 Kotlin、Jetpack Compose 与 Media3 开发，支持 Android 10 及以上。</p>

<p align="center"><a href="../../releases/latest"><b>下载最新版 APK</b></a></p>

![天歌：拼音搜索、播放页、逐字歌词、可视化和统计](docs/screenshots/banner-zh.jpg)

## 特色

- **一流的中文体验**：拼音排序且与英文统一按字母混排（「阿杜」紧挨着「Adele」），快速滚动条带 A–Z 索引，
  支持拼音全拼 / 首字母搜索（`zjl` → 周杰伦）并高亮匹配到的字。
- **井井有条的曲库**：歌曲、专辑、歌手 / 专辑艺术家 / 作曲、流派、年份和文件夹树；多歌手标签；CUE 整轨拆成无缝衔接的单曲；
  文件移动或改名后收藏和播放次数都不丢；可以自己选收录哪些文件夹。
- **歌词**：LRC、逐字 LRC、TTML 和双语歌词，来自歌词文件或内嵌标签；滚动的卡拉 OK 歌词、偏移调整、逐句打点的歌词编辑器；
  桌面悬浮歌词、状态栏歌词、车机歌词；记得一句歌词就能找到歌。
- **声音**：无缝播放、交叉淡化、按输出设备记忆的 10 段均衡器、ReplayGain、变速变调、睡眠定时、A-B 循环；
  可在连上耳机时自动播放，来电或看完视频后接着放。
- **随心定制**：六款皮肤（也可以导入导出），五种播放页布局且按钮可以自己排，十二种可视化，真实波形进度条，配色跟随封面。左右滑动封面可切歌，横屏时歌词与封面并排显示。可从设置或播放页调整播放页外观。
- **歌单**：智能歌单、自动歌单、自定义封面、M3U 导入导出、多选操作。
- **统计**：听歌时长，最常听的歌曲 / 歌手 / 专辑，热力图，连续天数，也能查看以往的年度和月度回顾。
- **随处可用**：4×1 到 4×4 大封面的桌面小组件、Android Auto、蓝牙和锁屏控制、平板和折叠屏布局。
- **你的数据**：FLAC / MP3 标签编辑器；收藏、歌单、听歌记录和设置可以备份与恢复。

![桌面歌词和小组件、均衡器、皮肤、歌词设置](docs/screenshots/more-zh.jpg)

## 更多格式：解码扩展包

Android 系统本身不能解码 APE、WMA、WavPack、DSD（DSF / DFF）、TAK、TTA、Musepack 和 AIFF。可选的
**天歌解码扩展包**（`extension/decoder`，基于 LGPL 许可的 FFmpeg）补上了这些格式：和天歌一起安装后直接就能播放，
拖动、波形、均衡器和可视化都能用。详见 [extension/decoder](extension/decoder/README.md)。

## 权限

| 权限 | 用途 |
| --- | --- |
| 音乐和音频 | 读取音乐库 |
| 通知 | 播放控制和状态栏歌词 |
| 所有文件访问（可选） | 读取歌曲旁边的 `.lrc` 文件和系统没有收录的文件夹，修改标签时不用逐个确认 |
| 显示在其他应用上层（可选） | 桌面悬浮歌词 |
| 修改系统设置（可选） | 把歌曲设为来电铃声、通知提示音或闹钟铃声 |

## 构建

需要 JDK 17 及以上和 Android SDK（compileSdk 37）。

```bash
./gradlew :app:assembleDebug     # 调试版，包名 com.luchangcs.swan.debug，可与正式版并存
./gradlew test                   # 单元测试
./gradlew :app:assembleRelease   # 正式版
```

在仓库外找到 `keystore.properties` 时正式版会自动签名；发布新版本的步骤见 [docs/RELEASING.md](docs/RELEASING.md)。
应用图标由 `python tools/make_icon.py` 生成。

## 项目结构

各部分如何协作（曲库扫描、播放、导航、约定、常见改动该改哪里）见 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)，
每个模块都有一份列出主要文件的 `README.md`；皮肤格式见 [docs/skins.md](docs/skins.md)。

| 模块 | 用途 |
| --- | --- |
| `app` | 入口、导航、首次引导 |
| `core:model`、`core:i18n`、`core:metadata` | 领域模型；排序、拼音与搜索；标签、歌词、CUE 与 M3U（纯 Kotlin） |
| `core:database`、`core:data` | Room 数据库；仓库、曲库扫描、设置、备份 |
| `core:playback` | Media3 服务、音效、ReplayGain、交叉淡化、频谱分析、Android Auto |
| `core:designsystem` | 主题、共享的 Compose 组件、可视化、分享卡片 |
| `feature:*` | 首页、曲库、播放页、歌词、统计、设置、小组件 |
| `extension:api`、`extension:decoder` | 解码扩展包的接口与应用 |

## 许可证

[MIT](LICENSE) © 2026 Chang Lu
