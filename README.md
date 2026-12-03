# YUMI MUSIC · Android

多平台官方音源车机音乐播放器，原生 Java，适配 Android 4.2+ 老车机与 7.0+ 手机。

![YUMI MUSIC Android 预览](docs/preview-android.png)

> 预览图为按 v1.0.0 实际布局绘制的界面示意，实机效果以 APK 为准。

## 下载

- **APK**：见 [Releases](https://github.com/z915088581/yumi-music-android/releases) 的 `YUMI-MUSIC-1.0.0.apk`
- 包名 `yumi.music`，`versionName 1.0.0`，`minSdk 17` / `targetSdk 24`
- 约 28 MB，横屏车机布局，同时适配手机竖屏

## 这一版做了什么

- **彻底剥离 SPlayer 中转与 UnblockNeteaseMusic 解灰**，不再请求任何第三方灰色线路
- 搜索、取流、歌词全部走五家平台官方公开接口
- 保留「自填接口」入口，可接自己的聚合网关
- 保留原 YUMI 车机交互、皮肤、收藏、歌单、最近播放与播放状态

## 五个官方音源

| 音源 | 搜索 | 播放 | 歌词 | 说明 |
| --- | --- | --- | --- | --- |
| 网易云音乐 | ✅ | ✅ | ✅ | 官方 `cloudsearch` / `player/url` / `lyric` |
| 酷狗音乐 | ✅ | ✅ | ✅ | `song_search_v2` + 移动端 `getSongInfo` + `krcs` 歌词 |
| 酷我音乐 | ✅ | ✅ | ⚠️ | 老版公开搜索 + `anti.s`；歌词接口不稳定时显示“暂无歌词” |
| QQ 音乐 | ✅ | ✅ | ✅ | `search_for_qq_cp` + `musicu.fcg` vkey + `fcg_query_lyric` |
| 汽水音乐 | ⚠️ | ⚠️ | ✅ | 官方无公开搜索：粘贴分享链接 / `track_id` 解析；播放为官方试听流（约 60 秒） |

> VIP / 付费曲目在原平台不可播放时，会按歌名 + 歌手匹配其他官方平台的免费版本；全部不可用则明确提示，不切灰色源。

## 构建

要求：

- JDK 11
- Android SDK Platform 24
- Build-Tools 28.0.3
- `ANDROID_HOME` / `ANDROID_SDK_ROOT` 指向 SDK

```bash
./gradlew :app:assembleRelease
```

产物在 `app/build/outputs/apk/release/app-release.apk`。

仓库默认使用 debug 签名，方便直接构建安装；正式发布请替换 `app/build.gradle` 里的 signingConfig 为自己的 keystore。

## 自填接口

主界面顶部「音源」按钮 → **自填接口**，填入自己的服务地址（例如 `http://192.168.1.20:36512`，末尾不要带 `/`）。

App 会优先走这个地址的 `/api/search`、`/api/play`、`/api/lyric`。协议见 [docs/API.md](docs/API.md)，任何实现这些 JSON 端点的服务都能直接接入。

## 代码结构

```
app/src/main/java/yumi/music/
  SourceHub.java     五源搜索/取流/歌词/跨源回退/汽水解析/自填接口
  Api.java           兼容旧调用层的门面，音乐逻辑全部委托 SourceHub
  Http.java          无第三方依赖的 HTTP/TLS 封装（兼容 4.2）
  MusicService.java  播放服务，按 Song.source 路由
  MainActivity.java  车机主界面、音源选择、自填接口弹窗
  model/Song.java    增加 source / sid 字段
  store/            收藏、歌单、最近播放、播放状态持久化 source/sid
```

## 免责声明

本项目仅用于个人学习与技术研究，音乐版权归各平台与版权方所有。请勿用于商业分发；请支持正版音乐。平台接口可能随策略调整，项目不保证长期可用。

## License

[MIT](LICENSE)
