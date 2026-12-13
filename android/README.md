# Box Iris 1.1.2

面向 Android 10 及以上 ARM64 设备的独立应用，包名为 `dev.iris.box`。使用 Kotlin、Jetpack Compose Material 3 和内置 Mihomo v1.19.35。透明代理需要 Root 和系统内核支持。允许与 BoxProxy 同机安装，请勿同时开启两个透明代理。

## 安装与升级

1.1.2 针对 1.1.1 在部分安装器出现的 `Failed to extract native libraries, res=-18` 调整了打包方式。包名和发布签名沿用旧版。已有旧版时，先停止服务再覆盖安装，保留订阅和设置。首次启动内置代理需要额外约 65 MB 可用空间，用于在私有目录中准备 Mihomo 和控制器。仅打开界面不会写入这两个文件。

## 首次使用

1. 停止其他代理、VPN 及自动重启代理的模块。首次测试请保留原应用和原订阅备份。
2. 在「订阅」导入 HTTPS 链接或本地 Clash Meta YAML。应用仅支持含内联 `proxies` 的订阅，最大 8 MiB、4096 个节点。HTTPS 订阅使用 ClashMeta 请求头，不自动跟随重定向。
3. 在「节点」搜索并选择需要的节点，例如「台湾 09」。未启动时也可以选择。
4. 在「设置」选择 TProxy 或 TUN。默认启用 R2，默认关闭 TCP 对照。回到概览，点电源并确认 Root 授权。
5. 停止服务也需 Root。更新、卸载、清除数据或撤销 Root 前务必先停止。退出界面不会自动停止内核。若控制接口失联而仍有运行记录，可点停止以清理本应用的转发规则。

## 功能边界与隐私

- 订阅中的节点、相关 hosts 别名和 HTTPS 解析上游用于生成配置。不会执行订阅脚本，也不会继承订阅里的监听端口、远程规则和代理组。内置模式固定一个手动选择组，局域网直连，其余流量经节点转发。部分协议扩展、依赖外部证书的节点、纯远程提供商配置和通用 Base64 链接列表不在支持范围内。
- 订阅链接、凭证与配置保存在 Android 应用私有目录，关闭了系统备份。文件未单独加密，持有 Root 的进程仍可能读取。请只导入可信订阅。预览、示例和安装包不含个人订阅。
- 内置控制口 127.0.0.1:19090，安装后生成随机控制密钥。混合端口 17890，DNS 端口 1053，TProxy 端口 9898。混合端口允许本机访问。切换到外部控制接口时只管理已运行的本机 Mihomo。可在设置中恢复内置。
- 转发依赖设备的 iptables、ip、对应内核模块或 TUN 设备。切换订阅与模式前需停止内置服务。本版没有开机自启、守护重拉、应用白名单、原 BoxProxy 数据迁移或完整配置编辑器。
- R2 是本项目的预设名称。开启时按内核能力使用 TProxy 连接标记复用，对明确关闭 IPv6 的订阅优先使用 IPv4 节点地址，并在 TUN 下使用 mixed。关闭时 TUN 使用 gVisor。TProxy 不使用 TUN 栈。TCP 对照会拒绝代理范围内的 UDP 443，可能影响浏览器之外的应用。设置修改后重启服务才生效。

## 测速

空载测试走本机混合端口或 HTTP 端口，向 speed.cloudflare.com 发起 21 次空响应请求，排除首次预热。展示剩余 20 个样本的中位数与相邻延迟差绝对值的均值。机房信息取自响应头，最近 12 条结果存在设备本地。节点页单次测试使用 Mihomo delay 接口，两者统计口径不同。下载与上传按钮会打开机场实测网页，浏览器流量以系统实际转发路径为准。

比较 R2 或其他客户端时，固定手机、网络、节点、机房和测试参数，交替运行至少三轮。应用内代理端口测试不覆盖浏览器的透明转发路径，请同时记录网页的空载延迟、下载时延迟与吞吐量。云端验证仅覆盖构建、模拟界面、存储、配置和控制器单元测试，未对 Root 真机路由或实际节点速度作出验证。

## 从源码构建

已验证的工具链为 Linux x86_64、Python 3.11 以上、JDK 21、Android SDK Platform 36、Build Tools 36.0.0、NDK r29、rustup。Rust 版本及目标由 runtime/rust-toolchain.toml 固定。设置 ANDROID_HOME、ANDROID_NDK_HOME、JAVA_HOME 后运行以下命令。

```bash
python3 prepare.py
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

准备脚本检查上游发行包的 SHA-256，下载官方 Mihomo、测试用 SnakeYAML，编译 ARM64 Rust 控制器。运行时目录缺少组件会使打包失败。首次运行需要下载 Gradle、AndroidX、Kotlin、Rust 和 Robolectric 依赖。如需离线渲染测试，可将 ROBOLECTRIC_SDK_DIR 指向存有对应 Android 14 和 15 instrumented JAR 的目录。

若本机已安装 Linux Mihomo，可执行 `bash tests/check.sh`。也可传入私有 YAML 路径。脚本在权限受限的临时目录生成 TProxy 与 TUN 配置，执行 Mihomo -t 和 Rust 测试，结束后清理临时目录，不启动代理。

发布版开启 R8 和资源压缩。设置 IRIS_KEYSTORE 为自己的密钥库绝对路径，IRIS_PASSWORD_FILE 为只读密码文件路径，密钥别名为 iris，密钥和库共用密码。然后运行 `./gradlew :app:assembleRelease`。没有密钥时输出未签名发布包。交付 APK 使用本地测试签名，私钥未分发。用不同密钥自建后无法直接覆盖该包，请先备份订阅并停止服务。

将 Android SDK Build Tools 36.0.0 加入 PATH 后，在构建目录 android 下运行以下命令。检查项涵盖签名、清单、JNI 库压缩与对齐、ELF 段对齐及内置程序摘要。

```bash
python3 tests/check-apk.py app/build/outputs/apk/release/app-release.apk
```

## 维护入口

- IrisActivity.kt 管理导航、生命周期和授权确认。新增一级页面时添加 Page 条目及对应页面分支。
- Design.kt 统一配色、形状和常用组件。Chart.kt 共享流量和延迟图。各个 Screen.kt 独立负责页面与局部交互。
- IrisState.kt 定义状态和指标。IrisViewModel.kt 管理协程与操作，独立发布实时流量和测速数据。SnapshotReader.kt 将本地数据和控制接口结果转换成 UI 快照。
- RuntimeAssets.java 将独立程序从 assets 流式写入私有目录，校验 SHA-256 后原子替换。内容匹配时复用文件，停止服务时只需控制器。JNI 库由 Android 从 APK 直接加载。
- Engine.java 负责存储、网络和固定 Root 命令。Profiles.java 校验与转换订阅。runtime/src/main.rs 管理进程生命周期，runtime/src/rules 负责转发。
- app/src/test 下的 Robolectric 测试覆盖导航、主题、统计和订阅存储。tests/fixture.yaml 仅含示例域名及保留地址。

授权信息见 LICENSE、MATERIAL-LICENSE 和 NOTICE.md。
