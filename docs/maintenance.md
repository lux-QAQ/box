# 维护与发布

在 master 上维护两个产品。每个功能分支只改动相关代码，分别用 `module-v*` 和 `apk-v*` 标签发布。每次发布使用新版本号，已发布标签和附件不覆盖。两个产品无需同步发版。

| 路径 | 职责 | 更新方式 |
| --- | --- | --- |
| 根目录的模块入口、box/、META-INF/、webroot/ | Root 模块 | 保留 boxproxy/box 的提交历史，合并上游分支 |
| android/app/ | Compose、订阅转换、控制接口 | 独立维护界面和应用逻辑 |
| android/runtime/ | Rust 控制器与路由 | 对照 boxproxy/boxproxy 的 boxctl 逐项移植 |
| android/mihomo.json | 固定 APK 核心版本和二进制摘要 | 通过 GitHub API 确认官方稳定版和 SHA-256 |
| tools/upstreams.json | 两个 BoxProxy 仓库已合入的提交 | 合并和测试后才移动基线 |

## 发现更新

安装 GitHub CLI 后，在仓库根目录执行 `python3 tools/upstreams.py`。脚本查询两个上游分支和 Mihomo 最新正式版，发现变化时打印比较或发布链接。默认只读，不自动合并、不替换运行中的核心。

### 模块

```bash
git switch master
git pull --ff-only origin master
git remote add boxproxy https://github.com/boxproxy/box.git  # 首次使用
git fetch --no-tags boxproxy master
git switch -c sync/box-$(date +%Y%m%d)
git merge --no-ff --no-commit boxproxy/master
```

检查 DNS、TProxy、TUN 以及安装脚本，保留本仓库的打包范围、更新地址和发布规则。测试通过后，将 `git rev-parse boxproxy/master` 写到对应基线，随合并提交一起提交，在 GitHub 审核后合入 master。不要用上游分支强制覆盖 master。

### APK 原生组件

在 boxproxy/boxproxy 比较页面筛选 `boxctl/src` 和 Cargo 依赖，按功能移植到 android/runtime。保留独立目录、进程身份检查、IRIS 规则前缀和清理流程。禁止直接用上游整目录覆盖定制控制器。同步后运行 `android/tests/check.sh`（从仓库根目录用 bash 执行），检查两种模式与应用生成的配置是否一致，真机复测后再记录上游提交。

### Mihomo

```bash
python3 tools/upstreams.py --pin-mihomo v1.19.35  # 替换为待更新的正式版
git diff -- android/mihomo.json
cd android
python3 prepare.py
bash tests/check.sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

脚本下载官方 Android ARM64 和 Linux amd64 compatible 两个包，按 GitHub Release 的摘要校验后才写入锁文件。APK 在构建时校验解压后的 Android 二进制。Linux 版用于回归测试，需另行安装到 PATH 并确认 `mihomo -v` 对应版本。模块通过自身的 box.tool 更新核心，模块 ZIP 不包含核心。更新核心后应同时跑模块 DNS 测试。

## 发布清单

1. 模块修改 module.prop、update.json 和 CHANGELOG.md，versionCode 递增。安装 mksh、BusyBox、Mike Farah yq v4、Mihomo、zip 和 unzip，运行 `bash tools/check-module.sh`。从干净的 Git 检出构建，只有已跟踪的安装文件会进入 ZIP。保留模块 ID，更新源指向 lux-QAQ/box。
2. APK 修改 android/app/build.gradle 的 versionName 和 versionCode。按 [APK 说明](../android/README.md) 准备签名，运行 Android 测试及 assembleRelease。用 `apksigner verify --print-certs` 比较旧版证书，确认能覆盖安装。私钥及密码留在安全的仓库外存储，丢失后无法沿用原签名。发布 APK 时附对应版本 Mihomo 源码。
3. 测试包括 TProxy 和 TUN 的启动、重启、停止、DNS 别名、网络切换及卸载前清理。未在 Android 真机验证的构建须注明测试范围。固定设备、节点、网络和机房，再比较吞吐、空载延迟和负载延迟。
4. 合并并推送到 master 后，从该提交创建对应标签和 GitHub Release。将 ZIP 或 APK、SHA256SUMS 及说明放入草稿。比对上传文件的大小和 GitHub API 返回的摘要，确认无订阅、密码或签名材料后再发布。独立发版时只更新对应产品的标签与下载入口，模块更新地址始终使用具体的模块标签。
