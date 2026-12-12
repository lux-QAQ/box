# Box for Root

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

## 文档与社区

- Wiki: <https://github.com/boxproxy/box/wiki>
- 更新日志: [CHANGELOG.md](./CHANGELOG.md)
- 配套 APP / 通知频道: <https://t.me/zero_o0>

## 致谢

感谢开源社区与上述项目作者提供的设计思路与实现参考。
