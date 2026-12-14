# Box Iris 1.3.0

面向 Android 10 及以上 ARM64 设备的独立应用，包名为 `dev.iris.box`。使用 Kotlin、Jetpack Compose Material 3 和内置 Mihomo v1.19.35。透明代理需要 Root 和系统内核支持。允许与 BoxProxy 同机安装，请勿同时开启两个透明代理。

## 安装与升级

1.1.2 针对 1.1.1 在部分安装器出现的 `Failed to extract native libraries, res=-18` 调整了打包方式。包名和发布签名沿用旧版。已有旧版时，先停止服务再覆盖安装，保留订阅和设置。首次启动内置代理需要额外约 65 MB 可用空间，用于在私有目录中准备 Mihomo 和控制器。仅打开界面不会写入这两个文件。

## 模块已经开机自启

直接打开 Box Iris。默认探测 127.0.0.1:9090，无需重新导入订阅。自动探测不发送控制密钥。首页显示「本机 Mihomo」时，可查看流量、切换节点和测速。仅凭端口无法判断是哪个应用启动了内核。

1. 点首页状态卡右侧的「连接模块」或服务名称，打开「Box 模块联动」并确认 Root 授权。也可从设置进入。适配本仓库的 `/data/adb/box` 目录。应用比对 box.pid 与进程实际可执行文件，读取 Mihomo 启动时指定的 YAML 控制端口和模块配置。不会把模块的密钥或订阅复制到 APK。
2. 「运行中」表示已验证模块进程，但控制接口尚不可用。「已连接」表示能获取代理组。需要密钥时，点首页的「填写密钥」，或在「设置 → 自动发现」填写端口和密钥。手动指定的接口优先于自动探测，恢复自动发现会清除手动密钥。
3. 联动设置从 settings.ini 读取开机自启、转发、协议、DNS 和网络切换等 16 项配置。缺少或使用表达式赋值的开关会隐藏。修改只替换对应的单个字面量，校验写入前的旧值并原子替换文件。有运行快照时会标注与保存值不同的项。请在模块端重启以应用转发设置。
4. 外部服务的启停由原模块管理。APK 不会调用模块中按名称批量停止进程的命令。内置服务启动前会用 Root 复查模块进程，避免重复启动。关闭联动后，前台仍可探测默认端口。启动检查若发现自定义端口的 Mihomo，也会在本次会话尝试无密钥连接该端口，失联后回到默认端口。首次使用内置代理时如果检测到已有模块，请先打开联动确认状态。
5. 只在前台检查接口和采集流量。进入前台、手动刷新或连接中断时重新同步。首页流量流与状态复查独立，开启联动后约每 48 秒核对模块状态。非 Mihomo 模块只能识别进程和部分设置，节点和测速需要兼容 Mihomo 的控制接口。

## 首次使用内置服务

1. 停止其他代理、VPN 及自动重启代理的模块。首次测试请保留原应用和原订阅备份。
2. 在「订阅」导入 HTTPS 链接或本地 Clash Meta YAML。应用仅支持含内联 `proxies` 的订阅，最大 8 MiB、4096 个节点。HTTPS 订阅使用 ClashMeta 请求头，不自动跟随重定向。
3. 在「节点」搜索并选择需要的节点，例如「台湾 09」。未启动时也可以选择。
4. 在「概览」或「设置」选择 TProxy 或 TUN。默认启用 R2，默认关闭 TCP 对照。「内核覆写」可以调整 TCP 并发、统一延迟、日志级别和 TUN 的协议栈与 MTU。手动设置协议栈优先于 R2。回到概览，点「启动代理」并确认 Root 授权。
5. 停止服务也需 Root。更新、卸载、清除数据或撤销 Root 前务必先停止。退出界面不会自动停止内核。若控制接口失联而仍有运行记录，可在「服务详情」点「停止服务」，清理本应用的转发规则。

## 功能边界与隐私

- 订阅中的节点、相关 hosts 别名和 HTTPS 解析上游用于生成配置。不会执行订阅脚本，也不会继承订阅里的监听端口、远程规则和代理组。内置模式固定一个手动选择组，局域网直连，其余流量经节点转发。部分协议扩展、依赖外部证书的节点、纯远程提供商配置和通用 Base64 链接列表不在支持范围内。
- 订阅链接、凭证与配置保存在 Android 应用私有目录，关闭了系统备份。文件未单独加密，持有 Root 的进程仍可能读取。请只导入可信订阅。预览、示例和安装包不含个人订阅。
- 内置控制口 127.0.0.1:19090，安装后生成随机控制密钥。混合端口 17890，DNS 端口 1053，TProxy 端口 9898。混合端口允许本机访问。切换到外部控制接口时只管理已运行的本机 Mihomo。可在设置中恢复内置。
- 转发依赖设备的 iptables、ip、对应内核模块或 TUN 设备。切换订阅与模式前需停止内置服务。本版没有开机自启、守护重拉、应用白名单、原 BoxProxy 数据迁移或完整配置编辑器。
- R2 是本项目的预设名称。开启时按内核能力使用 TProxy 连接标记复用，对明确关闭 IPv6 的订阅优先使用 IPv4 节点地址，并在 TUN 下使用 mixed。关闭时 TUN 使用 gVisor。TProxy 不使用 TUN 栈。TCP 对照会拒绝代理范围内的 UDP 443，可能影响浏览器之外的应用。设置修改后重启服务才生效。

## 测速

在「节点」中可以先搜索再测速。点单个节点右侧按钮仅测试该节点。批量测试按当前搜索结果取前 32 个，并发上限 4，只有点按时才发起请求。可中途取消，已完成的结果保留。离开节点页或更换策略组会取消剩余任务。切换控制接口或模块进程后清除旧结果。「延迟优先」按成功样本从低到高排序。超时和其他错误分别显示。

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

## 外观

新安装默认使用梧桐绿。已有的自选主题会保留，可在「设置 → 外观」切换梧桐绿、南京蓝、山茶红、鸢尾紫或 Android 12 以上的系统动态配色。浅色与深色主题使用 Material Color Utilities 的 SchemeTonalSpot 预计算 HCT 色调。概览、订阅、节点空状态和测速页共用摘要卡。流量曲线只显示控制接口返回的样本。

仅启动器图标参考 [ollvm-adaplite 组织的 Snow 头像](https://github.com/ollvm-adaplite) 绘制，使用矢量线稿，支持 Android 13 以上的主题图标。

## 本地签名备份

发布证书的 SHA-256 为 `51baa892ae2c5ebf7b8bd847929e8ca889a31ad12369544be8524faba5aa0119`。证书指纹可以公开，密钥库和密码必须保密。GitHub Actions Secrets 不提供读回功能，不适合作为唯一备份。使用 Python 3、OpenSSH、JDK 和 [age](https://github.com/FiloSottile/age) 在可信机器上操作。仓库外的签名目录包含 iris.p12 和 iris.pw。先通过 ssh-keygen 核实对应私钥仍然可用。

```bash
ssh-keygen -lf ~/.ssh/id_ed25519.pub
python3 signing.py backup /secure/signing ~/.ssh/id_ed25519.pub /secure/iris.age
python3 signing.py restore /secure/recovered ~/.ssh/id_ed25519 /secure/iris.age
```

备份文件和恢复目录必须是新路径。比对两次输出的证书指纹，并用恢复后的文件试签，确认后把加密文件复制到独立的离线介质。私钥和加密文件分开存放。不要上传签名文件、SSH 私钥或密码。失去现有签名将无法对已安装版本直接升级。

## 维护入口

- IrisActivity.kt 管理导航、生命周期和授权确认。新增一级页面时添加 Page 条目及对应页面分支。
- ServiceState.kt 统一服务状态文案与操作入口。ServiceSheet.kt、HomeScreen.kt 展示运行详情与首页主控。NodeLatency.kt 负责并发上限和批量任务取消。
- ControllerDiscovery.kt 负责选择控制接口，ModuleBridge.kt 负责受限的 Root 读取和设置更新，ModuleSettings.kt 与 CoreOptions.kt 分别管理模块和内置服务选项。
- Palette.kt 定义主题色。Design.kt 统一配色、形状和常用组件。Chart.kt 共享流量和延迟图。各个 Screen.kt 独立负责页面与局部交互。
- IrisState.kt 定义状态和指标。IrisViewModel.kt 管理协程与操作，独立发布实时流量和测速数据。SnapshotReader.kt 将本地数据和控制接口结果转换成 UI 快照。
- RuntimeAssets.java 将独立程序从 assets 流式写入私有目录，校验 SHA-256 后原子替换。内容匹配时复用文件，停止服务时只需控制器。JNI 库由 Android 从 APK 直接加载。
- Engine.java 负责存储、网络和固定 Root 命令。Profiles.java 校验与转换订阅。runtime/src/main.rs 管理进程生命周期，runtime/src/rules 负责转发。
- app/src/test 下的 Robolectric 测试覆盖导航、主题、统计和订阅存储。tests/fixture.yaml 仅含示例域名及保留地址。

授权信息见 LICENSE、MATERIAL-LICENSE 和 NOTICE.md。
