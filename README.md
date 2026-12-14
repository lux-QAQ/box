# Box for Root & Box Iris

一个仓库，两种安装方式。模块沿用 [boxproxy/box](https://github.com/boxproxy/box) 的目录和提交历史。独立 Android 应用使用 Jetpack Compose Material 3，原生控制器基于 [boxproxy/boxproxy](https://github.com/boxproxy/boxproxy) 的公开代码。

| 版本 | 安装方式 | 源码及配置 |
| --- | --- | --- |
| [Box for Root 1.2.8-iris.1](https://github.com/lux-QAQ/box/releases/tag/module-v1.2.8-iris.1) | 通过 Magisk、KernelSU 或 APatch 安装 Release 内的 `box-*.zip` | [模块](box/) · [settings.ini](box/settings.ini) |
| [Box Iris 1.3.0](https://github.com/lux-QAQ/box/releases/tag/apk-v1.3.0) | Android 10+ ARM64，独立 APK，内置 Mihomo v1.19.35 | [图标](docs/images/iris-icon.png) · [Android 工程](android/) · [Rust 控制器](android/runtime/src/) |

**请只运行一套代理。** Box Iris 可连接已启动的模块。默认探测本机 9090 端口，自定义端口或需要管理模块设置时，点首页状态卡右侧的「连接模块」或服务名称，在「Box 模块联动」中授权。安装前备份配置，切换前停止原服务。请下载 Release 附件，GitHub 自动生成的 Source code ZIP 不能刷入。分支版尚需 Android 真机验证。

[所有版本](https://github.com/lux-QAQ/box/releases) · [跟进上游和发版](docs/maintenance.md) · [APK 构建与测试](android/README.md) · [模块更新记录](CHANGELOG.md)

<p align="center">
  <img src="docs/images/iris-light.png" width="29%" alt="Box Iris 浅色首页">
  <img src="docs/images/iris-dark.png" width="29%" alt="Box Iris 深色首页">
  <img src="docs/images/iris-settings.png" width="29%" alt="转发与性能设置">
</p>

<details>
<summary>查看模块联动和节点页示例（模拟数据）</summary>
<p align="center">
  <img src="docs/images/iris-module-demo.png" width="29%" alt="模块已连接的模拟界面">
  <img src="docs/images/iris-nodes-demo.png" width="29%" alt="节点查找和批量延迟测试示例">
  <img src="docs/images/iris-settings-demo.png" width="29%" alt="模块设置示例">
</p>
图中的节点、流量、进程号和延迟为界面测试数据。
</details>

### 维护入口

- [上游版本检查](https://github.com/lux-QAQ/box/actions/workflows/upstreams.yml) 每周一检查模块、原生组件和 Mihomo 的新版本。
- [模块打包检查](https://github.com/lux-QAQ/box/actions/workflows/debug.yml) 在相关拉取请求上校验脚本、DNS 和 ZIP，也可手动运行。
- [APK 构建](android/README.md) 在 android 目录进行，证书与密码不进入仓库。

## 模块使用说明

`Box for Root` 是一个面向 Android Root 环境（Magisk / KernelSU / APatch）的透明代理工具箱模块。

项目深受以下仓库启发并在其基础上持续演进：
- [CHIZI-0618/box4magisk](https://github.com/CHIZI-0618/box4magisk)
- [CHIZI-0618/AndroidTProxyShell](https://github.com/CHIZI-0618/AndroidTProxyShell)
- [taamarin/box_for_magisk](https://github.com/taamarin/box_for_magisk)

## 项目定位

本仓库主要提供：
- 统一的代理核心运行管理（mihomo / sing-box / xray / v2fly / hysteria）
- 多网络模式下的透明代理规则编排（TProxy / Redirect / Tun / Mixed / Enhance）
- 订阅、Geo 资源、核心二进制与 WebUI 的统一维护脚本
- 适配 Android Root 生态的模块化目录与服务生命周期管理

## 主要目录

模块工作目录：`/data/adb/box/`

```text
/data/adb/box/
├── bin/                # 代理核心与工具二进制
├── mihomo/             # mihomo 配置目录
├── sing-box/           # sing-box 配置目录
├── xray/               # xray 配置目录
├── v2fly/              # v2fly 配置目录
├── hysteria/           # hysteria 配置目录
├── scripts/            # 核心脚本
│   ├── box.service     # 服务生命周期管理
│   ├── box.iptables    # 透明代理规则管理
│   └── box.tool        # 更新与维护工具集
├── run/                # 运行时状态与日志
└── settings.ini        # 全局配置文件
```

## 核心脚本

- `box.service`: 启停、重启、状态与定时任务控制
- `box.iptables`: 透明代理规则启用、重建、清理
- `box.tool`: 订阅更新、Geo 更新、核心更新、配置检查、WebUI 相关维护

## 使用订阅商的专用 DNS（Mihomo）

仅在信任订阅商时启用。在 `/data/adb/box/settings.ini` 中设置以下选项，把示例 URL 换成自己的 HTTPS 订阅链接。

```sh
bin_name="mihomo"
renew="false"
update_subscription="true"
subscription_url_mihomo=("https://example.com/sub-a" "https://example.com/sub-b")
name_provide_mihomo_config=("a.yaml" "b.yaml")
mihomo_dns_provider="b.yaml"
```

在本地 Mihomo 配置中启用 `dns.enable`，安装 yq v4 后执行 `su -c '/data/adb/box/scripts/box.tool subs'`。示例会更新两组节点，只有第二个订阅提供 DNS。指定的文件名必须唯一，包含扩展名（如有）。只有在 Box 更新订阅时才提取 DNS，切换节点不会重新提取。

- 选中的订阅需提供带 `proxies` 和 `dns` 的 Clash/Mihomo 配置。普通订阅的 DNS 对该 Mihomo 实例全局生效。可导入常规、引导、直连、节点和备用 DNS，按域名合并解析策略，同名策略以订阅为准。未提供的字段沿用本地值。
- 保留本机监听地址、端口、IPv6、Fake-IP、路由规则和代理组。DNS 仅合并到运行配置 `mihomo/.box-dns.yaml`，不会覆盖本地 DNS 模板。原有的 `auto_modify_config` 仍独立控制节点列表和启动参数。
- 订阅没有可用 DNS、仅有节点链接、明确关闭 DNS，或合并配置未通过内核检查时，使用本地配置。网络下载失败时保留上一次成功的结果。更换订阅 URL 后请重新更新。
- 默认 `mihomo_dns_provider=""`。清空后执行 `su -c '/data/adb/box/scripts/box.tool reload'` 或重启服务，即可恢复本地 DNS。`renew="true"` 仍直接采用首个订阅完整配置。
- DNS 缓存由 `box.tool subs` 或定时任务刷新。Mihomo 自身的节点更新不会刷新它。检查 `run/tool.log` 可以确认当前来源或回退情况。

### 使用节点别名的订阅（如 MESL）

如果节点 DNS 指向订阅自身的本地 UDP 监听端口，且订阅提供了节点域名对应的 `hosts` 别名，Box 会按域名生成专用策略。节点入口通过本机实际的 `dns.listen` 端口回查，别名使用订阅上游。其他域名继续使用模板的默认 DNS。不同订阅共用同一域名时也会匹配该策略。

- 例如订阅文件路径为 `./proxy_provider/mesl`，在 `settings.ini` 中设置 `mihomo_dns_provider="mesl"`。升级后执行一次 `su -c '/data/adb/box/scripts/box.tool subs'` 刷新旧缓存。需要完整 YAML，纯节点链接无法提供别名和 DNS。
- 请确保本机 DNS 支持 IPv4 回环访问（如 `0.0.0.0:1053`），且未关闭 `dns.use-hosts`。Box 只导入节点使用的精确映射，本地同名 hosts 优先。使用默认 Fake-IP 黑名单模式时，仅补充节点入口和别名，不复制订阅的整份过滤表。
- 在 `mihomo/.box-dns.yaml` 中检查 `hosts`、`dns.proxy-server-nameserver-policy` 和 `dns.nameserver-policy`。自动生成的专用 DNS 订阅健康检查超时为 8 秒，其他订阅仍为 1 秒。手动管理的 provider 请自行设置超时。

## Mihomo TUN / TProxy 性能模式（可选）

适用于模块版的 `bin_name="mihomo"`、`renew="false"`、`network_mode="tun"` 或 `"tproxy"`。独立版 BoxProxy App 使用自己的数据目录和覆写设置，不读取此处的 settings.ini。需要 Mike Farah yq v4。将 `/data/adb/box/settings.ini` 中的 `performance_mode` 改为 `"true"`，升级后用 `su -c '/data/adb/box/scripts/box.tool subs'` 刷新专用 DNS 缓存，再重启 Box。未配置订阅更新时只需重启。改回 `"false"` 并重启即可关闭。其他网络模式保留原有防火墙行为。

- 使用运行配置，不把性能选项写回模板。有专用 DNS 时查看 `mihomo/.box-dns.yaml`，否则查看 `mihomo/.box-performance.yaml`。以本次启动或重载日志为准。校验失败时先尝试保留原有订阅 DNS，再回退到模板。
- 纯 TProxy 不切换 TUN 协议栈。仅在纯 TUN 模式下对启用的 gVisor 尝试 `mixed`（TCP 使用系统栈，UDP 使用 gVisor）。启用大陆 IP 绕过或设置 `mihomo_mixed_stack="false"` 时保留原栈，其他优化仍然生效。将 `find-process-mode: always` 改为按规则需要查询的 `strict`，面板可能不再显示所有进程名。
- 如果所有代理组都手选，关闭使用 Box 默认地址和 300 秒间隔的整组健康检查，避免启动和定时测速占用带宽。仍可手动测速。有自动策略组时保留检查。
- 对有节点别名且在顶层明确设置 `ipv6: false` 的专用 DNS 订阅，仅在对应 provider 未指定 `override.ip-version` 时使用 IPv4。其他订阅及系统 IPv6 不变。使用仅 IPv6 的网络或发现兼容性问题时可关闭性能模式。
- 对旧模板中完全匹配的国内直连 OR 规则，先匹配域名，再按需匹配 IP。保留原来的规则位置、目标和 IP 回退。直连建立连接时仍可能需要 DNS 解析。
- 对使用节点别名的专用 DNS 订阅，如果 HTTP provider 未设置请求头且没有全局 `global-ua`，内核自动刷新时也使用与 `box.tool subs` 相同的 `ClashMeta` 请求标识，减少返回不同节点格式的风险。入口别名或上游变化时仍需重新运行 `box.tool subs` 并重载。
- 对比测试请固定网络、节点和测速服务器。区分刚启动时的测速和后台探测结束后的稳定传输，分别重复至少三次。不同手机的系统 TCP 栈表现可能不同。

## 文档与社区

- Wiki: <https://github.com/boxproxy/box/wiki>
- 更新日志: [CHANGELOG.md](./CHANGELOG.md)
- 配套 APP / 通知频道: <https://t.me/zero_o0>

## 致谢

感谢开源社区与上述项目作者提供的设计思路与实现参考。
