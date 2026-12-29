# 同源原生 Android 架构

MyPlayerGO 上游桌面版本与 iOS 版已经使用「同一 Go 业务核心，系统原生宿主与平台 UI」架构。Android 沿用它，不另建数据库格式、网盘协议、媒体扫描或下载服务，也不嵌入外部播放器网页。

| 层 | 桌面 | iOS | Android |
|---|---|---|---|
| 业务与文件访问 | `internal/service` / `internal/vfs` / `internal/store` | 同一份 Go 源码 | 同一份 Go 源码 |
| 播放状态与续播 | `internal/mpv` | 原 Go 控制器 + 原生播放器宿主 | 原 Go 控制器 + Android libmpv SurfaceView |
| 桥接 | `frontend/src/lib/bridge.ts` → Mygo RPC | `ios/backend` C archive + Swift 生成类型 | `android/backend` JNI → Kotlin |
| 表现 | React/Mygo 桌面界面 | `ios/App` SwiftUI | Jetpack Compose，原生布局与系统文件选择器 |
| 网盘扩展 | 原版 OpenList 独立进程 | 上游 iOS 未接入 | 同版官方 Android OpenList 独立进程，Go 管理器 |

原版驱动授权目录来自 `internal/drives/drives.go` 的 `Kind`：0.3 Android 返回 Go 原版定义的 flow、LoginURL、CookieURL、CookieName 和真实驱动字段，Kotlin 的 `DriveAuth` 只解析授权模式、展示页面并让用户选择登录方式。不会再单独定义一份容易漂移的夸克登录地址、Cookie 名等授权业务参数。

## 为何不直接套桌面 React 页面

桌面 `MainApp` 与 `PlayerApp` 是多个窗口、桌面键鼠以及桌面 mpv overlay 的设计。技术上可以把其 Vite 构建包安置在 Android 受控 WebView，通过本地 `window.mygo.call` 适配 JNI；但原样搬进手机不会获得原生播放、系统文档选择、画中画或手机触摸体验。上游自己的 SwiftUI 方案也将 UI 分平台。因此保留原生多端 UI、共享 Go 原始业务与授权契约，而不是声称同一份 React 视图已经适配 Android。

## 原生设计参考

遵循 MyPlayerGO 自带 [iOS DESIGN.md](../../ios/DESIGN.md) 的石墨色控制、真实海报和轻量动效；参考 Alma 官方 MIT 源码 [yetone/alma@2935d32](https://github.com/yetone/alma/tree/2935d32) 的 `android-native` 与共享设计 token；Android 使用原创 Compose 组件，浅/深主题、细线卡片、胶囊导航及网盘品牌图标。未复制 Alma 应用或账号数据。
