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

[Upstream versions](https://github.com/lux-QAQ/box/actions/workflows/upstreams.yml) 每周一 UTC 03:17 运行，也可手动触发。打开运行详情的 Summary 查看比较结果。模块的拉取请求另由 [Module package check](https://github.com/lux-QAQ/box/actions/workflows/debug.yml) 检查。APK 的 Gradle 和 Rust 测试在发布环境中运行。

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
2. APK 修改 android/app/build.gradle 的 versionName 和 versionCode。按 [APK 说明](../android/README.md) 准备签名，运行 Android 测试及 assembleRelease。运行 `python3 android/tests/check-apk.py <已签名的APK路径>` 检查安装包结构，比较输出和旧版证书摘要。私钥及密码留在安全的仓库外存储，丢失后无法沿用原签名。发布 APK 时附对应版本 Mihomo 源码。
3. 测试包括 TProxy 和 TUN 的启动、重启、停止、DNS 别名、网络切换及卸载前清理。未在 Android 真机验证的构建须注明测试范围。固定设备、节点、网络和机房，再比较吞吐、空载延迟和负载延迟。
4. 合并并推送到 master 后，从该提交创建对应标签和 GitHub Release。将 ZIP 或 APK、SHA256SUMS 及说明放入草稿。比对上传文件的大小和 GitHub API 返回的摘要，确认无订阅、密码或签名材料后再发布。独立发版时只更新对应产品的标签与下载入口，模块更新地址始终使用具体的模块标签。

## GitHub Release 操作示例

以下命令在仓库根目录执行。示例中的 TAG 必须改为尚未使用的新版本。将该产品待发布的文件单独放到仓库外的空目录，校验值与安装包须来自同一轮构建。

```bash
TAG=module-v1.2.8-iris.2
git fetch origin master
SHA=$(git rev-parse origin/master)
gh release create "$TAG" --target "$SHA" --draft --prerelease --title "$TAG" --notes-file "$NOTES"
gh release upload "$TAG" "$DIR"/*
gh api repos/lux-QAQ/box/releases --jq '.[] | [.tag_name, .draft, (.assets[] | {name, size, digest})]'
```

如当前环境无法使用 GitHub 的附件上传域名，可以改用 [Upload verified release files](https://github.com/lux-QAQ/box/actions/workflows/release.yml)。工作流只向现有草稿上传文件，发布与签名仍为独立步骤。

1. 用临时空 Git 仓库创建一个仅包含 `<TAG>/` 目录的独立提交，放入已经签名的 APK 或模块 ZIP、可选的内核源码 tar.gz 以及该目录内用 sha256sum 生成的 SHA256SUMS.txt。文件名不含空格，清单使用文件名本身。公开仓库的临时分支也会公开，禁止加入密钥、订阅和本地配置。
2. 将这个提交推送到临时分支，记录其完整 SHA。使用 `gh workflow run release.yml --ref master -f tag="$TAG" -f source="$DIST_SHA"`。这里的 DIST_SHA 是临时产物提交，Release 标签仍指向 master 上实际构建的源码提交。
3. 核对草稿的附件数量、大小和 SHA-256，确认说明正确后执行 `gh release edit "$TAG" --draft=false`。再通过公网链接下载，执行 `sha256sum -c SHA256SUMS.txt`。校验通过后可删除本次临时产物分支。

旧版上游工作流含整仓打包、更新上游下载地址和 Telegram 推送步骤。合并上游时保留本仓库的工作流，避免将应用工程或签名文件装入模块。
