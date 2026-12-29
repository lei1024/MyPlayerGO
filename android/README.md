# MyPlayerGO Android

原生 Android 移植分支，延续桌面版与 iOS 的 Go 业务核心，而不是 WebView 套壳。Android 8.0+ / arm64-v8a。

## 架构
- Jetpack Compose / Material 3：主页、续播、片库、片源、IPTV、个人中心，媒体选择使用 Android SAF。
- Kotlin 播放宿主：SurfaceView + libmpv，拖动进度、音量、亮度、双击跳转、倍率、音轨、字幕、画中画。
- JNI UTF-8 JSON 桥接 Go Android 共享库，使用原项目 store / service / VFS。NAS 读取通过仅绑定 127.0.0.1 的随机令牌 Range 网关。
- 已接入共享核心的片库扫描、元数据、网络源测试、下载、IPTV、账户同步、票夹、弹幕和蓝光直接标题解析。设备能力与服务器兼容性需要实际媒体/服务验证。
- 诊断片为 FFmpeg testsrc2 生成的原创静音视频，不含商用电影或音乐素材。

## 0.3.0：实际夸克登录修复、同源原生体验

- 实际复现 0.2 移动 UA 访问夸克官网被跳转至推广页并阻断的问题。0.3 默认使用标准浏览器桌面站点模式，官网本身的二维码、手机号码和短信验证码登录表单在 Android 模拟器均实际打开。
- 页面可放大、重试、切换站点、打开官方外部浏览器或手动填写 Cookie。仅允许服务商 HTTPS 自有域名，证书错误停止连接，不代替服务商身份校验或获取短信。
- 继承原版 Go 驱动授权流和 URL/Cookie 契约，原生 Compose 设计采用石墨浅/深主题、细线卡片、海报墙和胶囊导航。原始 Go 服务、VFS、状态存储、播放器和网盘引擎保持同源。详见 [架构说明](docs/ARCHITECTURE.md)。
- 真实夸克账户尚未完成授权与文件播放；用户需本人登录。正式 APK 延续 0.2 的发布签名。

## 0.2.0：手机直连网盘

从首页「连接我的网盘」、片源「添加网盘 · 插件」或者「我的 → 网盘插件」进入。应用内置与桌面网盘插件同版本的官方 OpenList Android ARM64 4.2.10 独立进程，不需要 VPS、电脑或 Jellyfin 等私有影视站。

- 网盘目录来自本机 OpenList 实际驱动 API（本次测试返回 49 个可配置驱动），不是硬编码的假入口。
- 115 / 阿里云盘 / 天翼：对接桌面原有扫码流程；在单手机场景也可选驱动凭据表单。
- 夸克 / UC：打开服务商 HTTPS 登录页面，用户完成授权后主动确认；若服务商不允许嵌入网页登录，可手动填写有效 Cookie。
- 百度网盘等 OAuth 驱动：在 OpenList 官方授权页面获取 Refresh Token；阿里扫码也使用 OpenList 授权服务 api.oplist.org。
- 123 云盘、其他 OpenList 驱动及 WebDAV 网盘：使用驱动实际返回的表单。
- 授权成功后先验证根目录可读，再保存片源。浏览目录后可播放、下载或「加入片库」。提供重新授权和移除连接，移除连接不删除网盘文件。
- OpenList 仅监听 127.0.0.1 随机端口，使用随机管理员密码，关闭对外服务；网盘凭据留在 Android 应用私有数据目录，不进入账号同步。OpenList 不应被暴露给外部网络。
- 像桌面版一样需要服务商有效授权、遵守服务商规则；不意味着所有驱动均已在真实商用网盘完成授权或兼容所有设备、会员方案、播放速度。官方 OpenList Android 发布包内二进制当前 4KiB ELF 对齐；16KiB 页面设备的兼容运行尚未验证。如果某些设备不能启动，仍可使用独立 WebDAV 网盘片源。
- 此版本签名 APK 约 88 MiB，增加体积主要来自 OpenList 完整引擎。已安装 0.1.0 的用户可使用相同签名覆盖升级。

## 能力边界

| 能力 | Android 状态 |
|---|---|
| Compose 原生、Go 核心、arm64 JNI | 已构建；模拟器启动验证通过 |
| 文件、网络地址、轨道、播放手势 | 原生实现；本地诊断片和 M3U 网络播放实测通过 |
| SMB/WebDAV/NFS/SFTP/FTP、Jellyfin/Emby/Plex/飞牛 | 复用原项目协议服务，未覆盖所有真实服务器 |
| 本机 OpenList 网盘插件 | 官方 Android 4.2.10；原生 49 驱动目录、授权表单、扫码 / 授权页，真实服务商账户须自行授权验证 |
| 下载、云账户、IPTV、票夹、弹幕 | 真实 Go API 接入；非所有边界已完成实测 |
| 蓝光 ISO/BDMV 直接播放及 MPLS 标题 | 复用原项目解析；具体影片需验证 |
| HDR 解码、色调映射 | 映射选项、当前输入曲线与设备 HDR 类型可见；不保证 HDR 输出 |
| Dolby Vision Profile 7 FEL 双层全量合成 / BD-J 完整交互菜单 | **未实现/验证**。当前固定 Android mpv-android 引擎不等同于桌面特制 libmpv，需专项原生编译、硬件与测试盘验收。 |

## 构建

需要 Go 1.27.4、JDK 21、Android SDK 36、NDK 28.2.13676358、GitHub CLI、unzip。Mac 或 Linux 主机。

```sh
cd android
./scripts/prepare-mpv.sh
./scripts/prepare-openlist.sh
./scripts/build-core.sh
./gradlew :app:assembleDebug
```

生成 `app/build/outputs/apk/debug/app-debug.apk`。发布签名通过环境变量 `ANDROID_KEYSTORE_PATH`、`ANDROID_KEYSTORE_PASSWORD`、`ANDROID_KEY_ALIAS`、`ANDROID_KEY_PASSWORD` 传入，不提交密钥。

## 依赖、源码与许可

项目沿用上游 GPL-3.0。网盘功能运行未修改的 OpenList 独立程序（AGPL-3.0），包内附带原版许可证。对应源代码及原始构建定义：[OpenList v4.2.10](https://github.com/OpenListTeam/OpenList/tree/v4.2.10) · [对应官方 Android ARM64 发布包](https://github.com/OpenListTeam/OpenList/releases/tag/v4.2.10)。构建脚本 `prepare-openlist.sh` 固定发布包 SHA-256，重命名为 libopenlist.so 使 Android 将可执行程序安装到只读原生库目录；不下载或执行未知来源插件。Android 原生库来自 [mpv-android 2026-09-17 的官方 arm64 APK](https://github.com/mpv-android/mpv-android/releases/tag/2026-09-17)，脚本固定 SHA-256；不将预编译 .so 纳入 Git。其 [对应源代码与构建脚本](https://github.com/mpv-android/mpv-android/tree/2026-09-17) 包括 MIT 的 MPVLib Kotlin/JNI 包装以及 mpv、FFmpeg 等依赖的构建定义。请参阅其 LICENSE、构建脚本及原项目 [THIRD_PARTY_NOTICES](../THIRD_PARTY_NOTICES.md)。证书包源自相同官方 APK。诊断片可自行重建：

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

7. 网盘插件：开启后显示真实驱动目录；选择自有服务商授权。在合法测试网盘上浏览、播放、加入片库、下载、重授权。不要将授权令牌或真实账户数据纳入截图或提交。
