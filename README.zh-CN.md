# Swan

[English](README.md) | **简体中文**

Swan 是一款好看、注重隐私的 **Android 本地音乐播放器**，使用 Kotlin、Jetpack Compose 与 Media3 开发。

> 状态：早期开发中。

## 特色

- **一流的中文体验**：拼音排序且与英文统一按字母混排（「阿杜」紧挨着「Adele」）；快速滚动条拖动时显示拼音首字母气泡，右侧常驻 A–Z 索引；支持拼音全拼 / 首字母搜索（`zjl` → 周杰伦）。排序策略可插拔，方便扩展更多语言。
- **多歌手**：支持多值标签、可配置分隔符、自动识别 `feat.`。
- **歌词**：同步歌词、逐字歌词、双语歌词，桌面悬浮歌词。
- **统计**：播放历史、统计仪表盘、热力图、年度回顾。
- **音频可视化**：频谱、环形、波形等，直接基于解码后的音频数据，无需麦克风权限。
- **默认离线**：无广告、无追踪、不依赖 Google Play 服务，兼容 F-Droid。

## 构建

需要 JDK 17+ 与 Android SDK（compileSdk 37）。

```bash
./gradlew :app:assembleDebug
./gradlew test
```

## 许可证

[MIT](LICENSE)
