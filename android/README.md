# MyPlayerGO Android

原生 Android 移植分支，延续桌面版与 iOS 的 Go 业务核心，而不是 WebView 套壳。Android 8.0+ / arm64-v8a。

## 架构
- Jetpack Compose / Material 3：主页、续播、片库、片源、IPTV、个人中心，媒体选择使用 Android SAF。
- Kotlin 播放宿主：SurfaceView + libmpv，拖动进度、音量、亮度、双击跳转、倍率、音轨、字幕、画中画。
- JNI UTF-8 JSON 桥接 Go Android 共享库，使用原项目 store / service / VFS。NAS 读取通过仅绑定 127.0.0.1 的随机令牌 Range 网关。
- 已接入共享核心的片库扫描、元数据、网络源测试、下载、IPTV、账户同步、票夹、弹幕和蓝光直接标题解析。设备能力与服务器兼容性需要实际媒体/服务验证。
- 诊断片为 FFmpeg testsrc2 生成的原创静音视频，不含商用电影或音乐素材。

## 能力边界

| 能力 | Android 状态 |
|---|---|
| Compose 原生、Go 核心、arm64 JNI | 已构建；模拟器启动验证通过 |
| 文件、网络地址、轨道、播放手势 | 原生实现；本地诊断片和 M3U 网络播放实测通过 |
| SMB/WebDAV/NFS/SFTP/FTP、Jellyfin/Emby/Plex/飞牛 | 复用原项目协议服务，未覆盖所有真实服务器 |
| 下载、云账户、IPTV、票夹、弹幕 | 真实 Go API 接入；非所有边界已完成实测 |
| 蓝光 ISO/BDMV 直接播放及 MPLS 标题 | 复用原项目解析；具体影片需验证 |
| HDR 解码、色调映射 | 映射选项、当前输入曲线与设备 HDR 类型可见；不保证 HDR 输出 |
| Dolby Vision Profile 7 FEL 双层全量合成 / BD-J 完整交互菜单 | **未实现/验证**。当前固定 Android mpv-android 引擎不等同于桌面特制 libmpv，需专项原生编译、硬件与测试盘验收。 |

## 构建

需要 Go 1.27.4、JDK 21、Android SDK 36、NDK 28.2.13676358、GitHub CLI、unzip。Mac 或 Linux 主机。

```sh
cd android
./scripts/prepare-mpv.sh
./scripts/build-core.sh
./gradlew :app:assembleDebug
```

生成 `app/build/outputs/apk/debug/app-debug.apk`。发布签名通过环境变量 `ANDROID_KEYSTORE_PATH`、`ANDROID_KEYSTORE_PASSWORD`、`ANDROID_KEY_ALIAS`、`ANDROID_KEY_PASSWORD` 传入，不提交密钥。

## 依赖、源码与许可

项目沿用上游 GPL-3.0。Android 原生库来自 [mpv-android 2026-09-17 的官方 arm64 APK](https://github.com/mpv-android/mpv-android/releases/tag/2026-09-17)，脚本固定 SHA-256；不将预编译 .so 纳入 Git。其 [对应源代码与构建脚本](https://github.com/mpv-android/mpv-android/tree/2026-09-17) 包括 MIT 的 MPVLib Kotlin/JNI 包装以及 mpv、FFmpeg 等依赖的构建定义。请参阅其 LICENSE、构建脚本及原项目 [THIRD_PARTY_NOTICES](../THIRD_PARTY_NOTICES.md)。证书包源自相同官方 APK。诊断片可自行重建：

```sh
ffmpeg -f lavfi -i 'testsrc2=size=640x360:rate=30' -t 18 -an -c:v libx264 -pix_fmt yuv420p -crf 28 -movflags +faststart app/src/main/assets/diagnostic.mp4
```

[本次实际验证记录与截图](docs/VERIFICATION.md)

## 验收
1. 首次启动打开首页，确认核心初始化无错误；五个导航页可访问。
2. 播放诊断片，验证画面、时长、继续暂停、跳转、返回，打开“设备播放能力”。
3. 用 Android 文档选择器打开合法视频，杀进程再启动、尝试续播，确认授权和记录保留。
4. 添加用户自己的媒体服务，测试连接、目录、扫描、播放、下载。
5. 添加合法自有 M3U，验证频道播放、字幕/音轨选择、云账户按需配置。
6. HDR/FEL/蓝光需要实物手机、合法测试素材及设备输出测量，不以界面标签代替验收。
