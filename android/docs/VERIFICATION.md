# Android 0.3.0 实际验证记录

- **问题复现**：0.2 在 ARM64 Android 36 模拟器中使用手机 UA 访问夸克官方 pan.quark.cn，跳转到 h5.sm.cn 推广页，被主框架域名策略阻止；公开页面 GET 对比显示桌面 UA 留在原官方域名。
- **同签名覆盖升级**：最终 0.3 在已安装 0.2 的隔离模拟器覆盖更新成功，versionCode 300；原片源和播放历史保留。
- **实际夸克页面**：最终 APK 从应用内打开官方桌面站点，显示扫码和手机登录选项；点击手机登录，呈现空白手机号、短信验证码、获取验证码和登录控件。没有输入号码、请求 SMS、扫码或使用真实账号。公开截图无账户数据且无二维码。
- **网盘实播**：同一最终签名 APK 使用已有合成 WebDAV 挂载浏览 /Movies，打开 QA-Cinema.mp4；服务端收到 PROPFIND / Range GET，Android libmpv 显示 640×360 及 00:04 / 00:18。浅色和深色主题可实际切换。
- **回归**：Android JUnit 3 项授权策略测试通过；Go drives/service/VFS 三包通过。原 Go drives.Kind 授权 mode、URL 和 Cookie 契约由 Android 直接消费，真实目录为 OpenList 4.2.10 提供的 49 个驱动。
- 真实账户 OTP、网盘媒体库和物理设备兼容性仍须本人授权/实机验证。

## 最终版本实际界面

<p>
  <img src="screenshots/v3-home.png" width="225" alt="浅色首页"/>
  <img src="screenshots/v3-dark.png" width="225" alt="深色首页"/>
  <img src="screenshots/v3-drives.png" width="225" alt="真实网盘驱动目录"/>
  <img src="screenshots/v3-quark-phone.png" width="225" alt="夸克官方手机号登录空白表单"/>
</p>

[片源目录](screenshots/v3-folder.png) | [合成视频实际播放](screenshots/v3-playback.png) | [同源架构说明](ARCHITECTURE.md)

## 夸克登录步骤
1. 首页 → 连接我的网盘 → 夸克网盘 → 桌面网页登录。
2. 点官网「手机登录」，可点放大按钮或双指放大输入手机号及服务商发来的验证码，也可使用官网扫码方式。
3. 在官网完成本人登录后，点应用底部「登录完成，连接网盘」，应用验证实际根目录后保存片源。
4. 加载异常时重试桌面站点、打开官方外部浏览器或手动 Cookie。外部浏览器不会自动回传 Cookie，证书错误不绕过。

---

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
