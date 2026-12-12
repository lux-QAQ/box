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

在本地 Mihomo 配置中启用 `dns.enable`，安装 yq v4 后执行 `su -c '/data/adb/box/scripts/box.tool subs'`。示例会更新两组节点，只有第二个订阅提供 DNS。指定的文件名必须唯一。订阅 DNS 对该 Mihomo 实例全局生效，切换节点不会自动切换 DNS。

- 选中的订阅需提供带 `proxies` 和 `dns` 的 Clash/Mihomo 配置。可导入常规、引导、直连、节点和备用 DNS，按域名合并解析策略，同名策略以订阅为准。未提供的字段沿用本地值。
- 保留本机监听地址、端口、IPv6、Fake-IP、路由规则和代理组。DNS 仅合并到运行配置 `mihomo/.box-dns.yaml`，不会覆盖本地 DNS 模板。原有的 `auto_modify_config` 仍独立控制节点列表和启动参数。
- 订阅没有可用 DNS、仅有节点链接、明确关闭 DNS，或合并配置未通过内核检查时，使用本地配置。网络下载失败时保留上一次成功的结果。更换订阅 URL 后请重新更新。
- 默认 `mihomo_dns_provider=""`。清空后执行 `su -c '/data/adb/box/scripts/box.tool reload'` 或重启服务，即可恢复本地 DNS。`renew="true"` 仍直接采用首个订阅完整配置。
- DNS 缓存由 `box.tool subs` 或定时任务刷新。Mihomo 自身的节点更新不会刷新它。检查 `run/tool.log` 可以确认当前来源或回退情况。

## 文档与社区

- Wiki: <https://github.com/boxproxy/box/wiki>
- 更新日志: [CHANGELOG.md](./CHANGELOG.md)
- 配套 APP / 通知频道: <https://t.me/zero_o0>

## 致谢

感谢开源社区与上述项目作者提供的设计思路与实现参考。
