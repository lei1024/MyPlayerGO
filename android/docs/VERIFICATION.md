# Android 验证记录

## 0.2.0 网盘插件
- Android 36 ARM64 独立模拟器成功启动 APK 内未修改的官方 OpenList Android ARM64 v4.2.10 进程，原生驱动目录 API 实际返回 49 个可配置驱动。见 [网盘目录截图](screenshots/drives.png)。
- 仅绑定 127.0.0.1 随机端口，随机管理员密码，关闭其他服务，数据保存应用私有目录。
- 使用自建临时 WebDAV 合成媒体环境，通过原生 UI 登录、验证根目录、添加网盘、浏览 /Movies；服务端收到 PROPFIND。见 [网盘目录截图](screenshots/drive-folder.png)。
- 打开合成视频 QA-Cinema.mp4，服务端收到 Range GET，libmpv 实际播放画面和 18 秒时长；见 [实播截图](screenshots/drive-playback.png)。
- 首次合成测试凭据错误导致 401，修复验证逻辑为在保存片源前先验证根目录可读；重新录入正确凭据后成功。
- Go 回归：`go test ./internal/drives ./internal/service ./internal/vfs` 全部通过。
- 115、阿里、天翼等原版扫码接口及夸克/UC 登录页、百度 Token 表单已接入，未使用真实网盘账户完成扫描和授权。49 个驱动表示引擎提供的实际目录而非全部实机认证通过。不含任何实际账户、Cookie、Token、非测试影视内容。

## 0.1.0 验证记录

## 已通过
- Android arm64 Go 核心 JNI 交叉编译、Compose Debug/Release 编译。
- Android 36 ARM64 模拟器启动：Go 初始化成功，五个导航项可见。
- 本地静音合成测试片：libmpv 播放出真实 640×360 帧，UI 时间轴显示 18 秒时长；见 [截图](screenshots/playback.png)。
- IPTV：通过本机临时 HTTP 服务添加 M3U，Go 核心加载 1 个频道；点击频道后服务器收到 MP4 HTTP 200，Android 显示实际视频与 00:03 / 00:18；见 [截图](screenshots/iptv.png)。
- 正式签名 APK：系统 SAF 选择 Downloads 中合成视频，快速拖动到约 10 秒，退后台、强制结束进程、重启保留 00:10，点击后实际播放到 00:13 / 00:18（[截图](screenshots/resume.png)）。
- 上游 Go 回归：`go test ./internal/vfs ./internal/store ./internal/iptv ./internal/mpv ./internal/service` 五个包通过。
- Android 模拟器的硬件解码首次遇到宿主 GPU/解码器异常，模拟器默认软件解码；真实 Android 设备默认自动安全硬解。

## 尚待验证
- 不同 Android 实机、解码器、音视频格式、SAF 云文档、长时间播放、更多边界条件下的快速拖动及后台续播。
- 实际 NAS/媒体服务的兼容性、下载恢复、云同步冲突、ASS/PGS 与音轨、弹幕匹配。
- 原生 HDR 输出、Dolby Vision P7 FEL 增强层、HDMV/BD-J 完整菜单。当前不能称作支持 FEL 或完整菜单；需要定制 native engine 与实物设备、合法测试盘。
